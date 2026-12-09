package com.gamcho.yakyeon.domain.demo.logic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DemoResetRulesTest {

    private static final Set<Long> USERS = Set.of(1L, 2L);
    private static final Set<Long> PATIENTS = Set.of(10L);

    @Test
    @DisplayName("켜져 있고 계정과 복약자가 둘 다 허용 목록에 있을 때만 허용된다")
    void allowedOnlyWhenEverythingMatches() {
        assertThat(DemoResetRules.isAllowed(true, USERS, PATIENTS, 1L, 10L)).isTrue();
        assertThat(DemoResetRules.isAllowed(false, USERS, PATIENTS, 1L, 10L)).isFalse();
        assertThat(DemoResetRules.isAllowed(true, USERS, PATIENTS, 3L, 10L)).isFalse();
        assertThat(DemoResetRules.isAllowed(true, USERS, PATIENTS, 1L, 11L)).isFalse();
    }

    @Test
    @DisplayName("허용 목록이 비어 있으면 아무도 허용되지 않는다")
    void emptyListsAllowNobody() {
        assertThat(DemoResetRules.isAllowed(true, Set.of(), PATIENTS, 1L, 10L)).isFalse();
        assertThat(DemoResetRules.isAllowed(true, USERS, Set.of(), 1L, 10L)).isFalse();
        assertThat(DemoResetRules.isAllowed(true, null, null, 1L, 10L)).isFalse();
    }

    @Test
    @DisplayName("번호가 없으면 허용되지 않는다")
    void nullIdsAreNotAllowed() {
        assertThat(DemoResetRules.isAllowed(true, USERS, PATIENTS, null, 10L)).isFalse();
        assertThat(DemoResetRules.isAllowed(true, USERS, PATIENTS, 1L, null)).isFalse();
    }

    @Test
    @DisplayName("쉼표 목록을 읽는다 - 공백·빈 항목은 무시")
    void parseIds() {
        assertThat(DemoResetRules.parseIds(" 1, 2 ,,3 ")).containsExactlyInAnyOrder(1L, 2L, 3L);
        assertThat(DemoResetRules.parseIds("")).isEmpty();
        assertThat(DemoResetRules.parseIds(null)).isEmpty();
    }

    @Test
    @DisplayName("숫자가 아니거나 1 미만이면 서버가 시작할 때 알 수 있게 예외")
    void parseIdsRejectsBadValues() {
        assertThatThrownBy(() -> DemoResetRules.parseIds("1,abc")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DemoResetRules.parseIds("0")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DemoResetRules.parseIds("-5")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("복약자마다 다른 잠금 번호")
    void lockKeyDiffersPerPatient() {
        assertThat(DemoResetRules.lockKey(1L)).isNotEqualTo(DemoResetRules.lockKey(2L));
        assertThat(DemoResetRules.lockKey(1L)).isEqualTo(DemoResetRules.lockKey(1L));
    }
}