package com.clinical.backend.controller;

import com.clinical.backend.dto.TranscribeResponse;
import com.clinical.backend.dto.VoiceExtractRequest;
import com.clinical.backend.dto.VoiceExtractResponse;
import com.clinical.backend.service.PdfGeneratorService;
import com.clinical.backend.service.PrescriptionExtractorService;
import com.clinical.backend.service.SarvamService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@RestController
@RequestMapping("/api/voice")
@RequiredArgsConstructor
@Slf4j
public class VoiceController {

    private final SarvamService sarvamService;
    private final PrescriptionExtractorService extractorService;
    private final PdfGeneratorService pdfGeneratorService;

    /**
     * POST /api/voice/transcribe
     * Accepts an audio file (webm/wav/mp3/ogg) and returns the transcript via Sarvam AI.
     */
    @PostMapping(value = "/transcribe", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<TranscribeResponse> transcribe(
            @RequestParam("audio") MultipartFile audioFile) {

        log.info("Received audio file: name={}, size={}, type={}",
                audioFile.getOriginalFilename(), audioFile.getSize(), audioFile.getContentType());

        if (audioFile.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(TranscribeResponse.builder()
                            .transcript("")
                            .source("error")
                            .build());
        }

        try {
            TranscribeResponse response = sarvamService.transcribe(audioFile);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("Transcription failed", e);
            return ResponseEntity.internalServerError()
                    .body(TranscribeResponse.builder()
                            .transcript("")
                            .languageCode("unknown")
                            .source("error")
                            .build());
        }
    }

    /**
     * POST /api/voice/extract
     * Accepts a transcript string and returns structured prescription fields.
     */
    @PostMapping("/extract")
    public ResponseEntity<VoiceExtractResponse> extract(
            @Valid @RequestBody VoiceExtractRequest request) {

        log.info("Extracting prescription from transcript: {}", request.getTranscript());
        VoiceExtractResponse response = extractorService.extract(request.getTranscript());
        return ResponseEntity.ok(response);
    }

    /**
     * POST /api/voice/pdf
     * Accepts structured prescription data and returns a downloadable PDF binary.
     * Using POST so we can send the full VoiceExtractResponse as JSON body.
     */
    @PostMapping(value = "/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> generatePdf(
            @RequestBody VoiceExtractResponse prescription) {

        log.info("Generating PDF for prescription with {} drug(s)", 
                prescription.getDrugs() != null ? prescription.getDrugs().size() : 0);

        byte[] pdfBytes = pdfGeneratorService.generatePrescriptionPdf(prescription);

        String filename = "prescription_" 
                + LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd")) 
                + ".pdf";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(
                ContentDisposition.attachment().filename(filename).build()
        );
        headers.setContentLength(pdfBytes.length);

        return ResponseEntity.ok().headers(headers).body(pdfBytes);
    }
}
