package com.gamcho.yakyeon.domain.demo.logic;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 시연 데이터 초기화를 쓸 수 있는 사람과 대상을 정하는 규칙 (스프링·DB 없는 순수 로직).
 *
 * 초기화는 복약자의 약·일정·복용 기록을 지우는 기능이라 아래를 모두 만족할 때만 허용한다.
 *  1) 설정으로 켜져 있다 (기본 꺼짐)
 *  2) 호출한 계정이 허용 계정 목록에 있다
 *  3) 대상 복약자가 허용 복약자 목록에 있다 - 시연 계정이 실제 복약자와도 연동되어 있어도 그 사람의 기록은 지우지 못하게 한다
 * 두 목록 중 하나라도 비어 있으면 아무도 허용하지 않는다 (설정 실수로 열리는 쪽이 아니라 막히는 쪽으로 어긋나게 한다).
 */
public final class DemoResetRules {

    /** 복약자별 동시 실행을 막는 DB 잠금 번호의 앞부분. 다른 용도의 잠금 번호와 겹치지 않게 고정값을 섞는다 */
    private static final long LOCK_NAMESPACE = 0x44454D4F5F525354L; // "DEMO_RST"

    private DemoResetRules() {
    }

    /**
     * 쉼표로 구분한 번호 목록 설정값을 읽는다. 공백과 빈 항목은 무시한다.
     * 숫자가 아니거나 1 미만인 값이 있으면 서버가 시작할 때 바로 알 수 있게 예외를 던진다 (조용히 무시하면 허용 범위가 달라진다).
     */
    public static Set<Long> parseIds(String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        Set<Long> ids = new LinkedHashSet<>();
        for (String part : raw.split(",")) {
            String s = part.trim();
            if (s.isEmpty()) {
                continue;
            }
            long id;
            try {
                id = Long.parseLong(s);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("시연 초기화 허용 번호는 숫자여야 합니다: '" + s + "'");
            }
            if (id < 1) {
                throw new IllegalArgumentException("시연 초기화 허용 번호는 1 이상이어야 합니다: " + id);
            }
            ids.add(id);
        }
        return Collections.unmodifiableSet(ids);
    }

    public static boolean isAllowed(boolean enabled, Set<Long> allowedUserIds, Set<Long> allowedPatientIds,
                                    Long userId, Long patientId) {
        if (!enabled || userId == null || patientId == null) {
            return false;
        }
        if (allowedUserIds == null || allowedUserIds.isEmpty() || allowedPatientIds == null || allowedPatientIds.isEmpty()) {
            return false;
        }
        return allowedUserIds.contains(userId) && allowedPatientIds.contains(patientId);
    }

    /** 복약자 한 명에 대한 초기화를 한 번에 하나만 돌리기 위한 DB 잠금 번호 */
    public static long lockKey(Long patientId) {
        return LOCK_NAMESPACE ^ patientId;
    }
}