package com.gamcho.yakyeon.domain.demo.logic;

import com.gamcho.yakyeon.domain.medication.entity.TimingSlot;
import com.gamcho.yakyeon.domain.schedule.logic.ScheduleRules;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 시연용 복약 기록 (스프링·DB 없는 순수 로직). 복용 기간 중 이미 지난 복용 예정에 "누가 언제 먹었는지"를 미리 채운다.
 *
 * 규칙
 *  - 오늘의 아침 복용분은 항상 복용 완료(NORMAL)로 둔다. 시연 당일 아침에 이미 먹은 상태로 보이게 하려는 것이다.
 *  - 그 밖에는 마감이 지난 예정만 채운다. 아직 마감 전인 예정(오늘 점심·저녁 등)은 건드리지 않는다 (복용 일정 생성이 만든다).
 *  - 결과는 날짜·시간대·처방 번호만으로 정해진다 (임의처럼 보이지만 매번 같다). 대부분 정상, 일부 늦게 복용, 드물게 미복용.
 *  - 메토트렉세이트가 있는 B칸 아침은 항상 정상 복용이다 (주 1회 약이라 빠지면 시연 이야기가 어색해진다).
 *  - 정상·늦게 복용은 앱에서 직접 체크한 것(MANUAL)으로, 미복용은 마감 후 시스템 판정(SYSTEM)으로 남긴다. 약통 신호는 만들지 않는다.
 */
public final class DemoHistoryRules {

    public static final String NORMAL = "NORMAL";
    public static final String DELAYED = "DELAYED";
    public static final String MISSED = "MISSED";
    public static final String MANUAL = "MANUAL";
    public static final String SYSTEM = "SYSTEM";

    private DemoHistoryRules() {
    }

    /**
     * @param status        NORMAL / DELAYED / MISSED
     * @param decisionSource MANUAL(정상·늦게 복용) 또는 SYSTEM(미복용)
     * @param takenAt       복용 시각. 미복용이면 null
     */
    public record Dose(TimingSlot slot, LocalDate date, OffsetDateTime scheduledAt, OffsetDateTime normalUntil,
                       OffsetDateTime closeAt, String status, OffsetDateTime decidedAt, OffsetDateTime takenAt,
                       String decisionSource) {
    }

    /** @param rxIndex 시연 처방의 순번(A칸 0, B칸 1) */
    public static List<Dose> build(int rxIndex, DemoDataPlan.Rx rx, OffsetDateTime now, ZoneId zone) {
        LocalDate today = now.atZoneSameInstant(zone).toLocalDate();
        LocalDate first = rx.medications().stream().map(DemoDataPlan.Med::startDate).min(LocalDate::compareTo).orElse(today);
        List<Dose> result = new ArrayList<>();
        Map<TimingSlot, LocalTime> times = new TreeMap<>(rx.doseTimes());
        for (LocalDate date = first; !date.isAfter(today); date = date.plusDays(1)) {
            for (Map.Entry<TimingSlot, LocalTime> e : times.entrySet()) {
                TimingSlot slot = e.getKey();
                final LocalDate d = date;
                boolean hasItem = rx.medications().stream().anyMatch(m -> m.slots().contains(slot)
                        && !d.isBefore(m.startDate()) && !d.isAfter(m.startDate().plusDays(m.totalDays() - 1L)));
                if (!hasItem) {
                    continue;
                }
                OffsetDateTime scheduledAt = ZonedDateTime.of(date, e.getValue(), zone).toOffsetDateTime();
                OffsetDateTime endOfDay = ZonedDateTime.of(date, LocalTime.of(23, 59, 59), zone).toOffsetDateTime();
                OffsetDateTime closeAt = scheduledAt.plusMinutes(ScheduleRules.closeAfterMin(e.getValue()));
                if (closeAt.isAfter(endOfDay)) {
                    closeAt = endOfDay;
                }
                int win = ScheduleRules.normalWindowMin(e.getValue());
                OffsetDateTime normalUntil = scheduledAt.plusMinutes(win);

                boolean todayMorning = date.equals(today) && slot == TimingSlot.MORNING;
                if (!todayMorning && closeAt.isAfter(now)) {
                    continue;
                }
                long dayIndex = ChronoUnit.DAYS.between(first, date);
                int n = (int) (dayIndex * 5 + slot.ordinal() * 3 + rxIndex * 2 + 4);
                int r = Math.floorMod(n, 13);
                String status = NORMAL;
                if (!(rxIndex == 1 && slot == TimingSlot.MORNING) && !todayMorning) {
                    status = r == 0 ? MISSED : (r == 6 || r == 9 ? DELAYED : NORMAL);
                }

                if (MISSED.equals(status)) {
                    result.add(new Dose(slot, date, scheduledAt, normalUntil, closeAt, MISSED, closeAt, null, SYSTEM));
                } else if (DELAYED.equals(status)) {
                    OffsetDateTime taken = normalUntil.plusMinutes(10 + Math.floorMod(n * 11, 40));
                    if (!taken.isBefore(closeAt)) {
                        taken = closeAt.minusMinutes(1);
                    }
                    result.add(new Dose(slot, date, scheduledAt, normalUntil, closeAt, DELAYED, taken, taken, MANUAL));
                } else {
                    OffsetDateTime taken = scheduledAt.plusMinutes(Math.min(2 + Math.floorMod(n * 7, 20), win));
                    if (todayMorning && taken.isAfter(now)) {
                        taken = now;   // 아직 시각 전에 초기화했어도 "방금 먹은" 상태로 둔다
                    }
                    result.add(new Dose(slot, date, scheduledAt, normalUntil, closeAt, NORMAL, taken, taken, MANUAL));
                }
            }
        }
        return result;
    }
}