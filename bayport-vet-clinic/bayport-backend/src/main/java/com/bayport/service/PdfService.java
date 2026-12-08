package com.bayport.service;

import com.lowagie.text.*;
import com.lowagie.text.pdf.*;
import com.lowagie.text.pdf.draw.LineSeparator;
import com.bayport.dto.ReportDailyPosRow;
import com.bayport.dto.ReportNewPatient;
import com.bayport.dto.ReportSummary;
import com.bayport.dto.VaccinationScheduleItem;
import com.bayport.entity.InventoryItem;
import com.bayport.entity.MedicalRecordType;
import com.bayport.entity.Pet;
import com.bayport.entity.PetMedicalRecord;
import com.bayport.entity.Prescription;
import com.bayport.entity.Procedure;
import com.bayport.entity.Reminder;
import com.bayport.service.pdf.PdfColumn;
import com.bayport.service.pdf.PdfDesignTokens;
import com.bayport.service.pdf.PdfLayout;
import com.bayport.service.pdf.PdfReportTheme;
import com.bayport.util.MoneyUtils;
import com.bayport.util.PetAgeFormatter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class PdfService {

    private static final DateTimeFormatter TS =
            DateTimeFormatter.ofPattern("MMMM d, yyyy hh:mm a");
    private static final Color CLINIC_BLUE = new Color(0, 87, 184);
    private static final Color SOFT_BLUE = new Color(235, 243, 255);

    /** Matches printed Bayport prescription pad letterhead. */
    private static final String CLINIC_NAME_LINE = "BAYPORT VETERINARY CLINIC";
    private static final String CLINIC_ADDRESS_LINE = "0383 Quirino, Ave Don Galo, Para\u00f1aque City";
    private static final String CLINIC_PHONE_LINE = "09686332940 / tel no. (02) 82548338";
    private static final String CLINIC_EMAIL_LINE = "bayport.vetclinic@gmail.com";
    /** A4 margin for Rx pad: 15 mm. */
    private static final float RX_MARGIN_PT = 15f * 72f / 25.4f;
    private static final Color RX_NAVY = new Color(0x17, 0x3B, 0x63);
    private static final Color RX_INK = new Color(0x22, 0x22, 0x22);

    private final String uploadDir;
    
    public PdfService(@Value("${bayport.upload-dir:uploads}") String uploadDir) {
        this.uploadDir = (uploadDir == null || uploadDir.isBlank()) ? "uploads" : uploadDir;
    }

    /**
     * Builds the prescription PDF for multiple products. Uses a font/encoding that supports the
     * Philippine Peso sign (₱) so currency renders correctly.
     */
    public byte[] buildPrescriptionPdf(List<Prescription> prescriptions) {
        if (prescriptions == null || prescriptions.isEmpty()) {
            throw new IllegalArgumentException("Prescriptions list cannot be null or empty");
        }

        // Use first prescription for pet/owner/date/prescriber info
        Prescription first = prescriptions.get(0);
        if (first.getPet() == null || first.getPet().trim().isEmpty()) {
            throw new IllegalArgumentException("Prescription must have a pet name");
        }
        if (first.getOwner() == null || first.getOwner().trim().isEmpty()) {
            throw new IllegalArgumentException("Prescription must have an owner name");
        }

        try {
            Document document = new Document(PageSize.A4, RX_MARGIN_PT, RX_MARGIN_PT, RX_MARGIN_PT, RX_MARGIN_PT + 18f);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            PdfWriter writer = PdfWriter.getInstance(document, baos);
            writer.setPageEvent(new PrescriptionFooterEvent());

            document.open();
            document.addTitle("Prescription");

            BaseFont base;
            try {
                base = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            } catch (Exception e) {
                base = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.EMBEDDED);
            }

            BaseFont padBase;
            try {
                padBase = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.EMBEDDED);
            } catch (Exception e) {
                padBase = base;
            }

            Font clinicTitle = new Font(padBase, 16, Font.BOLD, RX_NAVY);
            Font contactLine = new Font(padBase, 9.5f, Font.NORMAL, RX_INK);
            Font fieldLabel = new Font(padBase, 11, Font.NORMAL, RX_INK);
            Font fieldValue = new Font(padBase, 11, Font.NORMAL, RX_INK);
            Font rxSymbol = new Font(padBase, 40, Font.BOLD, RX_NAVY);
            // IDENTITY_H required so circled medication indices (①②…) render like the on-screen Rx pad.
            BaseFont medUnicodeBase = tryLoadRxUnicodeFont();
            if (medUnicodeBase == null) {
                medUnicodeBase = base;
            }
            Font medNameFont = new Font(medUnicodeBase, 11.5f, Font.NORMAL, RX_INK);
            Font medQtyFont = new Font(padBase, 11, Font.NORMAL, RX_INK);
            Font medSigFont = new Font(padBase, 11, Font.NORMAL, RX_INK);
            boolean useCircledBullets = medUnicodeBase != base;
            Font followUpFont = new Font(padBase, 10.5f, Font.NORMAL, RX_INK);
            Font vetDesignationFont = new Font(padBase, 10.5f, Font.NORMAL, RX_INK);

            addPrescriptionPadHeader(document, clinicTitle, contactLine);
            addPrescriptionPadPatientBlock(document, first, fieldLabel, fieldValue);
            addPrescriptionPadRxBody(writer, document, first, prescriptions, clinicTitle, contactLine, fieldLabel, fieldValue,
                    rxSymbol, medNameFont, medQtyFont, medSigFont, useCircledBullets);
            pushPrescriptionFooterDown(writer, document, 110f);
            addPrescriptionPadFooter(document, first, followUpFont, vetDesignationFont);

            document.close();
            return baos.toByteArray();
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Invalid prescription data: " + e.getMessage(), e);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to generate PDF: " + e.getMessage(), e);
        }
    }

    /**
     * Legacy method for single prescription (backwards compatibility).
     */
    public byte[] buildPrescriptionPdf(Prescription prescription) {
        return buildPrescriptionPdf(java.util.Collections.singletonList(prescription));
    }

    /** Prescription pad letterhead — logo + clinic block + thin navy divider. */
    private void addPrescriptionPadHeader(Document document, Font clinicTitle, Font contactLine)
            throws DocumentException {
        PdfPTable top = new PdfPTable(new float[]{0.9f, 4.1f});
        top.setWidthPercentage(100);
        top.getDefaultCell().setBorder(Rectangle.NO_BORDER);
        top.setSpacingAfter(8);

        PdfPCell logoCell = new PdfPCell();
        logoCell.setBorder(Rectangle.NO_BORDER);
        logoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        logoCell.setPaddingRight(12);
        Image logo = tryLoadClinicLogo();
        if (logo != null) {
            logo.scaleToFit(78, 78);
            logoCell.addElement(logo);
        }
        top.addCell(logoCell);

        PdfPCell textCell = new PdfPCell();
        textCell.setBorder(Rectangle.NO_BORDER);
        textCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        textCell.setPaddingLeft(2);
        Paragraph clinic = new Paragraph(CLINIC_NAME_LINE, clinicTitle);
        clinic.setLeading(20f);
        clinic.setSpacingAfter(5);
        textCell.addElement(clinic);
        Paragraph addr = new Paragraph(CLINIC_ADDRESS_LINE, contactLine);
        addr.setLeading(12f);
        textCell.addElement(addr);
        Paragraph phone = new Paragraph("Contact No: " + CLINIC_PHONE_LINE, contactLine);
        phone.setLeading(12f);
        textCell.addElement(phone);
        Paragraph email = new Paragraph("Email: " + CLINIC_EMAIL_LINE, contactLine);
        email.setLeading(12f);
        textCell.addElement(email);
        top.addCell(textCell);
        document.add(top);

        LineSeparator divider = new LineSeparator(0.75f, 100f, RX_NAVY, Element.ALIGN_CENTER, -2);
        document.add(new Chunk(divider));
        Paragraph afterRule = new Paragraph(" ");
        afterRule.setSpacingBefore(8);
        afterRule.setLeading(4f);
        document.add(afterRule);
    }

    private void addPrescriptionPadPatientBlock(Document document, Prescription first, Font label, Font value)
            throws DocumentException {
        PdfPTable row1 = new PdfPTable(new float[]{1.15f, 2.55f, 0.55f, 1.55f});
        row1.setWidthPercentage(100);
        row1.getDefaultCell().setBorder(Rectangle.NO_BORDER);
        row1.getDefaultCell().setPadding(1);
        row1.setSpacingAfter(8);
        row1.addCell(phraseCell("Pet's Name:", label, Rectangle.NO_BORDER));
        row1.addCell(underlinedValueCell(nullToEmpty(first.getPet()), value));
        row1.addCell(phraseCell("Date:", label, Rectangle.NO_BORDER));
        row1.addCell(underlinedValueCell(
                first.getDate() != null ? first.getDate().toString() : "", value));
        document.add(row1);

        PdfPTable row2 = new PdfPTable(new float[]{1.15f, 4.65f});
        row2.setWidthPercentage(100);
        row2.getDefaultCell().setBorder(Rectangle.NO_BORDER);
        row2.getDefaultCell().setPadding(1);
        row2.setSpacingAfter(6);
        row2.addCell(phraseCell("Owner's Name:", label, Rectangle.NO_BORDER));
        row2.addCell(underlinedValueCell(nullToEmpty(first.getOwner()), value));
        document.add(row2);

        Pet petEntity = first.getPetEntity();
        if (petEntity != null && (petEntity.getLastVaccinationDate() != null
                || stringHasText(petEntity.getLastVaccinationPlace())
                || stringHasText(petEntity.getLastVaccinationVet()))) {
            PdfPTable row3 = new PdfPTable(new float[]{1.15f, 4.65f});
            row3.setWidthPercentage(100);
            row3.getDefaultCell().setBorder(Rectangle.NO_BORDER);
            row3.getDefaultCell().setPadding(1);
            row3.setSpacingAfter(4);
            row3.addCell(phraseCell("Last vaccinated:", label, Rectangle.NO_BORDER));
            row3.addCell(underlinedValueCell(formatLastVaccination(petEntity), value));
            document.add(row3);
        }
    }

    private static PdfPCell phraseCell(String text, Font font, int border) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBorder(border);
        cell.setPaddingTop(3);
        cell.setPaddingBottom(3);
        cell.setVerticalAlignment(Element.ALIGN_BOTTOM);
        return cell;
    }

    private static PdfPCell underlinedValueCell(String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "", font));
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderColor(RX_NAVY);
        cell.setBorderWidth(0.6f);
        cell.setPaddingTop(3);
        cell.setPaddingBottom(4);
        cell.setPaddingLeft(2);
        cell.setVerticalAlignment(Element.ALIGN_BOTTOM);
        return cell;
    }

    private static String formatLastVaccination(Pet pet) {
        java.util.List<String> parts = new java.util.ArrayList<>();
        if (pet.getLastVaccinationDate() != null) {
            parts.add(pet.getLastVaccinationDate().toString());
        }
        if (pet.getLastVaccinationPlace() != null && !pet.getLastVaccinationPlace().isBlank()) {
            parts.add(pet.getLastVaccinationPlace().trim());
        }
        if (pet.getLastVaccinationVet() != null && !pet.getLastVaccinationVet().isBlank()) {
            parts.add("Vet: " + pet.getLastVaccinationVet().trim());
        }
        return parts.isEmpty() ? "" : String.join("  \u2022  ", parts);
    }

    private static boolean stringHasText(String s) {
        return s != null && !s.isBlank();
    }

    private void addPrescriptionPadRxBody(PdfWriter writer,
                                          Document document,
                                          Prescription first,
                                          List<Prescription> prescriptions,
                                          Font clinicTitle,
                                          Font contactLine,
                                          Font fieldLabel,
                                          Font fieldValue,
                                          Font rxSymbol,
                                          Font medNameFont,
                                          Font medQtyFont,
                                          Font medSigFont,
                                          boolean useCircledBullets) throws DocumentException {
        // Stacked like the physical pad:
        //   Rx
        //       ①  Medicine …                    # qty
        //               Sig: …
        final float medIndentPt = 32f;
        final float sigIndentPt = 72f;
        final float pageBreakFloor = document.bottom() + 130f;

        Paragraph rxHeading = new Paragraph("Rx", rxSymbol);
        rxHeading.setSpacingBefore(10);
        rxHeading.setSpacingAfter(12);
        rxHeading.setLeading(44f);
        document.add(rxHeading);

        int n = 1;
        for (Prescription rx : prescriptions) {
            String drugLine = nullToEmpty(rx.getDrug());
            if (!nullToEmpty(rx.getDosage()).isBlank()) {
                drugLine = drugLine + " " + rx.getDosage().trim();
            }
            if (drugLine.isBlank()) {
                n++;
                continue;
            }

            // Continue on a new page with the same clinic letterhead when meds would clip.
            if (writer.getVerticalPosition(true) < pageBreakFloor) {
                document.newPage();
                addPrescriptionPadHeader(document, clinicTitle, contactLine);
                addPrescriptionPadPatientBlock(document, first, fieldLabel, fieldValue);
                Paragraph contRx = new Paragraph("Rx", rxSymbol);
                contRx.setSpacingBefore(8);
                contRx.setSpacingAfter(10);
                contRx.setLeading(44f);
                document.add(contRx);
            }

            PdfPTable medRow = new PdfPTable(new float[]{5.2f, 0.9f});
            medRow.setWidthPercentage(100);
            medRow.setSpacingBefore(2);
            medRow.setKeepTogether(true);

            Phrase namePhrase = new Phrase();
            String bullet = useCircledBullets ? prescriptionBullet(n) : (n + ".");
            namePhrase.add(new Chunk(bullet + "  " + drugLine, medNameFont));
            PdfPCell nameCell = new PdfPCell(namePhrase);
            nameCell.setBorder(Rectangle.NO_BORDER);
            nameCell.setPaddingLeft(medIndentPt);
            nameCell.setPaddingBottom(3);
            nameCell.setPaddingTop(2);
            nameCell.setLeading(15f, 0f);
            medRow.addCell(nameCell);

            String qtyText = (rx.getDispenseQty() != null && rx.getDispenseQty() > 0)
                    ? "# " + rx.getDispenseQty() : "#";
            PdfPCell qtyCell = new PdfPCell(new Phrase(qtyText, medQtyFont));
            qtyCell.setBorder(Rectangle.NO_BORDER);
            qtyCell.setHorizontalAlignment(Element.ALIGN_RIGHT);
            qtyCell.setVerticalAlignment(Element.ALIGN_TOP);
            qtyCell.setPaddingTop(2);
            qtyCell.setPaddingBottom(3);
            medRow.addCell(qtyCell);
            document.add(medRow);

            String sig = nullToEmpty(rx.getDirections());
            Paragraph sigPara = new Paragraph();
            sigPara.setIndentationLeft(sigIndentPt);
            sigPara.setSpacingAfter(12);
            sigPara.setLeading(14.5f);
            sigPara.add(new Chunk("Sig: ", medSigFont));
            sigPara.add(new Chunk(sig, medSigFont));
            document.add(sigPara);

            n++;
        }
    }

    /**
     * Push signature/follow-up toward the lower part of the current page when space remains.
     * Uses a fixed-height empty cell so we never overshoot into an accidental blank second page.
     */
    private static void pushPrescriptionFooterDown(PdfWriter writer, Document document, float footerReservePt)
            throws DocumentException {
        float y = writer.getVerticalPosition(true);
        float usableBottom = document.bottom() + footerReservePt;
        float room = y - usableBottom;
        if (room <= 36f) {
            return;
        }
        // Leave a small safety gap so the footer table still fits on this page.
        float height = room - 12f;
        if (height < 24f) {
            return;
        }
        PdfPTable spacer = new PdfPTable(1);
        spacer.setWidthPercentage(100);
        PdfPCell cell = new PdfPCell(new Phrase("\u00a0"));
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setFixedHeight(height);
        spacer.addCell(cell);
        document.add(spacer);
    }

    private void addPrescriptionPadFooter(Document document,
                                          Prescription first,
                                          Font followUpFont,
                                          Font vetDesignationFont) throws DocumentException {
        String followUp = formatFollowUp(first.getDaysSupply());
        PdfPTable foot = new PdfPTable(2);
        foot.setWidthPercentage(100);
        foot.setWidths(new float[]{1.25f, 1f});
        foot.setKeepTogether(true);
        foot.getDefaultCell().setBorder(Rectangle.NO_BORDER);

        PdfPCell left = new PdfPCell();
        left.setBorder(Rectangle.NO_BORDER);
        left.setVerticalAlignment(Element.ALIGN_TOP);
        left.setPaddingRight(12);
        left.setPaddingTop(2);
        Paragraph follow = new Paragraph("Follow up: " + followUp, followUpFont);
        follow.setLeading(13f);
        left.addElement(follow);
        String vetNotes = nullToEmpty(first.getVetNotes());
        if (!vetNotes.isBlank()) {
            Paragraph notes = new Paragraph(vetNotes, followUpFont);
            notes.setSpacingBefore(6);
            notes.setLeading(12f);
            left.addElement(notes);
        }
        foot.addCell(left);

        PdfPCell right = new PdfPCell();
        right.setBorder(Rectangle.NO_BORDER);
        right.setHorizontalAlignment(Element.ALIGN_CENTER);
        right.setVerticalAlignment(Element.ALIGN_TOP);
        Paragraph line = new Paragraph("______________________________", vetDesignationFont);
        line.setAlignment(Element.ALIGN_CENTER);
        right.addElement(line);
        String prescriber = nullToEmpty(first.getPrescriber());
        if (!prescriber.isBlank()) {
            Paragraph vetName = new Paragraph(prescriber, followUpFont);
            vetName.setAlignment(Element.ALIGN_CENTER);
            vetName.setSpacingBefore(4);
            vetName.setLeading(12f);
            right.addElement(vetName);
        }
        Paragraph vetLabel = new Paragraph("Veterinarian", vetDesignationFont);
        vetLabel.setAlignment(Element.ALIGN_CENTER);
        vetLabel.setSpacingBefore(2);
        vetLabel.setLeading(12f);
        right.addElement(vetLabel);
        String licenseNo = nullToEmpty(first.getPrescriberLicenseNo());
        if (!licenseNo.isBlank()) {
            Paragraph licenseLine = new Paragraph("Licensed No. " + licenseNo, followUpFont);
            licenseLine.setAlignment(Element.ALIGN_CENTER);
            licenseLine.setSpacingBefore(2);
            licenseLine.setLeading(12f);
            right.addElement(licenseLine);
        }
        foot.addCell(right);
        document.add(foot);
    }
    
    /**
     * Branded letterhead (logo, clinic block, divider) consistent with prescription PDFs.
     *
     * @param centeredBanner optional title below the divider; pass {@code null} to omit
     */
    /** Prefer {@link PdfLayout#addHeader} + {@link PdfLayout#addDocumentTitle} for new report builders. */
    private void addReportHeader(Document document, Font header, Font sub, String centeredBanner) throws DocumentException {
        PdfReportTheme theme = PdfReportTheme.create();
        PdfLayout.addHeader(document, theme);
        if (centeredBanner != null && !centeredBanner.isBlank()) {
            PdfLayout.addDocumentTitle(document, theme, centeredBanner.toUpperCase());
        }
    }

    private static PdfPCell summaryTableHeaderCell(String text, Font font) {
        return PdfLayout.headerCell(text, font != null ? font : PdfReportTheme.create().tableHeader, Element.ALIGN_LEFT);
    }

    /** Loads the clinic seal from the backend JAR only (never a random file on disk). */
    private Image tryLoadClinicLogo() {
        String[] classpathCandidates = {
                "/assets/logo.png",
                "/assets/logotrans.png",
                "/static/assets/logo.png",
                "/logo.png"
        };
        for (String candidate : classpathCandidates) {
            try (InputStream in = PdfService.class.getResourceAsStream(candidate)) {
                if (in != null) {
                    return Image.getInstance(in.readAllBytes());
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private static String formatFollowUp(Object daysSupply) {
        if (daysSupply == null) return "";
        String s = String.valueOf(daysSupply).trim();
        if (s.isEmpty()) return "";
        if (s.matches("\\d+")) return s + " days";
        return s;
    }

    /** Circled index (①②…) like the printed Rx pad; falls back to "1." beyond 20. */
    private static String prescriptionBullet(int index) {
        if (index >= 1 && index <= 20) {
            return String.valueOf((char) (0x2460 + index - 1));
        }
        return index + ".";
    }

    /**
     * Optional Unicode-capable font so circled medicine indices render in the Rx PDF.
     * Falls back to null (caller uses Helvetica + "1." numbering).
     */
    private static BaseFont tryLoadRxUnicodeFont() {
        String[] candidates = {
                "/fonts/DejaVuSans.ttf",
                "/fonts/NotoSans-Regular.ttf",
                "C:/Windows/Fonts/arialuni.ttf",
                "C:/Windows/Fonts/ARIALUNI.TTF",
                "/Library/Fonts/Arial Unicode.ttf",
                "/System/Library/Fonts/Supplemental/Arial Unicode.ttf"
        };
        for (String candidate : candidates) {
            try {
                if (candidate.startsWith("/fonts/")) {
                    try (InputStream in = PdfService.class.getResourceAsStream(candidate)) {
                        if (in == null) continue;
                        byte[] bytes = in.readAllBytes();
                        return BaseFont.createFont(
                                candidate.substring(candidate.lastIndexOf('/') + 1),
                                BaseFont.IDENTITY_H,
                                BaseFont.EMBEDDED,
                                true,
                                bytes,
                                null);
                    }
                }
                java.io.File file = new java.io.File(candidate);
                if (!file.isFile()) continue;
                return BaseFont.createFont(file.getAbsolutePath(), BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            } catch (Exception ignored) {
                // try next candidate
            }
        }
        return null;
    }

    /**
     * Builds a printable summary PDF for the given report summary. Adds a footer
     * with "Prepared by: <name>" and "Page X of Y" on each page.
     */
    public byte[] buildSummaryPdf(ReportSummary summary, String preparedBy) {
        String prepared = (preparedBy == null || preparedBy.isBlank()) ? "Admin" : preparedBy;

        try {
            PdfReportTheme theme = PdfReportTheme.create();
            Document document = PdfLayout.createPortraitDocument();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            PdfLayout.openWriter(document, baos, prepared, theme);

            document.open();
            document.addTitle("Clinic Summary");

            PdfLayout.addHeader(document, theme);
            PdfLayout.addDocumentTitle(document, theme, "BILLING & FINANCIAL REPORT");

            String period = summary.period != null ? summary.period : "day";
            String from = summary.from != null ? summary.from : "";
            String to = summary.to != null ? summary.to : "";
            Map<String, String> meta = new LinkedHashMap<>();
            meta.put("Type", "Financial & operations");
            meta.put("Period", period.toUpperCase());
            meta.put("From", from);
            meta.put("To", to);
            PdfLayout.addMetadata(document, theme, PdfLayout.metadataWithGenerated(meta));

            PdfLayout.addSectionHeading(document, theme, "Financial Summary");
            PdfColumn[] finCols = {
                    new PdfColumn("Metric", 55),
                    new PdfColumn("Value", 45, PdfColumn.Align.RIGHT)
            };
            PdfPTable fin = PdfLayout.createTable(theme, finCols);
            BigDecimal posTotal = summary.posSales != null ? summary.posSales : BigDecimal.ZERO;
            int txCount = summary.dailyPos == null ? 0 : summary.dailyPos.stream()
                    .mapToInt(d -> d != null ? d.transactions : 0)
                    .sum();
            PdfLayout.addBodyRow(fin, theme, finCols, "Collected Revenue", MoneyUtils.formatPeso(posTotal));
            PdfLayout.addBodyRow(fin, theme, finCols, "Pending Payments", MoneyUtils.formatPeso(summary.pendingBilling));
            PdfLayout.addBodyRow(fin, theme, finCols, "Total Transactions", String.valueOf(txCount));
            PdfLayout.addBodyRow(fin, theme, finCols, "Voided Amount", MoneyUtils.formatPeso(summary.voidedAmount));
            document.add(fin);

            PdfLayout.addSectionHeading(document, theme, "Sales by Payment Method");
            BigDecimal payDenom = summary.posCash.add(summary.posCard).add(summary.posOtherPayment);
            PdfColumn[] payCols = {
                    new PdfColumn("Method", 34),
                    new PdfColumn("Amount", 33, PdfColumn.Align.RIGHT),
                    new PdfColumn("% of mix", 33, PdfColumn.Align.RIGHT)
            };
            PdfPTable pay = PdfLayout.createTable(theme, payCols);
            addPaymentRow(pay, theme, payCols, "Cash", summary.posCash, payDenom);
            addPaymentRow(pay, theme, payCols, "Card", summary.posCard, payDenom);
            addPaymentRow(pay, theme, payCols, "Other", summary.posOtherPayment, payDenom);
            document.add(pay);

            PdfLayout.addSectionHeading(document, theme, "Daily Financial Summary");
            if (summary.dailyPos == null || summary.dailyPos.isEmpty()) {
                PdfLayout.addEmptyNotice(document, theme, "No POS transactions in this period.");
            } else {
                PdfColumn[] dailyCols = {
                        new PdfColumn("Date", 40),
                        new PdfColumn("Txns", 20, PdfColumn.Align.RIGHT),
                        new PdfColumn("Total", 40, PdfColumn.Align.RIGHT)
                };
                PdfPTable daily = PdfLayout.createTable(theme, dailyCols);
                for (ReportDailyPosRow d : summary.dailyPos) {
                    PdfLayout.addBodyRow(daily, theme, dailyCols,
                            nullToEmpty(d.date),
                            String.valueOf(d.transactions),
                            MoneyUtils.formatPeso(d.total));
                }
                document.add(daily);
            }

            PdfLayout.addSectionHeading(document, theme, "Clinical & Operations Metrics");
            PdfColumn[] metricCols = {
                    new PdfColumn("Metric", 60),
                    new PdfColumn("Value", 40, PdfColumn.Align.RIGHT)
            };
            PdfPTable metrics = PdfLayout.createTable(theme, metricCols);
            PdfLayout.addBodyRow(metrics, theme, metricCols, "Appointments completed", String.valueOf(summary.appointmentsDone));
            PdfLayout.addBodyRow(metrics, theme, metricCols, "Prescriptions dispensed", String.valueOf(summary.prescriptionsDispensed));
            PdfLayout.addBodyRow(metrics, theme, metricCols, "New patients registered", String.valueOf(summary.petsAdded));
            PdfLayout.addBodyRow(metrics, theme, metricCols, "POS procedures (line revenue)", MoneyUtils.formatPeso(summary.posProcedureRevenue));
            PdfLayout.addBodyRow(metrics, theme, metricCols, "POS products (line revenue)", MoneyUtils.formatPeso(summary.posProductRevenue));
            document.add(metrics);

            addPosSaleLinesSection(document, theme, "Procedure Line Items (POS)",
                    summary.posProcedureLines, summary.posProcedureRevenue);
            addPosSaleLinesSection(document, theme, "Product Line Items (POS)",
                    summary.posProductLines, summary.posProductRevenue);

            if (summary.newPatients != null && !summary.newPatients.isEmpty()) {
                PdfLayout.addSectionHeading(document, theme, "New Patients");
                PdfColumn[] npCols = {
                        new PdfColumn("Date added", 28),
                        new PdfColumn("Pet name", 36),
                        new PdfColumn("Owner", 36)
                };
                PdfPTable newPatientsTable = PdfLayout.createTable(theme, npCols);
                for (ReportNewPatient np : summary.newPatients) {
                    PdfLayout.addBodyRow(newPatientsTable, theme, npCols,
                            nullToEmpty(np.addedAt),
                            nullToEmpty(np.petName),
                            nullToEmpty(np.ownerName));
                }
                document.add(newPatientsTable);
            }

            document.close();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Unable to generate summary PDF", e);
        }
    }

    /**
     * Printable inventory list (products or services) for export from the inventory module.
     */
    public byte[] buildInventoryPdf(List<InventoryItem> items, String tabType, String searchFilter, String preparedBy) {
        String prepared = (preparedBy == null || preparedBy.isBlank()) ? "Front Office" : preparedBy;
        boolean services = "services".equalsIgnoreCase(tabType);
        List<InventoryItem> rows = items != null ? items : List.of();

        try {
            PdfReportTheme theme = PdfReportTheme.create();
            Document document = services
                    ? PdfLayout.createPortraitDocument()
                    : PdfLayout.createLandscapeDocument();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            PdfLayout.openWriter(document, baos, prepared, theme);

            document.open();
            document.addTitle("Inventory Export");

            String typeLabel = services ? "Services" : "Products";
            PdfLayout.addHeader(document, theme);
            PdfLayout.addDocumentTitle(document, theme, "INVENTORY — " + typeLabel.toUpperCase());

            Map<String, String> meta = new LinkedHashMap<>();
            meta.put("Type", typeLabel);
            meta.put("Items Listed", String.valueOf(rows.size()));
            if (searchFilter != null && !searchFilter.isBlank()) {
                meta.put("Search Filter", searchFilter.trim());
            }
            if (!services) {
                int low = 0;
                int out = 0;
                BigDecimal stockValue = BigDecimal.ZERO;
                for (InventoryItem item : rows) {
                    if (isInventoryService(item)) {
                        continue;
                    }
                    int qty = item.getQuantity() != null ? item.getQuantity() : 0;
                    int reorder = item.getReorderLevel() != null ? item.getReorderLevel() : 0;
                    BigDecimal price = item.getUnitPrice() != null ? item.getUnitPrice() : BigDecimal.ZERO;
                    stockValue = stockValue.add(price.multiply(BigDecimal.valueOf(qty)));
                    if (qty <= 0) {
                        out++;
                    } else if (reorder > 0 && qty <= reorder) {
                        low++;
                    }
                }
                meta.put("Total Stock Value", MoneyUtils.formatPeso(stockValue));
                meta.put("Low Stock", String.valueOf(low));
                meta.put("Out of Stock", String.valueOf(out));
            }
            PdfLayout.addMetadata(document, theme, PdfLayout.metadataWithGenerated(meta));

            PdfLayout.addSectionHeading(document, theme, services ? "Service Catalog" : "Product Stock");

            if (rows.isEmpty()) {
                PdfLayout.addEmptyNotice(document, theme, "No items match the current export filters.");
            } else if (services) {
                // Spec widths: SKU 20%, Name 41%, Category 23%, Unit Price 16%
                PdfColumn[] cols = {
                        new PdfColumn("SKU", 20),
                        new PdfColumn("Name", 41),
                        new PdfColumn("Category", 23),
                        new PdfColumn("Unit Price", 16, PdfColumn.Align.RIGHT)
                };
                PdfPTable table = PdfLayout.createTable(theme, cols);
                for (InventoryItem item : rows) {
                    PdfLayout.addBodyRow(table, theme, cols,
                            nullToEmpty(item.getSku()),
                            nullToEmpty(item.getName()),
                            nullToEmpty(item.getCategory()),
                            MoneyUtils.formatPeso(item.getUnitPrice()));
                }
                document.add(table);
            } else {
                PdfColumn[] cols = {
                        new PdfColumn("SKU", 12),
                        new PdfColumn("Name", 24),
                        new PdfColumn("Category", 14),
                        new PdfColumn("Qty", 7, PdfColumn.Align.RIGHT),
                        new PdfColumn("Reorder", 8, PdfColumn.Align.RIGHT),
                        new PdfColumn("Unit Price", 12, PdfColumn.Align.RIGHT),
                        new PdfColumn("Stock Value", 13, PdfColumn.Align.RIGHT),
                        new PdfColumn("Status", 10)
                };
                PdfPTable table = PdfLayout.createTable(theme, cols);
                for (InventoryItem item : rows) {
                    int qty = item.getQuantity() != null ? item.getQuantity() : 0;
                    int reorder = item.getReorderLevel() != null ? item.getReorderLevel() : 0;
                    BigDecimal price = item.getUnitPrice() != null ? item.getUnitPrice() : BigDecimal.ZERO;
                    BigDecimal lineValue = price.multiply(BigDecimal.valueOf(qty));
                    PdfLayout.addBodyRow(table, theme, cols,
                            nullToEmpty(item.getSku()),
                            nullToEmpty(item.getName()),
                            nullToEmpty(item.getCategory()),
                            String.valueOf(qty),
                            reorder > 0 ? String.valueOf(reorder) : "—",
                            MoneyUtils.formatPeso(price),
                            MoneyUtils.formatPeso(lineValue),
                            inventoryStockStatus(qty, reorder));
                }
                document.add(table);
            }

            document.close();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Unable to generate inventory PDF", e);
        }
    }

    private static boolean isInventoryService(InventoryItem item) {
        return InventoryRules.isService(item);
    }

    private static String inventoryStockStatus(int qty, int reorder) {
        if (qty <= 0) {
            return "Out of stock";
        }
        if (reorder > 0 && qty <= reorder) {
            return "Low stock";
        }
        return "In stock";
    }

    private void addPaymentRow(PdfPTable table, PdfReportTheme theme, PdfColumn[] cols,
                               String method, BigDecimal amt, BigDecimal denom) {
        BigDecimal a = amt != null ? amt : BigDecimal.ZERO;
        String pctStr;
        if (denom == null || denom.signum() == 0) {
            pctStr = a.signum() == 0 ? "0%" : "100%";
        } else {
            BigDecimal pct = a.multiply(BigDecimal.valueOf(100)).divide(denom, 1, RoundingMode.HALF_UP);
            pctStr = pct.stripTrailingZeros().toPlainString() + "%";
        }
        PdfLayout.addBodyRow(table, theme, cols, method, MoneyUtils.formatPeso(a), pctStr);
    }

    private void addRow(PdfPTable table, String key, String val, Font label, Font value) {
        PdfPCell labelCell = new PdfPCell(new Phrase(key, label));
        labelCell.setBorder(Rectangle.NO_BORDER);
        table.addCell(labelCell);

        PdfPCell valueCell = new PdfPCell(new Phrase(val == null ? "" : val, value));
        valueCell.setBorder(Rectangle.NO_BORDER);
        table.addCell(valueCell);
    }

    private void addHeaderCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setHorizontalAlignment(Element.ALIGN_LEFT);
        table.addCell(cell);
    }

    private String nullToEmpty(String v) {
        return v == null ? "" : v;
    }

    private void addPosSaleLinesSection(Document document, PdfReportTheme theme, String title,
                                        List<ReportSummary.PosSaleLineRow> rows,
                                        BigDecimal subtotal) throws DocumentException {
        PdfLayout.addSectionHeading(document, theme, title);
        BigDecimal st = subtotal != null ? subtotal : BigDecimal.ZERO;

        if (rows == null || rows.isEmpty()) {
            PdfLayout.addEmptyNotice(document, theme, "No line items in this period.");
            Paragraph sub = new Paragraph();
            sub.add(new Chunk("Subtotal: ", theme.metaLabel));
            sub.add(new Chunk(MoneyUtils.formatPeso(st), theme.important));
            sub.setSpacingBefore(4f);
            sub.setSpacingAfter(6f);
            document.add(sub);
            return;
        }

        PdfColumn[] cols = {
                new PdfColumn("Date", 14),
                new PdfColumn("Pet", 14),
                new PdfColumn("Item", 24),
                new PdfColumn("SKU", 12),
                new PdfColumn("Qty", 8, PdfColumn.Align.RIGHT),
                new PdfColumn("Unit", 14, PdfColumn.Align.RIGHT),
                new PdfColumn("Line", 14, PdfColumn.Align.RIGHT)
        };
        PdfPTable table = PdfLayout.createTable(theme, cols);
        for (ReportSummary.PosSaleLineRow r : rows) {
            PdfLayout.addBodyRow(table, theme, cols,
                    nullToEmpty(r.date),
                    nullToEmpty(r.petName),
                    nullToEmpty(r.itemName),
                    nullToEmpty(r.sku),
                    String.valueOf(r.quantity),
                    MoneyUtils.formatPeso(r.unitPrice),
                    MoneyUtils.formatPeso(r.lineTotal));
        }
        document.add(table);
        Paragraph sub = new Paragraph();
        sub.add(new Chunk("Subtotal: ", theme.metaLabel));
        sub.add(new Chunk(MoneyUtils.formatPeso(st), theme.important));
        sub.setSpacingBefore(4f);
        sub.setSpacingAfter(6f);
        document.add(sub);
    }

    private static PdfPCell paddedPhraseCell(String text, Font font) {
        return PdfLayout.bodyCell(text, font, Element.ALIGN_LEFT, false);
    }

    /**
     * Footer for prescription PDF with "X of Y" format.
     * Uses a two-pass approach to ensure accurate page count.
     */
    private static class PrescriptionFooterEvent extends PdfPageEventHelper {
        private PdfTemplate total;
        private BaseFont baseFont;

        @Override
        public void onOpenDocument(PdfWriter writer, Document document) {
            try {
                this.baseFont = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            } catch (Exception e) {
                try {
                    this.baseFont = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, false);
                } catch (Exception ignored) {
                    this.baseFont = null;
                }
            }
            total = writer.getDirectContent().createTemplate(30, 16);
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            if (baseFont == null) return;
            int pageNumber = writer.getCurrentPageNumber();
            float x = (document.left() + document.right()) / 2f;
            float y = Math.max(12f, document.bottom() - 12f);
            Phrase label = new Phrase("Page " + pageNumber + " of ", new Font(baseFont, 9, Font.NORMAL, RX_INK));
            ColumnText.showTextAligned(writer.getDirectContent(), Element.ALIGN_RIGHT, label, x + 6f, y, 0);
            writer.getDirectContent().addTemplate(total, x + 8f, y);
        }

        @Override
        public void onCloseDocument(PdfWriter writer, Document document) {
            try {
                int totalPages = Math.max(1, writer.getPageNumber() - 1);
                total.beginText();
                if (baseFont != null) {
                    total.setFontAndSize(baseFont, 9);
                    total.setColorFill(RX_INK);
                } else {
                    BaseFont font = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.EMBEDDED);
                    total.setFontAndSize(font, 9);
                }
                total.showText(String.valueOf(totalPages));
                total.endText();
            } catch (Exception ignored) {
                // swallow — page number is non-critical
            }
        }
    }

    /**
     * Page event for the summary PDF with:
     *   "Prepared by: <name>" and "Date and Time Generated: <timestamp>" on the left,
     *   "Page X of Y" on the right.
     */
    private static class SummaryFooterEvent extends PdfPageEventHelper {
        private final String preparedBy;
        private final String generatedDateTime;
        private PdfTemplate total;
        private BaseFont baseFont;

        SummaryFooterEvent(String preparedBy) {
            this.preparedBy = preparedBy;
            this.generatedDateTime = TS.format(LocalDateTime.now());
        }

        @Override
        public void onOpenDocument(PdfWriter writer, Document document) {
            try {
                this.baseFont = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            } catch (Exception e) {
                try {
                    this.baseFont = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, false);
                } catch (Exception ignored) {
                    this.baseFont = null;
                }
            }
            total = writer.getDirectContent().createTemplate(40, 16);
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            int pageNumber = writer.getCurrentPageNumber();

            float leftX = document.left();
            float rightX = document.right();
            float y = document.bottom() - 10;

            // Use a standard Font that doesn't depend on baseFont
            Font footerFont = new Font(Font.HELVETICA, 9, Font.NORMAL, Color.DARK_GRAY);

            // Left side: Prepared by and Date/Time
            Phrase left = new Phrase(
                    "Prepared by: " + preparedBy + " | Date and Time Generated: " + generatedDateTime,
                    footerFont
            );
            ColumnText.showTextAligned(cb, Element.ALIGN_LEFT, left, leftX, y, 0);

            // Right side: Page number in "X of Y" format (e.g., "1 of 1" or "1 of 5")
            Phrase right = new Phrase(pageNumber + " of ", footerFont);
            ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT, right, rightX - 20, y, 0);

            cb.addTemplate(total, rightX - 20, y);
        }

        @Override
        public void onCloseDocument(PdfWriter writer, Document document) {
            try {
                // Get the actual final page number after document is closed
                int totalPages = writer.getCurrentPageNumber() - 1; // Subtract 1 because page numbers are 1-indexed
                if (totalPages < 1) totalPages = 1; // Ensure at least 1 page
                
                total.beginText();
                if (baseFont != null) {
                    total.setFontAndSize(baseFont, 9);
                } else {
                    BaseFont font = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.EMBEDDED);
                    total.setFontAndSize(font, 9);
                }
                total.showText(String.valueOf(totalPages));
                total.endText();
            } catch (Exception e) {
                // If error, try to write at least something
                try {
                    total.beginText();
                    BaseFont font = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.EMBEDDED);
                    total.setFontAndSize(font, 9);
                    int totalPages = writer.getCurrentPageNumber() - 1;
                    if (totalPages < 1) totalPages = 1;
                    total.showText(String.valueOf(totalPages));
                    total.endText();
                } catch (Exception ignored) {
                    // swallow
                }
            }
        }
    }
    
    /**
     * Builds a pet profile PDF with photo and all details.
     */
    public byte[] buildPetProfilePdf(Pet pet) {
        if (pet == null) {
            throw new IllegalArgumentException("Pet cannot be null");
        }
        
        try {
            PdfReportTheme theme = PdfReportTheme.create();
            Document document = PdfLayout.createPortraitDocument();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            PdfLayout.openWriter(document, baos, "Front Office", theme);
            
            document.open();
            document.addTitle("Pet Profile");

            Font label = theme.metaLabel;
            Font value = theme.metaValue;
            
            PdfLayout.addHeader(document, theme);
            PdfLayout.addDocumentTitle(document, theme, "PET RECORDS — PROFILE");
            Map<String, String> meta = new LinkedHashMap<>();
            meta.put("Type", "Pet Profile");
            meta.put("Pet ID", nullToEmpty(pet.getPetCode()));
            meta.put("Pet", nullToEmpty(pet.getName()));
            meta.put("Owner", nullToEmpty(pet.getOwner()));
            PdfLayout.addMetadata(document, theme, PdfLayout.metadataWithGenerated(meta));
            
            // Pet photo and info - cleaner layout
            PdfPTable mainTable = new PdfPTable(2);
            mainTable.setWidthPercentage(100);
            mainTable.setWidths(new float[]{1.5f, 2.5f});
            mainTable.setSpacingBefore(15);
            mainTable.setSpacingAfter(15);
            
            // Photo cell - larger and better positioned
            PdfPCell photoCell = new PdfPCell();
            photoCell.setPadding(15);
            photoCell.setBorder(Rectangle.BOX);
            photoCell.setBorderColor(new Color(200, 200, 200));
            photoCell.setBorderWidth(1.5f);
            photoCell.setFixedHeight(180);
            photoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            
            if (pet.getPhoto() != null && !pet.getPhoto().trim().isEmpty()) {
                try {
                    String photoPath = pet.getPhoto();
                    // Remove leading /uploads/ if present, we'll add it back with proper path
                    if (photoPath.startsWith("/uploads/")) {
                        photoPath = photoPath.substring("/uploads/".length());
                    } else if (photoPath.startsWith("uploads/")) {
                        photoPath = photoPath.substring("uploads/".length());
                    }
                    
                    // Try multiple possible paths
                    String[] possiblePaths = {
                        uploadDir + File.separator + photoPath,
                        "uploads" + File.separator + photoPath,
                        photoPath,
                        System.getProperty("user.dir") + File.separator + uploadDir + File.separator + photoPath,
                        new File(uploadDir).getAbsolutePath() + File.separator + photoPath
                    };
                    
                    Image img = null;
                    Exception lastException = null;
                    for (String path : possiblePaths) {
                        try {
                            File photoFile = new File(path);
                            if (photoFile.exists() && photoFile.isFile() && photoFile.canRead()) {
                                img = Image.getInstance(photoFile.getAbsolutePath());
                                break;
                            }
                        } catch (Exception e) {
                            lastException = e;
                            // Try next path
                            continue;
                        }
                    }
                    
                    if (img != null) {
                        // Scale to fit nicely in the cell - larger size
                        img.scaleToFit(170, 170);
                        img.setAlignment(Image.ALIGN_CENTER);
                        photoCell.addElement(img);
                    } else {
                        // Try URL if it's a URL
                        try {
                            if (pet.getPhoto().startsWith("http://") || pet.getPhoto().startsWith("https://")) {
                                img = Image.getInstance(new java.net.URL(pet.getPhoto()));
                                img.scaleToFit(170, 170);
                                img.setAlignment(Image.ALIGN_CENTER);
                                photoCell.addElement(img);
                            } else {
                                throw new Exception("Photo file not found: " + (lastException != null ? lastException.getMessage() : ""));
                            }
                        } catch (Exception urlEx) {
                            Paragraph noPhoto = new Paragraph("Photo\nNot Available", value);
                            noPhoto.setAlignment(Element.ALIGN_CENTER);
                            photoCell.addElement(noPhoto);
                        }
                    }
                } catch (Exception e) {
                    Paragraph noPhoto = new Paragraph("Photo\nNot Available", value);
                    noPhoto.setAlignment(Element.ALIGN_CENTER);
                    photoCell.addElement(noPhoto);
                }
            } else {
                Paragraph noPhoto = new Paragraph("No Photo", value);
                noPhoto.setAlignment(Element.ALIGN_CENTER);
                photoCell.addElement(noPhoto);
            }
            mainTable.addCell(photoCell);
            
            // Info cell - better organized
            PdfPCell infoCell = new PdfPCell();
            infoCell.setPadding(15);
            infoCell.setBorder(Rectangle.NO_BORDER);
            infoCell.setVerticalAlignment(Element.ALIGN_TOP);
            
            PdfPTable infoTable = new PdfPTable(2);
            infoTable.setWidthPercentage(100);
            infoTable.setWidths(new float[]{0.8f, 2.2f});
            infoTable.setSpacingBefore(0);
            infoTable.setSpacingAfter(0);
            
            // Add rows with better spacing
            addRow(infoTable, "Pet ID:", nullToEmpty(pet.getPetCode()), label, value);
            addRow(infoTable, "Name:", nullToEmpty(pet.getName()), label, value);
            addRow(infoTable, "Species:", nullToEmpty(pet.getSpecies()), label, value);
            addRow(infoTable, "Breed:", nullToEmpty(pet.getBreed()), label, value);
            addRow(infoTable, "Gender:", nullToEmpty(pet.getGender()), label, value);
            addRow(infoTable, "Age:", PetAgeFormatter.format(pet), label, value);
            addRow(infoTable, "Microchip:", nullToEmpty(pet.getMicrochip()), label, value);
            addRow(infoTable, "Owner:", nullToEmpty(pet.getOwner()), label, value);
            addRow(infoTable, "Address:", nullToEmpty(pet.getAddress()), label, value);
            if (pet.getLastVaccinationDate() != null) {
                addRow(infoTable, "Last vaccination:", pet.getLastVaccinationDate().toString(), label, value);
            }
            if (pet.getLastVaccinationPlace() != null && !pet.getLastVaccinationPlace().isBlank()) {
                addRow(infoTable, "Vaccination place:", pet.getLastVaccinationPlace().trim(), label, value);
            }
            if (pet.getLastVaccinationVet() != null && !pet.getLastVaccinationVet().isBlank()) {
                addRow(infoTable, "Vaccinating vet:", pet.getLastVaccinationVet().trim(), label, value);
            }
            if (pet.getCreatedAt() != null) {
                addRow(infoTable, "Registered:", pet.getCreatedAt().toLocalDate().toString(), label, value);
            }
            
            infoCell.addElement(infoTable);
            mainTable.addCell(infoCell);
            
            document.add(mainTable);
            
            if (pet.getProcedures() != null && !pet.getProcedures().isEmpty()) {
                PdfLayout.addSectionHeading(document, theme, "Procedures History");
                PdfColumn[] procCols = {
                        new PdfColumn("Date", 22),
                        new PdfColumn("Procedure", 34),
                        new PdfColumn("Veterinarian", 28),
                        new PdfColumn("Cost", 16, PdfColumn.Align.RIGHT)
                };
                PdfPTable procTable = PdfLayout.createTable(theme, procCols);
                for (com.bayport.entity.Procedure proc : pet.getProcedures()) {
                    String dateStr = proc.getPerformedAt() != null ? proc.getPerformedAt().toString() : "";
                    String costStr = proc.getCost() != null ? MoneyUtils.formatPeso(proc.getCost()) : "₱0.00";
                    PdfLayout.addBodyRow(procTable, theme, procCols,
                            dateStr,
                            nullToEmpty(proc.getName()),
                            nullToEmpty(proc.getVet()),
                            costStr);
                }
                document.add(procTable);
            }
            
            document.close();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Unable to generate pet profile PDF: " + e.getMessage(), e);
        }
    }
    
    /**
     * Builds a PDF report of all pets in the clinic.
     */
    public byte[] buildAllPetsPdf(List<Pet> pets) {
        if (pets == null || pets.isEmpty()) {
            throw new IllegalArgumentException("Pets list cannot be null or empty");
        }

        try {
            PdfReportTheme theme = PdfReportTheme.create();
            Document document = PdfLayout.createPortraitDocument();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            PdfLayout.openWriter(document, baos, "Front Office", theme);

            document.open();
            document.addTitle("All Pets Report");

            PdfLayout.addHeader(document, theme);
            PdfLayout.addDocumentTitle(document, theme, "PET RECORDS — ALL PETS");
            Map<String, String> meta = new LinkedHashMap<>();
            meta.put("Type", "Pet Records");
            meta.put("Pets Listed", String.valueOf(pets.size()));
            PdfLayout.addMetadata(document, theme, PdfLayout.metadataWithGenerated(meta));

            PdfColumn[] cols = {
                    new PdfColumn("Pet ID", 14),
                    new PdfColumn("Name", 14),
                    new PdfColumn("Species", 10),
                    new PdfColumn("Breed", 14),
                    new PdfColumn("Gender", 8),
                    new PdfColumn("Age", 8),
                    new PdfColumn("Owner", 18),
                    new PdfColumn("Registered", 14)
            };
            PdfPTable petsTable = PdfLayout.createTable(theme, cols);
            for (Pet pet : pets) {
                String ageCell = PetAgeFormatter.format(pet);
                PdfLayout.addBodyRow(petsTable, theme, cols,
                        nullToEmpty(pet.getPetCode()),
                        nullToEmpty(pet.getName()),
                        nullToEmpty(pet.getSpecies()),
                        nullToEmpty(pet.getBreed()),
                        nullToEmpty(pet.getGender()),
                        "N/A".equals(ageCell) ? "" : ageCell,
                        nullToEmpty(pet.getOwner()),
                        pet.getCreatedAt() != null ? pet.getCreatedAt().toLocalDate().toString() : "");
            }
            document.add(petsTable);

            document.close();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Unable to generate all pets PDF: " + e.getMessage(), e);
        }
    }

    /**
     * Comprehensive medical history PDF — clinic branding, structured sections, chronological tables.
     */
    public byte[] buildMedicalHistoryPdf(
            Pet pet,
            List<PetMedicalRecord> records,
            List<Prescription> prescriptions,
            List<VaccinationScheduleItem> vaccinationSchedule,
            List<Reminder> reminders) {
        if (pet == null) {
            throw new IllegalArgumentException("Pet cannot be null");
        }
        try {
            PdfReportTheme theme = PdfReportTheme.create();
            Document document = PdfLayout.createPortraitDocument();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            PdfLayout.openWriter(document, baos, "Front Office", theme);
            document.open();
            document.addTitle("Medical History - " + nullToEmpty(pet.getName()));

            Font section = theme.sectionHeading;
            Font label = theme.metaLabel;
            Font value = theme.metaValue;

            PdfLayout.addHeader(document, theme);
            PdfLayout.addDocumentTitle(document, theme, "PET RECORDS — MEDICAL HISTORY");
            Map<String, String> meta = new LinkedHashMap<>();
            meta.put("Type", "Medical History");
            meta.put("Pet ID", nullToEmpty(pet.getPetCode()));
            meta.put("Pet", nullToEmpty(pet.getName()));
            meta.put("Owner", nullToEmpty(pet.getOwner()));
            PdfLayout.addMetadata(document, theme, PdfLayout.metadataWithGenerated(meta));

            addSectionTitle(document, "Basic Information", section);
            PdfPTable basic = new PdfPTable(2);
            basic.setWidthPercentage(100);
            basic.setWidths(new float[]{1.1f, 2.4f});
            PdfLayout.addKeyValueRow(basic, theme, "Pet ID", nullToEmpty(pet.getPetCode()));
            PdfLayout.addKeyValueRow(basic, theme, "Pet name", nullToEmpty(pet.getName()));
            PdfLayout.addKeyValueRow(basic, theme, "Species / Breed", nullToEmpty(pet.getSpecies()) + " / " + nullToEmpty(pet.getBreed()));
            PdfLayout.addKeyValueRow(basic, theme, "Gender / Age", nullToEmpty(pet.getGender()) + " / " + PetAgeFormatter.format(pet));
            PdfLayout.addKeyValueRow(basic, theme, "Date of birth", pet.getDateOfBirth() != null ? pet.getDateOfBirth().toString() : "N/A");
            PdfLayout.addKeyValueRow(basic, theme, "Weight", nullToEmpty(pet.getWeight()));
            PdfLayout.addKeyValueRow(basic, theme, "Microchip", nullToEmpty(pet.getMicrochip()));
            PdfLayout.addKeyValueRow(basic, theme, "Owner", nullToEmpty(pet.getOwner()));
            PdfLayout.addKeyValueRow(basic, theme, "Allergies", nullToEmpty(pet.getAllergies()));
            PdfLayout.addKeyValueRow(basic, theme, "Chronic conditions", nullToEmpty(pet.getChronicConditions()));
            PdfLayout.addKeyValueRow(basic, theme, "Known medications", nullToEmpty(pet.getKnownMedications()));
            document.add(basic);

            if (vaccinationSchedule != null && !vaccinationSchedule.isEmpty()) {
                addSectionTitle(document, "VACCINATION SCHEDULE & UPCOMING DUE DATES", section);
                PdfPTable sched = new PdfPTable(5);
                sched.setWidthPercentage(100);
                sched.setWidths(new float[]{1.6f, 1.2f, 1.2f, 1.2f, 1.8f});
                addTableHeader(sched, new String[]{"Vaccine", "Last given", "Next due", "Status", "Source"}, label);
                for (VaccinationScheduleItem item : vaccinationSchedule) {
                    sched.addCell(cell(nullToEmpty(item.vaccineName()), value));
                    sched.addCell(cell(item.lastGiven() != null ? item.lastGiven().toString() : "—", value));
                    sched.addCell(cell(item.nextDue() != null ? item.nextDue().toString() : "—", value));
                    sched.addCell(cell(nullToEmpty(item.status()), value));
                    sched.addCell(cell(nullToEmpty(item.source()), value));
                }
                document.add(sched);
            }

            List<PetMedicalRecord> vaccRecords = filterRecords(records, MedicalRecordType.VACCINATION);
            if (!vaccRecords.isEmpty() || pet.getLastVaccinationDate() != null) {
                addSectionTitle(document, "VACCINATION HISTORY", section);
                if (pet.getLastVaccinationDate() != null) {
                    document.add(new Paragraph("Last in-clinic vaccination: " + pet.getLastVaccinationDate()
                            + (pet.getLastVaccinationPlace() != null ? " at " + pet.getLastVaccinationPlace() : "")
                            + (pet.getLastVaccinationVet() != null ? " by " + pet.getLastVaccinationVet() : ""), value));
                }
                if (!vaccRecords.isEmpty()) {
                    PdfPTable vt = new PdfPTable(6);
                    vt.setWidthPercentage(100);
                    vt.setWidths(new float[]{1.1f, 1.4f, 1.2f, 1f, 1.1f, 1.2f});
                    addTableHeader(vt, new String[]{"Date", "Vaccine", "Dose", "Clinic", "Vet", "Next due"}, label);
                    for (PetMedicalRecord r : vaccRecords) {
                        vt.addCell(cell(dateStr(r.getRecordDate()), value));
                        vt.addCell(cell(nullToEmpty(r.getVaccineType() != null ? r.getVaccineType() : r.getTitle()), value));
                        vt.addCell(cell(nullToEmpty(r.getDoseNumber()), value));
                        vt.addCell(cell(nullToEmpty(r.getSourceClinic()), value));
                        vt.addCell(cell(nullToEmpty(r.getVeterinarian()), value));
                        vt.addCell(cell(r.getNextDueDate() != null ? r.getNextDueDate().toString() : "—", value));
                    }
                    document.add(vt);
                }
            }

            addProcedureHistorySection(document, pet, section, label, value);

            addTypedRecordsSection(document, records, MedicalRecordType.CLINICAL_NOTE, "CLINICAL NOTES", section, label, value);
            addTypedRecordsSection(document, records, MedicalRecordType.DIAGNOSTIC, "DIAGNOSTIC & TEST RESULTS", section, label, value);
            addTypedRecordsSection(document, records, MedicalRecordType.MEDICATION, "MEDICATIONS & PARASITE PREVENTATIVES", section, label, value);
            addTypedRecordsSection(document, records, MedicalRecordType.SURGERY, "SURGICAL HISTORY", section, label, value);
            addTypedRecordsSection(document, records, MedicalRecordType.EXTERNAL_DOCUMENT, "EXTERNAL CLINIC RECORDS", section, label, value);

            if (prescriptions != null && !prescriptions.isEmpty()) {
                addSectionTitle(document, "PRESCRIPTIONS", section);
                PdfPTable rx = new PdfPTable(5);
                rx.setWidthPercentage(100);
                rx.setWidths(new float[]{1.1f, 1.4f, 1.2f, 1.6f, 1.2f});
                addTableHeader(rx, new String[]{"Date", "Drug", "Dosage", "Directions", "Prescriber"}, label);
                prescriptions.stream()
                        .sorted(Comparator.comparing(Prescription::getDate, Comparator.nullsLast(Comparator.reverseOrder())))
                        .forEach(p -> {
                            rx.addCell(cell(p.getDate() != null ? p.getDate().toString() : "", value));
                            rx.addCell(cell(nullToEmpty(p.getDrug()), value));
                            rx.addCell(cell(nullToEmpty(p.getDosage()), value));
                            rx.addCell(cell(nullToEmpty(p.getDirections()), value));
                            rx.addCell(cell(nullToEmpty(p.getPrescriber()), value));
                        });
                document.add(rx);
            }

            if (reminders != null && !reminders.isEmpty()) {
                addSectionTitle(document, "REMINDERS", section);
                PdfPTable rem = new PdfPTable(4);
                rem.setWidthPercentage(100);
                rem.setWidths(new float[]{1.2f, 2.4f, 1f, 1f});
                addTableHeader(rem, new String[]{"Due date", "Message", "Sent", "Auto"}, label);
                for (Reminder r : reminders) {
                    rem.addCell(cell(r.getDate() != null ? r.getDate().toString() : "", value));
                    rem.addCell(cell(truncate(nullToEmpty(r.getMessage()), 120), value));
                    rem.addCell(cell(r.isSent() ? "Yes" : "No", value));
                    rem.addCell(cell(r.isAutoGenerated() ? "Yes" : "No", value));
                }
                document.add(rem);
            }

            document.close();
            return baos.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Unable to generate medical history PDF: " + e.getMessage(), e);
        }
    }

    private void addProcedureHistorySection(Document document, Pet pet, Font section, Font label, Font value) throws DocumentException {
        if (pet.getProcedures() == null || pet.getProcedures().isEmpty()) return;
        addSectionTitle(document, "IN-CLINIC VISIT HISTORY (CHRONOLOGICAL)", section);
        PdfPTable procTable = new PdfPTable(6);
        procTable.setWidthPercentage(100);
        procTable.setWidths(new float[]{1f, 1.4f, 1.1f, 1.6f, 1.4f, 0.9f});
        addTableHeader(procTable, new String[]{"Date", "Procedure", "Category", "Notes", "Medications", "Vet"}, label);
        pet.getProcedures().stream()
                .sorted(Comparator.comparing(Procedure::getPerformedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .forEach(proc -> {
                    procTable.addCell(cell(proc.getPerformedAt() != null ? proc.getPerformedAt().toString() : "", value));
                    procTable.addCell(cell(nullToEmpty(proc.getName()), value));
                    procTable.addCell(cell(nullToEmpty(proc.getCategory()), value));
                    procTable.addCell(cell(truncate(nullToEmpty(proc.getNotes()), 80), value));
                    procTable.addCell(cell(truncate(nullToEmpty(proc.getMedications()), 60), value));
                    procTable.addCell(cell(nullToEmpty(proc.getVet()), value));
                });
        document.add(procTable);
    }

    private void addTypedRecordsSection(
            Document document,
            List<PetMedicalRecord> records,
            MedicalRecordType type,
            String title,
            Font section,
            Font label,
            Font value) throws DocumentException {
        List<PetMedicalRecord> filtered = filterRecords(records, type);
        if (filtered.isEmpty()) return;
        addSectionTitle(document, title, section);
        PdfPTable table = new PdfPTable(5);
        table.setWidthPercentage(100);
        table.setWidths(new float[]{1f, 1.4f, 1.2f, 2f, 1.2f});
        addTableHeader(table, new String[]{"Date", "Title", "Clinic / Vet", "Details", "Attachment"}, label);
        for (PetMedicalRecord r : filtered) {
            table.addCell(cell(dateStr(r.getRecordDate()), value));
            table.addCell(cell(nullToEmpty(r.getTitle()), value));
            String clinicVet = (nullToEmpty(r.getSourceClinic()) + " / " + nullToEmpty(r.getVeterinarian())).replace(" / $", "");
            table.addCell(cell(clinicVet, value));
            String details = switch (type) {
                case CLINICAL_NOTE -> joinParts(r.getDiagnosis(), r.getTreatmentPlan(), r.getDescription());
                case DIAGNOSTIC -> joinParts(r.getTestResults(), r.getDescription());
                case MEDICATION -> joinParts(r.getMedications(), r.getDescription());
                case SURGERY -> joinParts(r.getDiagnosis(), r.getTreatmentPlan(), r.getDescription());
                case EXTERNAL_DOCUMENT -> joinParts(r.getDescription(), r.getDiagnosis());
                default -> nullToEmpty(r.getDescription());
            };
            table.addCell(cell(truncate(details, 100), value));
            table.addCell(cell(r.getAttachmentName() != null ? r.getAttachmentName() : "—", value));
        }
        document.add(table);
    }

    private static List<PetMedicalRecord> filterRecords(List<PetMedicalRecord> records, MedicalRecordType type) {
        if (records == null) return List.of();
        return records.stream().filter(r -> r.getRecordType() == type).collect(Collectors.toList());
    }

    private static void addSectionTitle(Document document, String text, Font font) throws DocumentException {
        Paragraph p = new Paragraph(text, font != null ? font : PdfReportTheme.create().sectionHeading);
        p.setSpacingBefore(PdfDesignTokens.BETWEEN_SECTIONS);
        p.setSpacingAfter(PdfDesignTokens.SECTION_TO_TABLE);
        document.add(p);
    }

    private static void addTableHeader(PdfPTable table, String[] headers, Font font) {
        Font headerFont = font != null && font.getColor() != null && Color.WHITE.equals(font.getColor())
                ? font
                : PdfReportTheme.create().tableHeader;
        table.setHeaderRows(1);
        for (String h : headers) {
            table.addCell(PdfLayout.headerCell(h, headerFont, Element.ALIGN_LEFT));
        }
    }

    private static PdfPCell cell(String text, Font font) {
        return PdfLayout.bodyCell(text, font != null ? font : PdfReportTheme.create().tableBody, Element.ALIGN_LEFT, false);
    }

    private static String dateStr(LocalDate d) {
        return d != null ? d.toString() : "";
    }

    private static String joinParts(String... parts) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (p != null && !p.isBlank()) {
                if (sb.length() > 0) sb.append(" | ");
                sb.append(p.trim());
            }
        }
        return sb.toString();
    }

    private static String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 3) + "...";
    }

    /** Case Summary — restrained clinical palette. */
    private static final Color CS_NAVY = new Color(0x17, 0x36, 0x5D);
    private static final Color CS_SECONDARY = new Color(0x24, 0x5B, 0x8F);
    private static final Color CS_INK = new Color(0x25, 0x2B, 0x33);
    private static final Color CS_MUTED = new Color(0x66, 0x70, 0x85);
    private static final Color CS_RULE = new Color(0xD5, 0xDC, 0xE5);

    /**
     * Clinical CASE SUMMARY PDF — lean medical report for a finished consultation.
     * Only clinic header, case info, owner, patient, diagnosis, notes, and services.
     */
    public byte[] buildCaseSummaryPdf(com.bayport.entity.Consultation consultation,
                                      Pet pet,
                                      com.bayport.entity.Owner owner,
                                      List<Procedure> procedures,
                                      List<Prescription> prescriptions,
                                      String vetLicenseNo) {
        if (consultation == null) {
            throw new IllegalArgumentException("Consultation cannot be null");
        }
        if (pet == null) {
            throw new IllegalArgumentException("Pet cannot be null");
        }

        try {
            Document document = new Document(PageSize.A4, 48, 48, 40, 52);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            PdfWriter writer = PdfWriter.getInstance(document, baos);
            writer.setPageEvent(new CaseSummaryFooterEvent());

            document.open();
            document.addTitle("Case Summary — Bayport Veterinary Clinic");

            BaseFont base;
            try {
                base = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.EMBEDDED);
            } catch (Exception e) {
                base = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.CP1252, BaseFont.EMBEDDED);
            }

            Font clinicNameFont = new Font(base, 16, Font.BOLD, CS_NAVY);
            Font contactFont = new Font(base, 9, Font.NORMAL, CS_MUTED);
            Font docTitleFont = new Font(base, 18, Font.BOLD, CS_NAVY);
            Font sectionFont = new Font(base, 9.5f, Font.BOLD, CS_NAVY);
            Font fieldLabelFont = new Font(base, 8.5f, Font.BOLD, CS_MUTED);
            Font fieldValueFont = new Font(base, 9.5f, Font.NORMAL, CS_INK);
            Font bodyFont = new Font(base, 10, Font.NORMAL, CS_INK);
            Font metaLabelFont = new Font(base, 8.5f, Font.BOLD, CS_MUTED);
            Font metaValueFont = new Font(base, 10, Font.NORMAL, CS_INK);

            addCaseSummaryLetterhead(document, clinicNameFont, contactFont);

            Paragraph title = new Paragraph("CASE SUMMARY", docTitleFont);
            title.setSpacingBefore(14);
            title.setSpacingAfter(8);
            document.add(title);

            String caseNo = consultation.getId() != null
                    ? String.format("%06d", consultation.getId())
                    : "N/A";
            String consultDate = consultation.getConsultDate() != null
                    ? consultation.getConsultDate().format(DateTimeFormatter.ofPattern("dd MMMM yyyy"))
                    : "N/A";
            String consultingVet = displayOrNa(consultation.getVet());

            // Case information — 2×2 grid, keep together
            PdfPTable meta = new PdfPTable(2);
            meta.setWidthPercentage(100);
            meta.setWidths(new float[]{1f, 1f});
            meta.setSpacingAfter(4);
            meta.setKeepTogether(true);
            meta.addCell(caseSummaryMetaBlock("Case Number", caseNo, metaLabelFont, metaValueFont));
            meta.addCell(caseSummaryMetaBlock("Consultation Date", consultDate, metaLabelFont, metaValueFont));
            meta.addCell(caseSummaryMetaBlock("Consulting Veterinarian", consultingVet, metaLabelFont, metaValueFont));
            // Referring veterinarian omitted — not collected in consultation workflow
            meta.addCell(caseSummaryEmptyCell());
            document.add(meta);
            addCaseSummaryRule(document, CS_RULE, 0.7f, 10);

            String ownerName = owner != null && stringHasText(owner.getFullName()) ? owner.getFullName().trim()
                    : (stringHasText(pet.getOwner()) ? pet.getOwner().trim() : "N/A");
            String ownerAddress = owner != null && stringHasText(owner.getAddress()) ? owner.getAddress().trim()
                    : (stringHasText(pet.getAddress()) ? pet.getAddress().trim() : "N/A");
            String ownerPhone = owner != null && stringHasText(owner.getPhone()) ? owner.getPhone().trim() : "N/A";
            String ownerEmail = owner != null && stringHasText(owner.getEmail()) ? owner.getEmail().trim() : "N/A";

            document.add(caseSummarySectionBlock("Owner Details", sectionFont, caseSummaryFieldGrid(2, new String[][]{
                    {"Name", ownerName},
                    {"Contact Number", ownerPhone},
                    {"Address", ownerAddress},
                    {"Email", ownerEmail}
            }, fieldLabelFont, fieldValueFont)));

            String ageText = PetAgeFormatter.format(pet);
            String liveStatus = stringHasText(pet.getRecordStatus()) ? pet.getRecordStatus().trim() : "Active";
            if ("ACTIVE".equalsIgnoreCase(liveStatus)) liveStatus = "Active";

            java.util.List<String[]> patientFields = new java.util.ArrayList<>();
            patientFields.add(new String[]{"Pet ID", displayOrNa(pet.getPetCode())});
            patientFields.add(new String[]{"Pet Name", displayOrNa(pet.getName())});
            patientFields.add(new String[]{"Age", ageText});
            patientFields.add(new String[]{"Species", displayOrNa(pet.getSpecies())});
            patientFields.add(new String[]{"Breed", displayOrNa(pet.getBreed())});
            patientFields.add(new String[]{"Sex", displayOrNa(pet.getGender())});
            patientFields.add(new String[]{"Pet Owner", displayOrNa(
                    owner != null && stringHasText(owner.getFullName()) ? owner.getFullName().trim()
                            : (stringHasText(pet.getOwner()) ? pet.getOwner().trim() : null))});
            if (stringHasText(dateStr(pet.getDateOfBirth()))) {
                patientFields.add(new String[]{"Date of Birth", dateStr(pet.getDateOfBirth())});
            }
            if (stringHasText(pet.getColor())) {
                patientFields.add(new String[]{"Color", pet.getColor().trim()});
            }
            patientFields.add(new String[]{"Live Status", liveStatus});
            if (stringHasText(pet.getWeight())) {
                patientFields.add(new String[]{"Weight", pet.getWeight().trim()});
            }

            document.add(caseSummarySectionBlock("Patient Details", sectionFont,
                    caseSummaryFieldGrid(3, patientFields.toArray(new String[0][]), fieldLabelFont, fieldValueFont)));

            String diagnosis = stringHasText(consultation.getDiagnosis()) ? consultation.getDiagnosis().trim() : "N/A";
            String notes = stringHasText(consultation.getNotes()) ? consultation.getNotes().trim() : "N/A";

            // Keep heading + value together so diagnosis is never orphaned from its value
            document.add(caseSummaryNarrativeBlock("Diagnosis / Impression", diagnosis, sectionFont, bodyFont));
            document.add(caseSummaryRichNarrativeBlock("Clinical Findings / Notes", notes, sectionFont, bodyFont));

            if (consultation.getFollowUpDate() != null) {
                String followUpDate = consultation.getFollowUpDate()
                        .format(DateTimeFormatter.ofPattern("dd MMMM yyyy"));
                Integer advance = consultation.getFollowUpAdvanceDays();
                String advanceLabel = advance == null || advance == 0
                        ? "On the same day"
                        : (advance + " day" + (advance == 1 ? "" : "s") + " before");
                document.add(caseSummarySectionBlock("Follow-up Appointment", sectionFont,
                        caseSummaryFieldGrid(2, new String[][]{
                                {"Follow-up Date", followUpDate},
                                {"Advance Notification", advanceLabel},
                                {"Pet ID", displayOrNa(pet.getPetCode())}
                        }, fieldLabelFont, fieldValueFont)));
            }

            if (procedures != null && !procedures.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < procedures.size(); i++) {
                    Procedure p = procedures.get(i);
                    if (i > 0) sb.append('\n');
                    // Description only — never prices. Prefer category label when available.
                    String label = stringHasText(p.getName()) ? p.getName().trim() : "";
                    String category = stringHasText(p.getCategory()) ? p.getCategory().trim() : "";
                    if (stringHasText(category) && stringHasText(label)
                            && !label.equalsIgnoreCase(category)) {
                        sb.append(category).append(" — ").append(label);
                    } else if (stringHasText(category)) {
                        sb.append(category);
                    } else if (stringHasText(label)) {
                        sb.append(label);
                    } else {
                        sb.append("Service");
                    }
                }
                document.add(caseSummaryNarrativeBlock(
                        "Services / Procedures Performed", sb.toString(), sectionFont, bodyFont));
            }

            document.close();
            return baos.toByteArray();
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Unable to generate case summary PDF: " + e.getMessage(), e);
        }
    }

    private void addCaseSummaryLetterhead(Document document, Font clinicNameFont, Font contactFont)
            throws DocumentException {
        PdfPTable top = new PdfPTable(2);
        top.setWidthPercentage(100);
        top.setWidths(new float[]{0.95f, 2.4f});
        top.getDefaultCell().setBorder(Rectangle.NO_BORDER);
        top.setSpacingAfter(6);

        PdfPCell logoCell = new PdfPCell();
        logoCell.setBorder(Rectangle.NO_BORDER);
        logoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        logoCell.setPaddingRight(12);
        logoCell.setPaddingTop(2);
        logoCell.setPaddingBottom(2);
        Image logo = tryLoadClinicLogo();
        if (logo != null) {
            logo.scaleToFit(78, 78);
            logo.setAlignment(Image.ALIGN_LEFT);
            logoCell.addElement(logo);
        }
        top.addCell(logoCell);

        PdfPCell textCell = new PdfPCell();
        textCell.setBorder(Rectangle.NO_BORDER);
        textCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        textCell.setPaddingTop(4);
        Paragraph clinic = new Paragraph(CLINIC_NAME_LINE, clinicNameFont);
        clinic.setAlignment(Element.ALIGN_LEFT);
        clinic.setSpacingAfter(5);
        textCell.addElement(clinic);
        Paragraph addr = new Paragraph(CLINIC_ADDRESS_LINE, contactFont);
        addr.setLeading(12f);
        addr.setSpacingAfter(1);
        textCell.addElement(addr);
        Paragraph phone = new Paragraph(CLINIC_PHONE_LINE, contactFont);
        phone.setLeading(12f);
        phone.setSpacingAfter(1);
        textCell.addElement(phone);
        Paragraph email = new Paragraph(CLINIC_EMAIL_LINE, contactFont);
        email.setLeading(12f);
        textCell.addElement(email);
        top.addCell(textCell);
        document.add(top);
        addCaseSummaryRule(document, CS_NAVY, 0.9f, 0);
    }

    private static void addCaseSummaryRule(Document document, Color color, float thickness, float spacingAfter)
            throws DocumentException {
        LineSeparator rule = new LineSeparator(thickness, 100f, color, Element.ALIGN_CENTER, -1);
        Paragraph wrap = new Paragraph();
        wrap.add(new Chunk(rule));
        wrap.setSpacingAfter(spacingAfter);
        document.add(wrap);
    }

    /** Section heading + content table kept together for natural pagination. */
    private static PdfPTable caseSummarySectionBlock(String title, Font sectionFont, PdfPTable content)
            throws DocumentException {
        PdfPTable wrap = new PdfPTable(1);
        wrap.setWidthPercentage(100);
        wrap.setSpacingBefore(4);
        wrap.setSpacingAfter(4);
        wrap.setKeepTogether(true);

        PdfPCell head = new PdfPCell(new Phrase(title.toUpperCase(), sectionFont));
        head.setBorder(Rectangle.BOTTOM);
        head.setBorderColor(CS_RULE);
        head.setBorderWidth(0.6f);
        head.setPadding(0);
        head.setPaddingBottom(4);
        head.setPaddingTop(2);
        wrap.addCell(head);

        PdfPCell body = new PdfPCell();
        body.setBorder(Rectangle.NO_BORDER);
        body.setPadding(0);
        body.setPaddingTop(6);
        body.addElement(content);
        wrap.addCell(body);
        return wrap;
    }

    /** Narrative section (heading + body) kept together so values never orphan from headings. */
    private static PdfPTable caseSummaryNarrativeBlock(String title, String body, Font sectionFont, Font bodyFont)
            throws DocumentException {
        return caseSummaryNarrativePhraseBlock(title,
                new Phrase(stringHasText(body) ? body.trim() : "N/A", bodyFont),
                sectionFont);
    }

    /** Narrative section that preserves basic rich-text (bold / italic / underline) from clinical notes HTML. */
    private static PdfPTable caseSummaryRichNarrativeBlock(String title, String body, Font sectionFont, Font bodyFont)
            throws DocumentException {
        Phrase phrase = stringHasText(body)
                ? parseSimpleRichText(body.trim(), bodyFont)
                : new Phrase("N/A", bodyFont);
        return caseSummaryNarrativePhraseBlock(title, phrase, sectionFont);
    }

    private static PdfPTable caseSummaryNarrativePhraseBlock(String title, Phrase bodyPhrase, Font sectionFont)
            throws DocumentException {
        PdfPTable wrap = new PdfPTable(1);
        wrap.setWidthPercentage(100);
        wrap.setSpacingBefore(6);
        wrap.setSpacingAfter(2);
        wrap.setKeepTogether(true);

        PdfPCell head = new PdfPCell(new Phrase(title.toUpperCase(), sectionFont));
        head.setBorder(Rectangle.BOTTOM);
        head.setBorderColor(CS_RULE);
        head.setBorderWidth(0.6f);
        head.setPadding(0);
        head.setPaddingBottom(4);
        head.setPaddingTop(2);
        wrap.addCell(head);

        PdfPCell bodyCell = new PdfPCell(bodyPhrase != null ? bodyPhrase : new Phrase("N/A"));
        bodyCell.setBorder(Rectangle.NO_BORDER);
        bodyCell.setPadding(0);
        bodyCell.setPaddingTop(5);
        bodyCell.setLeading(13.5f, 0f);
        wrap.addCell(bodyCell);
        return wrap;
    }

    /**
     * Parses a small HTML subset from the clinical notes editor: b/strong, i/em, u, br, p/div.
     * Plain text (no tags) is returned as a single phrase.
     */
    static Phrase parseSimpleRichText(String input, Font baseFont) {
        if (!stringHasText(input)) {
            return new Phrase("N/A", baseFont);
        }
        String raw = input.trim();
        if (!raw.contains("<") && !raw.contains("&")) {
            return new Phrase(raw, baseFont);
        }

        BaseFont bf = baseFont.getBaseFont();
        float size = baseFont.getSize();
        Color color = baseFont.getColor() != null ? baseFont.getColor() : CS_INK;
        Phrase phrase = new Phrase();
        java.util.ArrayDeque<Integer> styles = new java.util.ArrayDeque<>();
        styles.push(Font.NORMAL);

        StringBuilder text = new StringBuilder();
        int i = 0;
        final int n = raw.length();
        while (i < n) {
            char c = raw.charAt(i);
            if (c == '<') {
                int close = raw.indexOf('>', i + 1);
                if (close < 0) {
                    text.append(c);
                    i++;
                    continue;
                }
                flushRichText(phrase, text, styles.peek(), bf, size, color);
                String tag = raw.substring(i + 1, close).trim().toLowerCase();
                boolean closing = tag.startsWith("/");
                if (closing) {
                    tag = tag.substring(1).trim();
                }
                // strip attributes: "br /" or "br/"
                int space = tag.indexOf(' ');
                if (space > 0) tag = tag.substring(0, space);
                if (tag.endsWith("/")) tag = tag.substring(0, tag.length() - 1).trim();

                if ("br".equals(tag)) {
                    phrase.add(Chunk.NEWLINE);
                } else if ("b".equals(tag) || "strong".equals(tag)) {
                    if (closing) popStyle(styles, Font.BOLD);
                    else styles.push(styles.peek() | Font.BOLD);
                } else if ("i".equals(tag) || "em".equals(tag)) {
                    if (closing) popStyle(styles, Font.ITALIC);
                    else styles.push(styles.peek() | Font.ITALIC);
                } else if ("u".equals(tag)) {
                    if (closing) popStyle(styles, Font.UNDERLINE);
                    else styles.push(styles.peek() | Font.UNDERLINE);
                } else if ("p".equals(tag) || "div".equals(tag)) {
                    if (closing && phrase.size() > 0) {
                        phrase.add(Chunk.NEWLINE);
                    }
                }
                // ignore other tags
                i = close + 1;
                continue;
            }
            if (c == '&') {
                int semi = raw.indexOf(';', i + 1);
                if (semi > i && semi - i <= 10) {
                    String ent = raw.substring(i + 1, semi).toLowerCase();
                    flushRichText(phrase, text, styles.peek(), bf, size, color);
                    if ("nbsp".equals(ent) || "#160".equals(ent)) text.append(' ');
                    else if ("amp".equals(ent)) text.append('&');
                    else if ("lt".equals(ent)) text.append('<');
                    else if ("gt".equals(ent)) text.append('>');
                    else if ("quot".equals(ent)) text.append('"');
                    else text.append(raw, i, semi + 1);
                    i = semi + 1;
                    continue;
                }
            }
            text.append(c);
            i++;
        }
        flushRichText(phrase, text, styles.peek(), bf, size, color);
        if (phrase.size() == 0) {
            return new Phrase(stripHtmlTags(raw), baseFont);
        }
        return phrase;
    }

    private static void flushRichText(Phrase phrase, StringBuilder text, Integer style,
                                      BaseFont bf, float size, Color color) {
        if (text.length() == 0) return;
        int st = style != null ? style : Font.NORMAL;
        phrase.add(new Chunk(text.toString(), new Font(bf, size, st, color)));
        text.setLength(0);
    }

    private static void popStyle(java.util.ArrayDeque<Integer> styles, int bit) {
        if (styles.size() <= 1) return;
        // Prefer popping the matching push; otherwise just pop one level.
        Integer top = styles.peek();
        if (top != null && (top & bit) != 0) {
            styles.pop();
        } else if (styles.size() > 1) {
            styles.pop();
        }
    }

    private static String stripHtmlTags(String html) {
        if (!stringHasText(html)) return "";
        return html
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</?(p|div)[^>]*>", "\n")
                .replaceAll("<[^>]+>", "")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replaceAll("[ \\t]+\\n", "\n")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    private static PdfPCell caseSummaryMetaBlock(String label, String value, Font labelFont, Font valueFont) {
        PdfPCell cell = new PdfPCell();
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPadding(0);
        cell.setPaddingRight(14);
        cell.setPaddingBottom(8);
        Paragraph lab = new Paragraph(label.toUpperCase(), labelFont);
        lab.setSpacingAfter(2);
        cell.addElement(lab);
        Paragraph val = new Paragraph(value != null ? value : "N/A", valueFont);
        val.setLeading(13f);
        cell.addElement(val);
        return cell;
    }

    private static PdfPCell caseSummaryEmptyCell() {
        PdfPCell cell = new PdfPCell(new Phrase(""));
        cell.setBorder(Rectangle.NO_BORDER);
        return cell;
    }

    private static PdfPTable caseSummaryFieldGrid(int columns, String[][] fields, Font labelFont, Font valueFont)
            throws DocumentException {
        PdfPTable table = new PdfPTable(columns);
        table.setWidthPercentage(100);
        table.getDefaultCell().setBorder(Rectangle.NO_BORDER);
        for (String[] field : fields) {
            PdfPCell cell = new PdfPCell();
            cell.setBorder(Rectangle.NO_BORDER);
            cell.setPadding(0);
            cell.setPaddingRight(12);
            cell.setPaddingBottom(8);
            Paragraph lab = new Paragraph(field[0].toUpperCase(), labelFont);
            lab.setSpacingAfter(2);
            cell.addElement(lab);
            Paragraph val = new Paragraph(displayOrNa(field[1]), valueFont);
            val.setLeading(12.5f);
            cell.addElement(val);
            table.addCell(cell);
        }
        int remainder = fields.length % columns;
        if (remainder != 0) {
            for (int i = 0; i < columns - remainder; i++) {
                table.addCell(caseSummaryEmptyCell());
            }
        }
        return table;
    }

    private static String displayOrNa(String value) {
        if (value == null || value.isBlank()) return "N/A";
        return value.trim();
    }
    
    /**
     * Footer event for pet profile PDF.
     */
    private static class PetProfileFooterEvent extends PdfPageEventHelper {
        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            int pageNumber = writer.getCurrentPageNumber();
            
            float y = document.bottom() - 10;
            Font footerFont = new Font(Font.HELVETICA, 9, Font.NORMAL, Color.DARK_GRAY);
            
            Phrase footer = new Phrase("Page " + pageNumber, footerFont);
            ColumnText.showTextAligned(cb, Element.ALIGN_CENTER, footer, 
                (document.left() + document.right()) / 2, y, 0);
        }
    }
    
    /**
     * Footer event for all pets PDF.
     */
    private static class AllPetsFooterEvent extends PdfPageEventHelper {
        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            int pageNumber = writer.getCurrentPageNumber();
            
            float y = document.bottom() - 10;
            Font footerFont = new Font(Font.HELVETICA, 9, Font.NORMAL, Color.DARK_GRAY);
            
            String footerText = "Generated: " + TS.format(LocalDateTime.now()) + " | Page " + pageNumber;
            Phrase footer = new Phrase(footerText, footerFont);
            ColumnText.showTextAligned(cb, Element.ALIGN_CENTER, footer, 
                (document.left() + document.right()) / 2, y, 0);
        }
    }

    private static class CaseSummaryFooterEvent extends PdfPageEventHelper {
        private PdfTemplate total;
        private BaseFont baseFont;

        @Override
        public void onOpenDocument(PdfWriter writer, Document document) {
            try {
                this.baseFont = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.EMBEDDED);
            } catch (Exception e) {
                this.baseFont = null;
            }
            total = writer.getDirectContent().createTemplate(24, 12);
        }

        @Override
        public void onEndPage(PdfWriter writer, Document document) {
            PdfContentByte cb = writer.getDirectContent();
            float y = document.bottom() - 16;
            float left = document.left();
            float right = document.right();

            cb.setColorStroke(CS_RULE);
            cb.setLineWidth(0.55f);
            cb.moveTo(left, y + 11);
            cb.lineTo(right, y + 11);
            cb.stroke();

            Font footerFont = new Font(Font.HELVETICA, 8, Font.NORMAL, CS_MUTED);
            int pageNumber = writer.getCurrentPageNumber();
            String prefix = "Bayport Veterinary Clinic  |  Confidential Clinical Record  |  Page "
                    + pageNumber + " of ";
            float textWidth = 0f;
            try {
                BaseFont measure = baseFont != null
                        ? baseFont
                        : BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.EMBEDDED);
                textWidth = measure.getWidthPoint(prefix, 8);
            } catch (Exception ignored) {}
            float startX = (left + right - textWidth - 12) / 2f;
            ColumnText.showTextAligned(cb, Element.ALIGN_LEFT, new Phrase(prefix, footerFont), startX, y, 0);
            cb.addTemplate(total, startX + textWidth, y);
        }

        @Override
        public void onCloseDocument(PdfWriter writer, Document document) {
            try {
                int totalPages = Math.max(1, writer.getPageNumber() - 1);
                total.beginText();
                BaseFont font = baseFont != null
                        ? baseFont
                        : BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.EMBEDDED);
                total.setFontAndSize(font, 8);
                total.setColorFill(CS_MUTED);
                total.showText(String.valueOf(totalPages));
                total.endText();
            } catch (Exception ignored) {
                // keep footer without total if template write fails
            }
        }
    }
}
