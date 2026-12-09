package com.gamcho.yakyeon.domain.demo.service;

import com.gamcho.yakyeon.domain.demo.logic.DemoResetRules;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Set;

/**
 * 시연 초기화 설정. 환경변수로만 켠다 (기본 꺼짐).
 *  - DEMO_RESET_ENABLED               true일 때만 동작
 *  - DEMO_RESET_ALLOWED_USER_IDS      허용할 보호자 계정 번호 (쉼표 구분)
 *  - DEMO_RESET_ALLOWED_PATIENT_IDS   초기화해도 되는 시연용 복약자 번호 (쉼표 구분)
 *  - DEMO_RESET_START_DATE            시연 데이터 시작일 (기본 2026-12-08)
 * 번호 목록에 잘못된 값이 있으면 서버가 시작되지 않는다.
 */
@Component
public class DemoResetProperties {

    private final boolean enabled;
    private final Set<Long> allowedUserIds;
    private final Set<Long> allowedPatientIds;
    private final LocalDate startDate;

    public DemoResetProperties(
            @Value("${demo-reset.enabled:false}") boolean enabled,
            @Value("${demo-reset.allowed-user-ids:}") String allowedUserIds,
            @Value("${demo-reset.allowed-patient-ids:}") String allowedPatientIds,
            @Value("${demo-reset.start-date:2026-12-08}") String startDate) {
        this.enabled = enabled;
        this.allowedUserIds = DemoResetRules.parseIds(allowedUserIds);
        this.allowedPatientIds = DemoResetRules.parseIds(allowedPatientIds);
        this.startDate = LocalDate.parse(startDate.trim());
    }

    public boolean isAllowed(Long userId, Long patientId) {
        return DemoResetRules.isAllowed(enabled, allowedUserIds, allowedPatientIds, userId, patientId);
    }

    public LocalDate startDate() {
        return startDate;
    }
}