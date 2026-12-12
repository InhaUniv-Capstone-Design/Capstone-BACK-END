package com.gamcho.yakyeon.domain.demo.logic;

import static org.assertj.core.api.Assertions.assertThat;

import com.gamcho.yakyeon.domain.medication.entity.TimingSlot;
import com.gamcho.yakyeon.domain.schedule.logic.ScheduleRules;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DemoDataPlanTest {

    private static final LocalDate START = LocalDate.of(2026, 12, 8);

    @Test
    @DisplayName("칸은 2개(A·B), 칸 번호는 1·2")
    void twoCompartments() {
        List<DemoDataPlan.Rx> plan = DemoDataPlan.build(START);
        assertThat(plan).extracting(DemoDataPlan.Rx::compartmentNo).containsExactly(1, 2);
    }

    @Test
    @DisplayName("각 처방의 복용 시각은 그 처방의 약이 쓰는 시간대와 정확히 같고, 시각 규칙(간격·시한)을 지킨다")
    void doseTimesMatchSlotsAndRules() {
        for (DemoDataPlan.Rx rx : DemoDataPlan.build(START)) {
            Set<TimingSlot> used = new HashSet<>();
            rx.medications().forEach(m -> used.addAll(m.slots()));
            assertThat(rx.doseTimes().keySet()).isEqualTo(used);

            Map<String, LocalTime> byName = new HashMap<>();
            rx.doseTimes().forEach((slot, time) -> byName.put(slot.name(), time));
            Set<String> required = new HashSet<>();
            used.forEach(s -> required.add(s.name()));
            assertThat(ScheduleRules.firstViolation(byName, required)).isEmpty();
        }
    }

    @Test
    @DisplayName("약마다 시간대 수가 1이고(1회 1정), 기간은 11일 또는 메토트렉세이트 하루")
    void oneDosePerDayAndPeriods() {
        for (DemoDataPlan.Rx rx : DemoDataPlan.build(START)) {
            for (DemoDataPlan.Med m : rx.medications()) {
                assertThat(m.slots()).hasSize(1);
                boolean weekly = m.displayName().contains("메토트렉세이트");
                assertThat(m.totalDays()).isEqualTo(weekly ? 1 : DemoDataPlan.TOTAL_DAYS);
            }
        }
    }

    @Test
    @DisplayName("메토트렉세이트는 12-08과 12-15(같은 요일) 두 번, 폴산은 다른 시간대(저녁)")
    void methotrexateWeekly() {
        DemoDataPlan.Rx b = DemoDataPlan.build(START).get(1);
        List<DemoDataPlan.Med> mtx = b.medications().stream()
                .filter(m -> m.displayName().contains("메토트렉세이트")).toList();
        assertThat(mtx).extracting(DemoDataPlan.Med::startDate)
                .containsExactly(LocalDate.of(2026, 12, 8), LocalDate.of(2026, 12, 15));
        assertThat(mtx.get(0).startDate().getDayOfWeek()).isEqualTo(mtx.get(1).startDate().getDayOfWeek());
        DemoDataPlan.Med folic = b.medications().stream()
                .filter(m -> m.displayName().contains("폴산")).findFirst().orElseThrow();
        assertThat(folic.slots()).containsExactly(TimingSlot.DINNER);
        assertThat(mtx.get(0).slots()).doesNotContain(TimingSlot.DINNER);
    }

    @Test
    @DisplayName("기본 복용 시각은 아침 08:00, 저녁 18:30")
    void defaultTimes() {
        for (DemoDataPlan.Rx rx : DemoDataPlan.build(START)) {
            assertThat(rx.doseTimes().get(TimingSlot.MORNING)).isEqualTo(LocalTime.of(8, 0));
            assertThat(rx.doseTimes().get(TimingSlot.DINNER)).isEqualTo(LocalTime.of(18, 30));
        }
    }

    @Test
    @DisplayName("점심 약은 B칸에만 있고 점심 복용 시각은 13:00")
    void lunchMedicationInCompartmentB() {
        List<DemoDataPlan.Rx> plan = DemoDataPlan.build(START);
        assertThat(plan.get(0).doseTimes()).doesNotContainKey(TimingSlot.LUNCH);
        assertThat(plan.get(1).doseTimes().get(TimingSlot.LUNCH)).isEqualTo(LocalTime.of(13, 0));
        List<DemoDataPlan.Med> lunch = plan.get(1).medications().stream()
                .filter(m -> m.slots().contains(TimingSlot.LUNCH)).toList();
        assertThat(lunch).hasSize(1);
        assertThat(lunch.get(0).totalDays()).isEqualTo(DemoDataPlan.TOTAL_DAYS);
        assertThat(lunch.get(0).searchKeywords()).isNotEmpty();
    }
}