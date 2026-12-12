package com.gamcho.yakyeon.domain.demo.repository;

import com.gamcho.yakyeon.domain.demo.logic.DemoHistoryRules;
import com.gamcho.yakyeon.domain.demo.logic.DemoResetRules;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 시연 초기화 전용 SQL. 모든 문장이 patient_id(또는 그 약통의 device_id)로 범위가 정해져 있고, 다른 복약자의 행은 건드리지 않는다.
 * 호출하는 서비스의 트랜잭션 안에서만 쓴다 (중간에 실패하면 전부 되돌려진다).
 *
 * 건드리지 않는 것: 로그인·토큰·계정(app_user, auth_token, push_token), 복약자(patient), 보호자 연결(guardian_link),
 * 약통 등록 정보와 연결 상태(device의 등록·시리얼·비밀값·Wi-Fi 관련), 동의·감사 로그(consent_log, access_audit_log),
 * 칸 상태(device_compartment_state).
 */
@Repository
@RequiredArgsConstructor
public class DemoResetRepository {

    private final JdbcTemplate jdbc;

    /** 이 복약자의 초기화를 한 번에 하나만. 이미 다른 요청이 잡고 있으면 false (기다리지 않는다). 트랜잭션이 끝나면 자동으로 풀린다 */
    public boolean tryLock(Long patientId) {
        Boolean ok = jdbc.queryForObject("SELECT pg_try_advisory_xact_lock(?)", Boolean.class,
                DemoResetRules.lockKey(patientId));
        return Boolean.TRUE.equals(ok);
    }

    /** 등록된 약통의 device_id. 없으면 null */
    public Long findRegisteredDeviceId(Long patientId) {
        List<Long> ids = jdbc.queryForList(
                "SELECT device_id FROM device WHERE patient_id = ? AND status = 'REGISTERED'", Long.class, patientId);
        return ids.isEmpty() ? null : ids.get(0);
    }

    /**
     * 이 복약자의 약·복용 시각·복용 예정과 기록·병용금기 결과·칸 배정·관련 알림을 지운다.
     * 순서: 알림 → 복용 이벤트 → 복용 예정(정정 로그는 연쇄 삭제) → 병용금기 → 칸 배정 → 복용 시각 → 약(복용 시기는 연쇄) → 처방.
     */
    public void wipePatientMedicationData(Long patientId, Long deviceId) {
        // 약·복용·병용금기·칸과 연결된 알림만. 계정·연동·약통 연결과 관련된 알림(있다면)은 남긴다. 전달 기록(notification_delivery)은 연쇄 삭제
        jdbc.update("""
                DELETE FROM notification
                 WHERE patient_id = ?
                   AND (check_id IS NOT NULL OR scheduled_dose_id IS NOT NULL OR intake_event_id IS NOT NULL
                        OR mapping_id IS NOT NULL OR prescription_id IS NOT NULL)
                """, patientId);
        // 아직 처리되지 않은 약통 신호가 새 칸 배정에 붙어 옛 복용 기록으로 되살아나지 않게 처리됨으로 표시한다 (신호 자체는 지우지 않는다)
        jdbc.update("UPDATE device_signal SET processed_at = now() WHERE device_id = ? AND processed_at IS NULL", deviceId);
        jdbc.update("DELETE FROM intake_event WHERE patient_id = ?", patientId);
        jdbc.update("DELETE FROM scheduled_dose WHERE patient_id = ?", patientId);
        jdbc.update("DELETE FROM interaction_check WHERE patient_id = ?", patientId);
        jdbc.update("DELETE FROM compartment_mapping WHERE patient_id = ?", patientId);
        jdbc.update("DELETE FROM schedule_setting WHERE patient_id = ?", patientId);
        jdbc.update("DELETE FROM patient_medication WHERE patient_id = ?", patientId);
        jdbc.update("DELETE FROM prescription WHERE patient_id = ?", patientId);
    }

    /**
     * 약통 설정을 시연 기본값으로 되돌린다: 부저 알람은 꺼짐, LED는 켜짐. 일정 버전(schedule_version)은 올리지 않는다 -
     * 중계 서버가 DB의 일정이 바뀐 것을 보고 직접 버전을 올려 약통에 보낸다 (여기서 또 올리면 이중으로 올라간다).
     * 등록·시리얼·비밀값·연결 상태 컬럼은 건드리지 않는다. 현재 일정 버전을 돌려준다 (중계 서버가 올리기 전의 값일 수 있다).
     */
    public int resetDeviceSettings(Long deviceId) {
        jdbc.update("UPDATE device SET buzzer_enabled = FALSE, led_enabled = TRUE WHERE device_id = ?", deviceId);
        Integer v = jdbc.queryForObject("SELECT schedule_version FROM device WHERE device_id = ?", Integer.class, deviceId);
        return v == null ? 0 : v;
    }

    /** 처방의 현재 복용 시각 설정 번호 (시간대 이름 → 번호) */
    public Map<String, Long> findCurrentSettingIds(Long prescriptionId) {
        Map<String, Long> result = new HashMap<>();
        jdbc.query("SELECT timing_slot, schedule_setting_id FROM schedule_setting WHERE prescription_id = ? AND effective_to IS NULL",
                rs -> {
                    result.put(rs.getString(1), rs.getLong(2));
                }, prescriptionId);
        return result;
    }

    /**
     * 복약 기록(판정이 끝난 복용 예정)을 넣는다. 같은 처방·같은 시각의 예정이 이미 있는데 아직 판정 전이면 판정 결과로 바꾸고,
     * 이미 판정된 것은 건드리지 않는다.
     */
    public void upsertDecidedDoses(Long patientId, Long prescriptionId, Long decidedByUserId,
                                   Map<String, Long> settingIds, List<DemoHistoryRules.Dose> doses) {
        String sql = """
                INSERT INTO scheduled_dose
                  (patient_id, prescription_id, schedule_setting_id, timing_slot, scheduled_at, normal_until, close_at,
                   status, decided_at, decision_source, decided_by_user_id, taken_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS BIGINT), CAST(? AS TIMESTAMPTZ))
                ON CONFLICT (prescription_id, scheduled_at) DO UPDATE
                   SET status = EXCLUDED.status, decided_at = EXCLUDED.decided_at,
                       decision_source = EXCLUDED.decision_source, decided_by_user_id = EXCLUDED.decided_by_user_id,
                       taken_at = EXCLUDED.taken_at
                 WHERE scheduled_dose.status = 'PENDING'
                """;
        for (DemoHistoryRules.Dose d : doses) {
            Long settingId = settingIds.get(d.slot().name());
            if (settingId == null) {
                throw new IllegalStateException("복용 시각 설정이 없는 시간대의 기록을 만들 수 없습니다: " + d.slot());
            }
            boolean manual = DemoHistoryRules.MANUAL.equals(d.decisionSource());
            jdbc.update(sql, patientId, prescriptionId, settingId, d.slot().name(), d.scheduledAt(), d.normalUntil(),
                    d.closeAt(), d.status(), d.decidedAt(), d.decisionSource(),
                    manual ? decidedByUserId : null, d.takenAt());
        }
    }

    /** 방금 한 병용금기 검사에서 나온 병용금기 건수 */
    public int countLatestInteractionFindings(Long patientId) {
        Integer n = jdbc.queryForObject("""
                SELECT count(*) FROM interaction_finding
                 WHERE check_id = (SELECT max(check_id) FROM interaction_check WHERE patient_id = ?)
                """, Integer.class, patientId);
        return n == null ? 0 : n;
    }
}