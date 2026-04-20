package com.clinical.backend.service;

import com.clinical.backend.dto.VoiceExtractResponse;
import com.clinical.backend.dto.VoiceExtractResponse.DrugEntry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.*;

/**
 * Lightweight NLP parser that extracts structured prescription fields
 * from English and Hinglish (Hindi + English mixed) transcripts.
 *
 * No external ML dependency — pure Java regex + synonym maps.
 */
@Service
@Slf4j
public class PrescriptionExtractorService {

    // ─── Drug synonym dictionary ────────────────────────────────────────────────
    // Maps common brand names, Hinglish spellings, and generics to canonical names
    private static final Map<String, String> DRUG_SYNONYMS = new LinkedHashMap<>();
    static {
        DRUG_SYNONYMS.put("dolo", "Paracetamol");
        DRUG_SYNONYMS.put("crocin", "Paracetamol");
        DRUG_SYNONYMS.put("calpol", "Paracetamol");
        DRUG_SYNONYMS.put("paracetamol", "Paracetamol");
        DRUG_SYNONYMS.put("pcm", "Paracetamol");
        DRUG_SYNONYMS.put("amoxicillin", "Amoxicillin");
        DRUG_SYNONYMS.put("amoxyclav", "Amoxicillin + Clavulanate");
        DRUG_SYNONYMS.put("augmentin", "Amoxicillin + Clavulanate");
        DRUG_SYNONYMS.put("azithromycin", "Azithromycin");
        DRUG_SYNONYMS.put("zithromax", "Azithromycin");
        DRUG_SYNONYMS.put("azee", "Azithromycin");
        DRUG_SYNONYMS.put("ibuprofen", "Ibuprofen");
        DRUG_SYNONYMS.put("brufen", "Ibuprofen");
        DRUG_SYNONYMS.put("combiflam", "Ibuprofen + Paracetamol");
        DRUG_SYNONYMS.put("metformin", "Metformin");
        DRUG_SYNONYMS.put("glycomet", "Metformin");
        DRUG_SYNONYMS.put("atorvastatin", "Atorvastatin");
        DRUG_SYNONYMS.put("lipitor", "Atorvastatin");
        DRUG_SYNONYMS.put("amlodipine", "Amlodipine");
        DRUG_SYNONYMS.put("norvasc", "Amlodipine");
        DRUG_SYNONYMS.put("omeprazole", "Omeprazole");
        DRUG_SYNONYMS.put("omez", "Omeprazole");
        DRUG_SYNONYMS.put("pantoprazole", "Pantoprazole");
        DRUG_SYNONYMS.put("pan", "Pantoprazole");
        DRUG_SYNONYMS.put("cetirizine", "Cetirizine");
        DRUG_SYNONYMS.put("cetzine", "Cetirizine");
        DRUG_SYNONYMS.put("montek", "Montelukast");
        DRUG_SYNONYMS.put("montelukast", "Montelukast");
        DRUG_SYNONYMS.put("ciprofloxacin", "Ciprofloxacin");
        DRUG_SYNONYMS.put("cipro", "Ciprofloxacin");
        DRUG_SYNONYMS.put("metronidazole", "Metronidazole");
        DRUG_SYNONYMS.put("metrogyl", "Metronidazole");
        DRUG_SYNONYMS.put("diclofenac", "Diclofenac");
        DRUG_SYNONYMS.put("voveran", "Diclofenac");
        DRUG_SYNONYMS.put("ranitidine", "Ranitidine");
        DRUG_SYNONYMS.put("rantac", "Ranitidine");
        DRUG_SYNONYMS.put("cefix", "Cefixime");
        DRUG_SYNONYMS.put("cefixime", "Cefixime");
        DRUG_SYNONYMS.put("levocetrizine", "Levocetirizine");
        DRUG_SYNONYMS.put("levocetirizine", "Levocetirizine");
        DRUG_SYNONYMS.put("telma", "Telmisartan");
        DRUG_SYNONYMS.put("telmisartan", "Telmisartan");
        DRUG_SYNONYMS.put("aspirin", "Aspirin");
        DRUG_SYNONYMS.put("ecosprin", "Aspirin");
        DRUG_SYNONYMS.put("vitamin c", "Vitamin C");
        DRUG_SYNONYMS.put("limcee", "Vitamin C");
        DRUG_SYNONYMS.put("vitamin d", "Vitamin D3");
        DRUG_SYNONYMS.put("d3", "Vitamin D3");
        DRUG_SYNONYMS.put("calcirol", "Vitamin D3");
        DRUG_SYNONYMS.put("vitamin b12", "Vitamin B12");
        DRUG_SYNONYMS.put("methylcobalamin", "Vitamin B12");
        DRUG_SYNONYMS.put("neurobion", "Vitamin B Complex");
        DRUG_SYNONYMS.put("sinarest", "Cetirizine + Paracetamol");
        DRUG_SYNONYMS.put("alex", "Chlorpheniramine + Dextromethorphan");
        DRUG_SYNONYMS.put("benadryl", "Diphenhydramine");
    }

    // ─── Dosage patterns ────────────────────────────────────────────────────────
    // Matches: 500mg, 650 mg, 250MG, 1g, 2.5g etc.
    private static final Pattern DOSAGE_PATTERN = Pattern.compile(
            "\\b(\\d+(?:\\.\\d+)?\\s*(?:mg|g|mcg|ml|iu|units?))\\b",
            Pattern.CASE_INSENSITIVE
    );

    // ─── Frequency maps ─────────────────────────────────────────────────────────
    private static final Map<String, String> FREQUENCY_MAP = new LinkedHashMap<>();
    static {
        // English
        FREQUENCY_MAP.put("once a day|once daily|one time|od|qd", "Once Daily");
        FREQUENCY_MAP.put("twice a day|twice daily|two times|bid|bd|2 times", "Twice Daily");
        FREQUENCY_MAP.put("three times a day|thrice|tid|tds|3 times", "Three Times Daily");
        FREQUENCY_MAP.put("four times a day|qid|4 times", "Four Times Daily");
        FREQUENCY_MAP.put("every 8 hours|every eight hours", "Every 8 Hours");
        FREQUENCY_MAP.put("every 6 hours|every six hours", "Every 6 Hours");
        FREQUENCY_MAP.put("every 12 hours|every twelve hours", "Every 12 Hours");
        FREQUENCY_MAP.put("at night|bedtime|hs|night", "Once at Night");
        FREQUENCY_MAP.put("morning|morning only|in the morning", "Once in Morning");
        FREQUENCY_MAP.put("sos|as needed|when required|prn", "As Needed (SOS)");
        // Hinglish
        FREQUENCY_MAP.put("ek baar|ek bar|roz ek baar|din mein ek", "Once Daily");
        FREQUENCY_MAP.put("do baar|2 baar|din mein do|roz do baar|do bar", "Twice Daily");
        FREQUENCY_MAP.put("teen baar|3 baar|tin baar|teen bar", "Three Times Daily");
        FREQUENCY_MAP.put("raat ko|raat mein|sone se pehle", "Once at Night");
        FREQUENCY_MAP.put("subah|savere|subah ko", "Once in Morning");
    }

    // ─── Duration maps ──────────────────────────────────────────────────────────
    private static final Pattern DURATION_EN_PATTERN = Pattern.compile(
            "\\b(?:for\\s+)?(\\d+)\\s*(day|days|week|weeks|month|months)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern DURATION_HI_PATTERN = Pattern.compile(
            "\\b(\\d+|ek|do|teen|chaar|paanch|chhe|saat|aath|nau|das)\\s*(din|hafte|mahine|week|weeks)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Map<String, Integer> HINDI_NUMBERS = Map.of(
            "ek", 1, "do", 2, "teen", 3, "chaar", 4, "paanch", 5,
            "chhe", 6, "saat", 7, "aath", 8, "nau", 9, "das", 10
    );

    // ─── Public API ─────────────────────────────────────────────────────────────

    public VoiceExtractResponse extract(String rawTranscript) {
        log.info("Extracting prescription from transcript: {}", rawTranscript);
        String text = rawTranscript.toLowerCase().trim();

        List<DrugEntry> drugs = new ArrayList<>();

        // Split transcript into drug segments if multiple drugs mentioned
        // Simple heuristic: split on "and also" / "aur" / "plus" / comma between drug names
        String[] segments = splitIntoSegments(text);

        for (String segment : segments) {
            String drug = extractDrugName(segment);
            if (drug != null) {
                String dosage = extractDosage(segment);
                String frequency = extractFrequency(segment);
                String duration = extractDuration(segment);
                String instructions = buildInstructions(segment, drug, frequency);

                drugs.add(DrugEntry.builder()
                        .drugName(drug)
                        .dosage(dosage != null ? dosage : "As directed")
                        .frequency(frequency != null ? frequency : "As directed")
                        .duration(duration != null ? duration : "As directed")
                        .instructions(instructions)
                        .build());
            }
        }

        // If no drugs found via dictionary, extract the first unrecognised noun as drug
        if (drugs.isEmpty()) {
            drugs.add(DrugEntry.builder()
                    .drugName("Unknown — Please edit")
                    .dosage(extractDosage(text) != null ? extractDosage(text) : "As directed")
                    .frequency(extractFrequency(text) != null ? extractFrequency(text) : "As directed")
                    .duration(extractDuration(text) != null ? extractDuration(text) : "As directed")
                    .instructions("Manually verify this prescription")
                    .build());
        }

        int matched = 0;
        DrugEntry first = drugs.get(0);
        if (!first.getDrugName().contains("Unknown")) matched++;
        if (!first.getDosage().equals("As directed")) matched++;
        if (!first.getFrequency().equals("As directed")) matched++;
        if (!first.getDuration().equals("As directed")) matched++;

        String confidence = matched >= 3 ? "HIGH" : matched == 2 ? "MEDIUM" : "LOW";

        return VoiceExtractResponse.builder()
                .rawText(rawTranscript)
                .drugs(drugs)
                .confidence(confidence)
                .notes(drugs.size() > 1 ? drugs.size() + " medications detected" : null)
                .build();
    }

    // ─── Private helpers ─────────────────────────────────────────────────────────

    private String[] splitIntoSegments(String text) {
        // Try to split on natural separators between drug mentions
        String[] parts = text.split("(?i)\\s+(?:and also|then|aur phir|phr|phir|also give)\\s+");
        return parts.length > 1 ? parts : new String[]{text};
    }

    private String extractDrugName(String text) {
        // Longest match wins (prevents "pan" matching before "pantoprazole")
        String best = null;
        int bestLen = 0;
        for (Map.Entry<String, String> entry : DRUG_SYNONYMS.entrySet()) {
            String key = entry.getKey();
            if (text.contains(key) && key.length() > bestLen) {
                best = entry.getValue();
                bestLen = key.length();
            }
        }
        return best;
    }

    private String extractDosage(String text) {
        Matcher m = DOSAGE_PATTERN.matcher(text);
        if (m.find()) {
            return m.group(1).trim().replaceAll("\\s+", "").toUpperCase();
        }
        return null;
    }

    private String extractFrequency(String text) {
        for (Map.Entry<String, String> entry : FREQUENCY_MAP.entrySet()) {
            String[] patterns = entry.getKey().split("\\|");
            for (String p : patterns) {
                if (text.contains(p.trim())) {
                    return entry.getValue();
                }
            }
        }
        return null;
    }

    private String extractDuration(String text) {
        // English pattern: "for 5 days", "3 weeks"
        Matcher enM = DURATION_EN_PATTERN.matcher(text);
        if (enM.find()) {
            int num = Integer.parseInt(enM.group(1));
            String unit = enM.group(2).toLowerCase();
            return formatDuration(num, unit);
        }
        // Hindi pattern: "teen din", "do hafte"
        Matcher hiM = DURATION_HI_PATTERN.matcher(text);
        if (hiM.find()) {
            String numStr = hiM.group(1).toLowerCase();
            String unit = hiM.group(2).toLowerCase();
            int num;
            try {
                num = Integer.parseInt(numStr);
            } catch (NumberFormatException e) {
                num = HINDI_NUMBERS.getOrDefault(numStr, 1);
            }
            // map Hindi units
            if (unit.equals("din")) unit = "day";
            else if (unit.startsWith("hafte") || unit.startsWith("week")) unit = "week";
            else if (unit.startsWith("mahine")) unit = "month";
            return formatDuration(num, unit);
        }
        return null;
    }

    private String formatDuration(int num, String unit) {
        String label = num == 1 ? unit : unit + "s";
        // Capitalize
        label = label.substring(0, 1).toUpperCase() + label.substring(1);
        return num + " " + label;
    }

    private String buildInstructions(String text, String drug, String frequency) {
        StringBuilder sb = new StringBuilder();
        // Check for meal instructions
        if (text.contains("after food") || text.contains("after meal") || text.contains("after eating")
                || text.contains("khana khane ke baad") || text.contains("khane ke baad")) {
            sb.append("Take after food. ");
        } else if (text.contains("before food") || text.contains("empty stomach") || text.contains("khali pet")) {
            sb.append("Take on empty stomach. ");
        } else if (text.contains("with water") || text.contains("paani ke saath")) {
            sb.append("Take with water. ");
        }
        // Check for avoid alcohol
        if (text.contains("avoid alcohol") || text.contains("sharab nahi")) {
            sb.append("Avoid alcohol. ");
        }
        return sb.toString().trim();
    }
}
