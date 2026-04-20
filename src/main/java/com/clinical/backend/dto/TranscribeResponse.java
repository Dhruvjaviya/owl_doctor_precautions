package com.clinical.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TranscribeResponse {
    private String transcript;
    private String languageCode;
    private String source; // "sarvam" or "fallback"
}
