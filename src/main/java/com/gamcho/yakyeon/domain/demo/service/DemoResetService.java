package com.gamcho.yakyeon.domain.demo.service;

import com.gamcho.yakyeon.common.exception.BusinessException;
import com.gamcho.yakyeon.common.exception.ErrorCode;
import com.gamcho.yakyeon.domain.account.access.AccessAction;
import com.gamcho.yakyeon.domain.account.access.PatientAccessGuard;
import com.gamcho.yakyeon.domain.demo.dto.DemoResetAvailabilityResponse;
import com.gamcho.yakyeon.domain.demo.dto.DemoResetResponse;
import com.gamcho.yakyeon.common.util.ApiTime;
import com.gamcho.yakyeon.domain.demo.logic.DemoDataPlan;
import com.gamcho.yakyeon.domain.demo.logic.DemoHistoryRules;
import com.gamcho.yakyeon.domain.demo.repository.DemoResetRepository;
import com.gamcho.yakyeon.domain.device.service.CompartmentService;
import com.gamcho.yakyeon.domain.drug.entity.Drug;
import com.gamcho.yakyeon.domain.drug.repository.DrugRepository;
import com.gamcho.yakyeon.domain.medication.dto.MedicationItem;
import com.gamcho.yakyeon.domain.medication.dto.PrescriptionCreateRequest;
import com.gamcho.yakyeon.domain.medication.dto.PrescriptionCreateResponse;
import com.gamcho.yakyeon.domain.medication.entity.Prescription;
import com.gamcho.yakyeon.domain.medication.service.PrescriptionService;
import com.gamcho.yakyeon.domain.schedule.dto.ScheduleSettingRequest;
import com.gamcho.yakyeon.domain.schedule.service.ScheduleSettingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 부스 시연용 데이터 초기화. 이 복약자의 약·복용 일정·복용 기록을 지우고 고정된 가상 시연 데이터로 다시 채운다.
 *
 * 하나의 트랜잭션이라 중간에 실패하면 지우기까지 전부 되돌려진다. 약·일정·칸 배정은 기존 서비스(PrescriptionService,
 * ScheduleSettingService, CompartmentService)를 그대로 거쳐서 일반 등록과 같은 검증·일정 생성·병용금기 검사가 적용된다.
 * 로그인·계정·보호자 연결·약통 등록과 연결 정보는 건드리지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DemoResetService {

    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    private final DemoResetProperties properties;
    private final PatientAccessGuard patientAccessGuard;
    private final PrescriptionService prescriptionService;
    private final ScheduleSettingService scheduleSettingService;
    private final CompartmentService compartmentService;
    private final DrugRepository drugRepository;
    private final DemoResetRepository repository;

    /** 앱이 버튼을 보여줄지. 허용되지 않으면 이유를 알리지 않고 false (기능이 있는지 없는지도 드러내지 않는다) */
    @Transactional(readOnly = true)
    public DemoResetAvailabilityResponse availability(Long userId, Long patientId) {
        return new DemoResetAvailabilityResponse(properties.isAllowed(userId, patientId));
    }

    @Transactional
    public DemoResetResponse reset(Long userId, Long patientId) {
        // 허용 확인이 가장 먼저다: 허용되지 않은 호출은 아무것도 읽거나 바꾸지 않고 같은 403을 받는다
        if (!properties.isAllowed(userId, patientId)) {
            throw new BusinessException(ErrorCode.DEMO_RESET_NOT_ALLOWED);
        }
        // 그 위에 일반 접근 규칙도 그대로 적용한다 (연동·쓰기 권한 없는 계정은 허용 목록에 있어도 안 된다)
        patientAccessGuard.check(userId, patientId, AccessAction.UPDATE, "prescription", null);

        if (!repository.tryLock(patientId)) {
            throw new BusinessException(ErrorCode.DEMO_RESET_IN_PROGRESS);
        }
        Long deviceId = repository.findRegisteredDeviceId(patientId);
        if (deviceId == null) {
            throw new BusinessException(ErrorCode.DEMO_RESET_DEVICE_REQUIRED);
        }
        log.info("시연 데이터 초기화 시작: userId={}, patientId={}", userId, patientId);

        repository.wipePatientMedicationData(patientId, deviceId);

        List<DemoResetResponse.CompartmentInfo> compartments = new ArrayList<>();
        OffsetDateTime now = OffsetDateTime.now(ApiTime.SERVICE_ZONE);
        List<DemoDataPlan.Rx> plan = DemoDataPlan.build(properties.startDate());
        for (int i = 0; i < plan.size(); i++) {
            compartments.add(seed(userId, patientId, plan.get(i), i, now));
        }

        int scheduleVersion = repository.resetDeviceSettings(deviceId);
        int warnings = repository.countLatestInteractionFindings(patientId);
        log.info("시연 데이터 초기화 완료: patientId={}, scheduleVersion={}, interactionWarnings={}",
                patientId, scheduleVersion, warnings);

        return new DemoResetResponse(DemoDataPlan.NOTICE, new DemoResetResponse.DeviceInfo(scheduleVersion),
                compartments, warnings);
    }

    /** 처방 1건(= 칸 1개)을 등록하고, 복용 시각을 정하고, 칸에 배정한다 */
    private DemoResetResponse.CompartmentInfo seed(Long userId, Long patientId, DemoDataPlan.Rx rx, int rxIndex,
                                                   OffsetDateTime now) {
        List<MedicationItem> items = new ArrayList<>();
        List<Boolean> matched = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (DemoDataPlan.Med med : rx.medications()) {
            Drug drug = findDrug(med);
            matched.add(drug != null);
            String name = drug != null && med.useDbName() ? drug.getProductName() : med.displayName();
            names.add(name);
            items.add(DemoRequestFactory.create(MedicationItem.class,
                    "drugId", drug != null ? drug.getDrugId() : null,
                    "inputName", name,
                    "dosePerIntake", BigDecimal.ONE,
                    "prn", Boolean.FALSE,
                    "timesPerDay", (short) med.slots().size(),
                    "timingSlots", med.slots(),
                    "mealRelation", med.mealRelation(),
                    "mealOffsetMin", med.mealOffsetMin(),
                    "totalDays", med.totalDays(),
                    "startDate", med.startDate()));
        }
        PrescriptionCreateRequest request = DemoRequestFactory.create(PrescriptionCreateRequest.class,
                "hospitalName", rx.hospitalName(),
                "source", Prescription.Source.MANUAL,
                "medications", items);
        PrescriptionCreateResponse created = prescriptionService.create(userId, patientId, request);

        List<ScheduleSettingRequest.Item> times = new ArrayList<>();
        for (Map.Entry<com.gamcho.yakyeon.domain.medication.entity.TimingSlot, java.time.LocalTime> e
                : new java.util.TreeMap<>(rx.doseTimes()).entrySet()) {
            times.add(DemoRequestFactory.create(ScheduleSettingRequest.Item.class,
                    "timingSlot", e.getKey(), "doseTime", e.getValue().format(HHMM)));
        }
        scheduleSettingService.put(userId, created.prescriptionId(),
                DemoRequestFactory.create(ScheduleSettingRequest.class, "settings", times));

        // 이미 지난 복용 예정에 복약 기록을 채우고, 오늘 아침 복용분은 복용 완료로 둔다
        repository.upsertDecidedDoses(patientId, created.prescriptionId(), userId,
                repository.findCurrentSettingIds(created.prescriptionId()),
                DemoHistoryRules.build(rxIndex, rx, now, ApiTime.SERVICE_ZONE));

        compartmentService.assign(userId, created.prescriptionId(), rx.compartmentNo(),
                DemoDataPlan.LOADED_POUCHES_PER_COMPARTMENT);

        List<DemoResetResponse.MedicationInfo> infos = new ArrayList<>();
        for (int i = 0; i < rx.medications().size(); i++) {
            infos.add(new DemoResetResponse.MedicationInfo(created.medicationIds().get(i),
                    names.get(i), matched.get(i)));
        }
        return new DemoResetResponse.CompartmentInfo(rx.compartmentNo(), created.prescriptionId(), infos);
    }

    /** 약물 DB에서 제품명 일부로 찾고(키워드를 앞에서부터 시도), 업체명이 맞는 것을 우선한다. 못 찾으면 null (직접 입력한 약으로 등록되고 matched=false로 알린다) */
    private Drug findDrug(DemoDataPlan.Med med) {
        for (String keyword : med.searchKeywords()) {
            List<Drug> found = drugRepository.searchByName("%" + escapeLike(keyword) + "%", escapeLike(keyword) + "%", 20);
            if (found.isEmpty()) {
                continue;
            }
            for (Drug d : found) {
                if (!med.manufacturer().isEmpty() && d.getManufacturer() != null
                        && d.getManufacturer().contains(med.manufacturer())) {
                    return d;
                }
            }
            return found.get(0);
        }
        log.warn("시연 데이터: 약물 DB에서 {}을(를) 찾지 못해 직접 입력으로 등록합니다.", med.searchKeywords());
        return null;
    }

    private static String escapeLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}