package com.gamcho.yakyeon.domain.demo.logic;

import com.gamcho.yakyeon.domain.medication.entity.PatientMedication.MealRelation;
import com.gamcho.yakyeon.domain.medication.entity.TimingSlot;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

/**
 * 시연 초기화 뒤에 다시 넣을 데이터 (스프링·DB 없는 순수 로직). 실제 처방이 아닌 가상의 시연 데이터다.
 *
 * 약통 칸 하나는 처방(약봉지) 하나다. A칸은 신경과 처방, B칸은 류마티스내과 처방이고 모두 1회 1정이다.
 * 기간은 시작일부터 11일(기본 2026-12-08 ~ 12-18). 기본 복용 시각은 아침 08:00, 점심 12:30, 저녁 18:30이다.
 *
 * 메토트렉세이트는 주 1회라서, 하루 1~4회만 있는 현재 구조에 맞춰 "복용일마다 하루짜리 약"으로 넣는다
 * (시작일과 시작일 + 7일, 둘 다 같은 요일). 두 건이 다른 날에 있어도 아스피린과 기간이 겹치는 쪽이 병용금기 검사에 걸린다.
 * 폴산은 메토트렉세이트와 다른 시간대(저녁)에 먹는다.
 */
public final class DemoDataPlan {

    public static final int TOTAL_DAYS = 11;
    /** 칸마다 넣어 두는 약봉지 수. 시연 중 "약을 다 꺼냈다"가 뜨지 않게 넉넉하게 잡는다 (초기화할 때마다 이 값으로 돌아온다) */
    public static final int LOADED_POUCHES_PER_COMPARTMENT = 1000;
    public static final String NOTICE =
            "시연용 가상 데이터입니다. 실제 처방이나 복용 지침이 아닙니다.";

    public static final LocalTime MORNING = LocalTime.of(8, 0);
    public static final LocalTime LUNCH = LocalTime.of(12, 30);
    public static final LocalTime DINNER = LocalTime.of(18, 30);

    private DemoDataPlan() {
    }

    /**
     * @param displayName    앱에 보일 약 이름
     * @param searchKeyword  약물 DB에서 찾을 때 쓰는 제품명 일부
     * @param manufacturer   같은 이름이 여러 업체에 있을 때 고르는 업체명 일부 (없으면 첫 결과)
     * @param mealOffsetMin  식사 전후 시간(분). 식후는 0
     */
    public record Med(String displayName, String searchKeyword, String manufacturer, List<TimingSlot> slots,
                      MealRelation mealRelation, short mealOffsetMin, LocalDate startDate, int totalDays) {
    }

    /** @param doseTimes 처방의 복용 시각. 이 처방의 약이 쓰는 시간대와 정확히 같아야 한다 */
    public record Rx(String hospitalName, int compartmentNo, List<Med> medications, Map<TimingSlot, LocalTime> doseTimes) {
    }

    public static List<Rx> build(LocalDate start) {
        Med aspirin = new Med("아스피린프로텍트정 100mg(바이엘코리아)", "아스피린프로텍트", "바이엘",
                List.of(TimingSlot.MORNING), MealRelation.AFTER_MEAL, (short) 0, start, TOTAL_DAYS);
        Med nexium = new Med("넥시움정 20mg(한국아스트라제네카)", "넥시움", "아스트라제네카",
                List.of(TimingSlot.MORNING), MealRelation.BEFORE_MEAL, (short) 30, start, TOTAL_DAYS);
        Med lipitor = new Med("리피토정 10mg(비아트리스코리아)", "리피토", "비아트리스",
                List.of(TimingSlot.DINNER), MealRelation.AFTER_MEAL, (short) 0, start, TOTAL_DAYS);

        Med methotrexateFirst = new Med("한국유나이티드메토트렉세이트정 2.5mg", "메토트렉세이트", "한국유나이티드",
                List.of(TimingSlot.MORNING), MealRelation.AFTER_MEAL, (short) 0, start, 1);
        Med methotrexateSecond = new Med("한국유나이티드메토트렉세이트정 2.5mg", "메토트렉세이트", "한국유나이티드",
                List.of(TimingSlot.MORNING), MealRelation.AFTER_MEAL, (short) 0, start.plusDays(7), 1);
        Med folicAcid = new Med("일동폴산정 1mg", "일동폴산", "일동",
                List.of(TimingSlot.DINNER), MealRelation.AFTER_MEAL, (short) 0, start, TOTAL_DAYS);

        return List.of(
                new Rx("신경과 (시연용)", 1, List.of(aspirin, nexium, lipitor),
                        Map.of(TimingSlot.MORNING, MORNING, TimingSlot.DINNER, DINNER)),
                new Rx("류마티스내과 (시연용)", 2, List.of(methotrexateFirst, methotrexateSecond, folicAcid),
                        Map.of(TimingSlot.MORNING, MORNING, TimingSlot.DINNER, DINNER)));
    }
}