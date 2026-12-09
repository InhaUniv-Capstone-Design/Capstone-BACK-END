package com.gamcho.yakyeon.domain.demo.service;

import java.lang.reflect.Field;

/**
 * 요청 DTO(@Getter만 있고 setter·생성자가 없는 클래스)를 서비스 안에서 만들어 기존 서비스 메서드에 넘기기 위한 도우미.
 * 기존 처방·복용 시각 서비스를 그대로 거쳐야 같은 검증 규칙과 일정 생성이 적용된다.
 * 외부 입력은 쓰지 않고, 이 패키지의 고정 시연 데이터만 넣는다.
 */
final class DemoRequestFactory {

    private DemoRequestFactory() {
    }

    static <T> T create(Class<T> type, Object... fieldAndValue) {
        if (fieldAndValue.length % 2 != 0) {
            throw new IllegalArgumentException("필드 이름과 값은 짝이어야 합니다.");
        }
        try {
            var ctor = type.getDeclaredConstructor();
            ctor.setAccessible(true);
            T target = ctor.newInstance();
            for (int i = 0; i < fieldAndValue.length; i += 2) {
                set(target, (String) fieldAndValue[i], fieldAndValue[i + 1]);
            }
            return target;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(type.getSimpleName() + " 요청을 만들지 못했습니다: " + e.getMessage(), e);
        }
    }

    private static void set(Object target, String name, Object value) throws ReflectiveOperationException {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.set(target, value);
    }
}