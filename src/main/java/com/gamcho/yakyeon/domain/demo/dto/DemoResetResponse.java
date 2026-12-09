package com.gamcho.yakyeon.domain.demo.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/** POST /patients/{patientId}/demo-reset 결과. notice 이하는 모두 앱이 있으면 보여주는 선택 항목이다. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DemoResetResponse(
        @JsonProperty("notice") String notice,
        @JsonProperty("device") DeviceInfo device,
        @JsonProperty("compartments") List<CompartmentInfo> compartments,
        @JsonProperty("interaction_warnings") Integer interactionWarnings
) {
    public record DeviceInfo(@JsonProperty("schedule_version") Integer scheduleVersion) {
    }

    public record CompartmentInfo(
            @JsonProperty("compartment_no") int compartmentNo,
            @JsonProperty("prescription_id") Long prescriptionId,
            @JsonProperty("medications") List<MedicationInfo> medications
    ) {
    }

    /** matched=false이면 약물 DB에서 이름을 찾지 못해 직접 입력한 약으로 등록됐다는 뜻이다 (병용금기 검사 대상에서 빠진다) */
    public record MedicationInfo(
            @JsonProperty("medication_id") Long medicationId,
            @JsonProperty("name") String name,
            @JsonProperty("matched") boolean matched
    ) {
    }
}