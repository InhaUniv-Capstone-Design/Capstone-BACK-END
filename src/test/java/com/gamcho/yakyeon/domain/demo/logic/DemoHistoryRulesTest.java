package com.gamcho.yakyeon.domain.demo.logic;

import static org.assertj.core.api.Assertions.assertThat;

import com.gamcho.yakyeon.domain.medication.entity.TimingSlot;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DemoHistoryRulesTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");
    private static final LocalDate START = LocalDate.of(2026, 12, 8);

    private static OffsetDateTime at(int month, int day, int hour, int minute) {
        return ZonedDateTime.of(2026, month, day, hour, minute, 0, 0, ZONE).toOffsetDateTime();
    }

    private static List<DemoHistoryRules.Dose> history(int rxIndex, OffsetDateTime now) {
        return DemoHistoryRules.build(rxIndex, DemoDataPlan.build(START).get(rxIndex), now, ZONE);
    }

    @Test
    @DisplayName("오늘 아침 복용분은 항상 복용 완료(NORMAL, 앱 판정)")
    void todayMorningIsCompleted() {
        OffsetDateTime now = at(12, 14, 13, 40);
        List<DemoHistoryRules.Dose> doses = history(0, now);
        assertThat(doses).anySatisfy(d -> {
            assertThat(d.date()).isEqualTo(LocalDate.of(2026, 12, 14));
            assertThat(d.slot()).isEqualTo(TimingSlot.MORNING);
            assertThat(d.status()).isEqualTo(DemoHistoryRules.NORMAL);
            assertThat(d.decisionSource()).isEqualTo(DemoHistoryRules.MANUAL);
            assertThat(d.takenAt()).isNotNull();
        });
    }

    @Test
    @DisplayName("아직 마감 전인 예정(오늘 점심·저녁)은 만들지 않는다")
    void openDosesAreNotCreated() {
        OffsetDateTime now = at(12, 14, 13, 40);
        assertThat(history(1, now)).noneMatch(d -> d.date().equals(LocalDate.of(2026, 12, 14))
                && d.slot() != TimingSlot.MORNING);
        assertThat(history(0, now)).noneMatch(d -> d.date().equals(LocalDate.of(2026, 12, 14))
                && d.slot() == TimingSlot.DINNER);
    }

    @Test
    @DisplayName("지난 날짜는 처음 날부터 어제까지, 같은 입력이면 같은 결과")
    void deterministicHistory() {
        OffsetDateTime now = at(12, 14, 13, 40);
        List<DemoHistoryRules.Dose> a = history(0, now);
        assertThat(a).isEqualTo(history(0, now));
        assertThat(a).anyMatch(d -> d.date().equals(START));
        assertThat(a).allMatch(d -> !d.date().isAfter(LocalDate.of(2026, 12, 14)));
    }

    @Test
    @DisplayName("상태별 필드가 DB 제약과 맞다 (복용 시각, 판정 출처, 정상 시간·마감 순서)")
    void fieldsMatchConstraints() {
        for (int rx = 0; rx < 2; rx++) {
            for (DemoHistoryRules.Dose d : history(rx, at(12, 17, 20, 0))) {
                assertThat(d.scheduledAt()).isBeforeOrEqualTo(d.normalUntil());
                assertThat(d.normalUntil()).isBefore(d.closeAt());
                if (DemoHistoryRules.MISSED.equals(d.status())) {
                    assertThat(d.takenAt()).isNull();
                    assertThat(d.decisionSource()).isEqualTo(DemoHistoryRules.SYSTEM);
                } else {
                    assertThat(d.takenAt()).isNotNull();
                    assertThat(d.decisionSource()).isEqualTo(DemoHistoryRules.MANUAL);
                    assertThat(d.takenAt()).isBefore(d.closeAt());
                }
                if (DemoHistoryRules.DELAYED.equals(d.status())) {
                    assertThat(d.takenAt()).isAfter(d.normalUntil());
                }
            }
        }
    }

    @Test
    @DisplayName("메토트렉세이트가 있는 B칸 아침은 항상 정상, 같은 시각에 두 번 만들지 않는다")
    void methotrexateAlwaysNormalAndUnique() {
        List<DemoHistoryRules.Dose> doses = history(1, at(12, 17, 20, 0));
        assertThat(doses).filteredOn(d -> d.slot() == TimingSlot.MORNING)
                .allMatch(d -> DemoHistoryRules.NORMAL.equals(d.status()));
        assertThat(doses.stream().map(DemoHistoryRules.Dose::scheduledAt).distinct().count()).isEqualTo(doses.size());
        assertThat(doses).filteredOn(d -> d.slot() == TimingSlot.MORNING).extracting(DemoHistoryRules.Dose::date)
                .containsExactly(LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 15));
    }

    @Test
    @DisplayName("기간 중에는 정상이 대부분이고 지연·미복용이 조금 섞인다")
    void mostlyNormalWithSomeExceptions() {
        List<DemoHistoryRules.Dose> doses = history(0, at(12, 17, 20, 0));
        long normal = doses.stream().filter(d -> DemoHistoryRules.NORMAL.equals(d.status())).count();
        long delayed = doses.stream().filter(d -> DemoHistoryRules.DELAYED.equals(d.status())).count();
        long missed = doses.stream().filter(d -> DemoHistoryRules.MISSED.equals(d.status())).count();
        assertThat(normal).isGreaterThan(doses.size() / 2);
        assertThat(delayed).isGreaterThanOrEqualTo(1);
        assertThat(missed).isGreaterThanOrEqualTo(1);
    }
}