package com.clinical.backend.service;

import com.clinical.backend.dto.VoiceExtractResponse;
import com.clinical.backend.dto.VoiceExtractResponse.DrugEntry;
import com.itextpdf.io.font.constants.StandardFonts;
import com.itextpdf.kernel.colors.ColorConstants;
import com.itextpdf.kernel.colors.DeviceRgb;
import com.itextpdf.kernel.font.PdfFont;
import com.itextpdf.kernel.font.PdfFontFactory;
import com.itextpdf.kernel.geom.PageSize;
import com.itextpdf.kernel.pdf.PdfDocument;
import com.itextpdf.kernel.pdf.PdfWriter;
import com.itextpdf.layout.Document;
import com.itextpdf.layout.borders.Border;
import com.itextpdf.layout.borders.SolidBorder;
import com.itextpdf.layout.element.*;
import com.itextpdf.layout.properties.HorizontalAlignment;
import com.itextpdf.layout.properties.TextAlignment;
import com.itextpdf.layout.properties.UnitValue;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@Slf4j
public class PdfGeneratorService {

    private static final DeviceRgb BRAND_BLUE = new DeviceRgb(62, 84, 245);   // #3E54F5
    private static final DeviceRgb BRAND_INDIGO = new DeviceRgb(99, 102, 241);  // #6366F1
    private static final DeviceRgb LIGHT_BG = new DeviceRgb(248, 249, 255);    // near-white
    private static final DeviceRgb GREY = new DeviceRgb(107, 114, 128);
    private static final DeviceRgb SUCCESS = new DeviceRgb(22, 163, 74);
    private static final DeviceRgb WARNING = new DeviceRgb(234, 179, 8);
    private static final DeviceRgb DANGER = new DeviceRgb(220, 38, 38);
    private static final DeviceRgb BORDER_COLOR = new DeviceRgb(229, 231, 235);

    public byte[] generatePrescriptionPdf(VoiceExtractResponse prescription) {
        log.info("Generating PDF for {} drug(s)", prescription.getDrugs().size());

        ByteArrayOutputStream baos = new ByteArrayOutputStream();

        try {
            PdfWriter writer = new PdfWriter(baos);
            PdfDocument pdf = new PdfDocument(writer);
            Document document = new Document(pdf, PageSize.A4);
            document.setMargins(36, 48, 36, 48);

            PdfFont regular = PdfFontFactory.createFont(StandardFonts.HELVETICA);
            PdfFont bold = PdfFontFactory.createFont(StandardFonts.HELVETICA_BOLD);
            PdfFont italic = PdfFontFactory.createFont(StandardFonts.HELVETICA_OBLIQUE);

            // ─── HEADER ───────────────────────────────────────────────────────────
            Table headerTable = new Table(UnitValue.createPercentArray(new float[]{60, 40}))
                    .setWidth(UnitValue.createPercentValue(100))
                    .setBorder(Border.NO_BORDER);

            // Left: Clinic name
            Cell leftCell = new Cell().setBorder(Border.NO_BORDER).setPaddingBottom(8);
            leftCell.add(new Paragraph("Rx").setFont(bold).setFontSize(32).setFontColor(BRAND_BLUE).setMarginBottom(2));
            leftCell.add(new Paragraph("Clinical AI Prescription").setFont(bold).setFontSize(13).setFontColor(BRAND_INDIGO));
            leftCell.add(new Paragraph("AI-Powered Voice Prescription System").setFont(italic).setFontSize(9).setFontColor(GREY));
            headerTable.addCell(leftCell);

            // Right: Date/Time + confidence
            Cell rightCell = new Cell().setBorder(Border.NO_BORDER).setTextAlignment(TextAlignment.RIGHT).setPaddingBottom(8);
            String dateTime = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a"));
            rightCell.add(new Paragraph("Date: " + dateTime).setFont(regular).setFontSize(9).setFontColor(GREY).setMarginBottom(4));

            // Confidence badge (colored text)
            String conf = prescription.getConfidence() != null ? prescription.getConfidence() : "MEDIUM";
            DeviceRgb confColor = switch (conf) {
                case "HIGH" -> SUCCESS;
                case "MEDIUM" -> WARNING;
                default -> DANGER;
            };
            rightCell.add(new Paragraph("Confidence: " + conf).setFont(bold).setFontSize(9).setFontColor(confColor));
            headerTable.addCell(rightCell);

            document.add(headerTable);

            // Divider line
            document.add(new LineSeparator(new com.itextpdf.kernel.pdf.canvas.draw.SolidLine(1.5f))
                    .setStrokeColor(BRAND_BLUE)
                    .setMarginBottom(16));

            // ─── TRANSCRIPT ───────────────────────────────────────────────────────
            if (prescription.getRawText() != null && !prescription.getRawText().isBlank()) {
                Paragraph transcriptLabel = new Paragraph("Voice Transcript:")
                        .setFont(bold).setFontSize(9).setFontColor(GREY).setMarginBottom(4);
                document.add(transcriptLabel);

                Paragraph transcriptText = new Paragraph("\"" + prescription.getRawText() + "\"")
                        .setFont(italic).setFontSize(9).setFontColor(GREY)
                        .setBorder(new SolidBorder(BORDER_COLOR, 1))
                        .setBackgroundColor(LIGHT_BG)
                        .setPadding(8)
                        .setMarginBottom(16);
                document.add(transcriptText);
            }

            // ─── DRUGS TABLE ──────────────────────────────────────────────────────
            Paragraph drugsTitle = new Paragraph("Prescribed Medications")
                    .setFont(bold).setFontSize(13).setFontColor(BRAND_BLUE).setMarginBottom(10);
            document.add(drugsTitle);

            List<DrugEntry> drugs = prescription.getDrugs();

            if (drugs != null && !drugs.isEmpty()) {
                // Column header row
                Table drugsTable = new Table(UnitValue.createPercentArray(new float[]{28, 14, 22, 18, 18}))
                        .setWidth(UnitValue.createPercentValue(100))
                        .setMarginBottom(16);

                // Table header cells
                String[] headers = {"Drug Name", "Dosage", "Frequency", "Duration", "Instructions"};
                for (String h : headers) {
                    drugsTable.addHeaderCell(
                            new Cell()
                                    .setBackgroundColor(BRAND_BLUE)
                                    .setPadding(7)
                                    .setBorder(Border.NO_BORDER)
                                    .add(new Paragraph(h).setFont(bold).setFontSize(9).setFontColor(ColorConstants.WHITE))
                    );
                }

                // Table body rows
                boolean alt = false;
                for (DrugEntry drug : drugs) {
                    DeviceRgb rowBg = alt ? LIGHT_BG : new DeviceRgb(255, 255, 255);
                    addDrugRow(drugsTable, drug, rowBg, regular, bold);
                    alt = !alt;
                }

                document.add(drugsTable);
            }

            // ─── NOTES ────────────────────────────────────────────────────────────
            if (prescription.getNotes() != null && !prescription.getNotes().isBlank()) {
                document.add(new Paragraph("Notes: " + prescription.getNotes())
                        .setFont(italic).setFontSize(9).setFontColor(GREY).setMarginBottom(12));
            }

            // ─── GENERAL INSTRUCTIONS ─────────────────────────────────────────────
            document.add(new Paragraph("General Instructions")
                    .setFont(bold).setFontSize(10).setFontColor(BRAND_INDIGO).setMarginBottom(6));

            List<String> generalInstructions = List.of(
                    "Take medicines as prescribed. Do not self-medicate.",
                    "Complete the full course of antibiotics even if you feel better.",
                    "If any adverse reaction occurs, consult your doctor immediately.",
                    "Keep all medicines out of reach of children.",
                    "Store medicines as directed on the packaging."
            );

            for (String instruction : generalInstructions) {
                document.add(new Paragraph("• " + instruction)
                        .setFont(regular).setFontSize(9).setFontColor(GREY).setMarginBottom(2));
            }

            // ─── FOOTER ───────────────────────────────────────────────────────────
            document.add(new LineSeparator(new com.itextpdf.kernel.pdf.canvas.draw.DashedLine())
                    .setStrokeColor(BORDER_COLOR)
                    .setMarginTop(20)
                    .setMarginBottom(8));

            document.add(new Paragraph("This prescription was generated by Clinical AI Voice System using Sarvam AI speech recognition.\n" +
                    "This is for clinical demonstration purposes. Always consult a licensed healthcare professional.")
                    .setFont(italic).setFontSize(8).setFontColor(GREY)
                    .setTextAlignment(TextAlignment.CENTER));

            document.close();

        } catch (Exception e) {
            log.error("PDF generation failed", e);
            throw new RuntimeException("Failed to generate prescription PDF: " + e.getMessage(), e);
        }

        return baos.toByteArray();
    }

    private void addDrugRow(Table table, DrugEntry drug, DeviceRgb bg, PdfFont regular, PdfFont bold) {
        String[] values = {
                drug.getDrugName(),
                drug.getDosage(),
                drug.getFrequency(),
                drug.getDuration(),
                drug.getInstructions() != null && !drug.getInstructions().isBlank()
                        ? drug.getInstructions() : "—"
        };

        for (int i = 0; i < values.length; i++) {
            PdfFont font = i == 0 ? bold : regular;
            table.addCell(
                    new Cell()
                            .setBackgroundColor(bg)
                            .setPadding(7)
                            .setBorder(Border.NO_BORDER)
                            .setBorderBottom(new SolidBorder(BORDER_COLOR, 0.5f))
                            .add(new Paragraph(values[i] != null ? values[i] : "—")
                                    .setFont(font).setFontSize(9).setFontColor(new DeviceRgb(17, 24, 39)))
            );
        }
    }
}
