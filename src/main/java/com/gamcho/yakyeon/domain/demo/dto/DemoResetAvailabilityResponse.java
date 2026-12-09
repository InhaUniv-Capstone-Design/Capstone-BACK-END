package com.gamcho.yakyeon.domain.demo.dto;

/** GET /patients/{patientId}/demo-reset - 앱은 available이 true일 때만 "시연 데이터 초기화" 버튼을 보여준다. */
public record DemoResetAvailabilityResponse(boolean available) {
}