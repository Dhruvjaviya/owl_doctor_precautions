package com.clinical.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VoiceExtractResponse {
    private String rawText;
    private List<DrugEntry> drugs;
    private String confidence;  // HIGH / MEDIUM / LOW
    private String notes;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DrugEntry {
        private String drugName;
        private String dosage;
        private String frequency;
        private String duration;
        private String instructions;
    }
}
