package com.gamcho.yakyeon.domain.demo.controller;

import com.gamcho.yakyeon.domain.demo.dto.DemoResetAvailabilityResponse;
import com.gamcho.yakyeon.domain.demo.dto.DemoResetResponse;
import com.gamcho.yakyeon.domain.demo.service.DemoResetService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** 부스 시연용 데이터 초기화. 환경변수로 허용한 계정·복약자만 쓸 수 있다 (기본 꺼짐). */
@RestController
@RequiredArgsConstructor
public class DemoResetController {

    private final DemoResetService demoResetService;

    @GetMapping("/patients/{patientId}/demo-reset")
    public ResponseEntity<DemoResetAvailabilityResponse> availability(
            @AuthenticationPrincipal Long userId,
            @PathVariable("patientId") Long patientId) {
        return ResponseEntity.ok(demoResetService.availability(userId, patientId));
    }

    @PostMapping("/patients/{patientId}/demo-reset")
    public ResponseEntity<DemoResetResponse> reset(
            @AuthenticationPrincipal Long userId,
            @PathVariable("patientId") Long patientId) {
        return ResponseEntity.ok(demoResetService.reset(userId, patientId));
    }
}