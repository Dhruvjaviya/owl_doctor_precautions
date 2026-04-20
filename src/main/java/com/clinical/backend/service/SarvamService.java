package com.clinical.backend.service;

import com.clinical.backend.dto.TranscribeResponse;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.multipart.MultipartFile;

@Service
@Slf4j
public class SarvamService {

    @Value("${sarvam.api-key}")
    private String apiKey;

    @Value("${sarvam.stt-url}")
    private String sttUrl;

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Calls Sarvam AI speech-to-text-translate API using Spring RestTemplate.
     * Acceptable audio: webm, ogg, mp3, wav, flac (up to 25MB).
     */
    public TranscribeResponse transcribe(MultipartFile audioFile) throws Exception {
        log.info("Transcribing audio: {} bytes, type={}", audioFile.getSize(), audioFile.getContentType());

        // Build multipart body
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.set("api-subscription-key", apiKey);

        // Wrap bytes as a named resource so RestTemplate sends correct filename
        byte[] audioBytes = audioFile.getBytes();
        String filename = resolveFilename(audioFile.getOriginalFilename(), audioFile.getContentType());

        ByteArrayResource audioResource = new ByteArrayResource(audioBytes) {
            @Override
            public String getFilename() {
                return filename;
            }
        };

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", audioResource);
        body.add("language_code", "hi-IN");   // hi-IN handles Hindi + Hinglish best
        body.add("model", "saaras:v2");       // correct model for speech-to-text-translate

        HttpEntity<MultiValueMap<String, Object>> requestEntity = new HttpEntity<>(body, headers);

        try {
            log.info("Calling Sarvam AI at: {}", sttUrl);
            ResponseEntity<String> response = restTemplate.postForEntity(sttUrl, requestEntity, String.class);

            String responseBody = response.getBody();
            log.info("Sarvam response [{}]: {}", response.getStatusCode(), responseBody);

            JsonNode root = objectMapper.readTree(responseBody);
            String transcript = root.path("transcript").asText("");
            String detectedLang = root.path("language_code").asText("hi-IN");

            if (transcript.isBlank()) {
                log.warn("Sarvam returned empty transcript. Full response: {}", responseBody);
                throw new RuntimeException("No speech detected. Please speak clearly and try again.");
            }

            log.info("Transcription success! Language: {}, Length: {}", detectedLang, transcript.length());
            return TranscribeResponse.builder()
                    .transcript(transcript)
                    .languageCode(detectedLang)
                    .source("sarvam")
                    .build();

        } catch (HttpClientErrorException e) {
            // 4xx errors from Sarvam (bad request, auth, etc.)
            log.error("Sarvam API client error [{}]: {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new RuntimeException("Sarvam API error " + e.getStatusCode() + ": " + e.getResponseBodyAsString());

        } catch (HttpServerErrorException e) {
            // 5xx errors from Sarvam
            log.error("Sarvam API server error [{}]: {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new RuntimeException("Sarvam server error " + e.getStatusCode() + ". Try again shortly.");

        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            log.error("Unexpected error calling Sarvam", e);
            throw new RuntimeException("Transcription failed: " + e.getMessage(), e);
        }
    }

    private String resolveFilename(String original, String contentType) {
        // If original name already has a valid extension, use it
        if (original != null && original.matches(".*\\.(wav|mp3|ogg|webm|flac|aac)$")) {
            return original;
        }
        // Derive from content type
        if (contentType != null) {
            String base = contentType.split(";")[0].trim().toLowerCase();
            if (base.contains("ogg"))  return "audio.ogg";
            if (base.contains("wav"))  return "audio.wav";
            if (base.contains("mp3") || base.contains("mpeg")) return "audio.mp3";
            if (base.contains("flac")) return "audio.flac";
        }
        return "audio.webm"; // default
    }
}
