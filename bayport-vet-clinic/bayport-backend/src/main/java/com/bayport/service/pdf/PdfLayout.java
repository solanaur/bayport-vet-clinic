package com.bayport.service.pdf;

import com.lowagie.text.Chunk;
import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.lowagie.text.pdf.draw.LineSeparator;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reusable corporate PDF layout primitives (header, title, metadata, tables, sections).
 */
public final class PdfLayout {

    private static final DateTimeFormatter GENERATED_FMT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, h:mm a");

    private PdfLayout() {}

    public static Document createPortraitDocument() {
        return new Document(
                PdfDesignTokens.PAGE_SIZE,
                PdfDesignTokens.MARGIN_LEFT,
                PdfDesignTokens.MARGIN_RIGHT,
                PdfDesignTokens.MARGIN_TOP,
                PdfDesignTokens.MARGIN_BOTTOM);
    }

    public static Document createLandscapeDocument() {
        return new Document(
                PdfDesignTokens.PAGE_SIZE.rotate(),
                PdfDesignTokens.MARGIN_LEFT,
                PdfDesignTokens.MARGIN_RIGHT,
                PdfDesignTokens.MARGIN_TOP,
                PdfDesignTokens.MARGIN_BOTTOM);
    }

    public static PdfWriter openWriter(Document document, ByteArrayOutputStream baos, String preparedBy, PdfReportTheme theme)
            throws DocumentException {
        PdfWriter writer = PdfWriter.getInstance(document, baos);
        writer.setPageEvent(new PdfReportFooterEvent(preparedBy, theme));
        return writer;
    }

    /** Clinic logo + name/address/phone + navy divider. */
    public static void addHeader(Document document, PdfReportTheme theme) throws DocumentException {
        PdfPTable top = new PdfPTable(2);
        top.setWidthPercentage(100);
        float logoCol = PdfDesignTokens.LOGO_SIZE + PdfDesignTokens.LOGO_GAP;
        float usable = document.right() - document.left();
        top.setTotalWidth(usable);
        top.setLockedWidth(false);
        top.setWidths(new float[]{logoCol, Math.max(40f, usable - logoCol)});
        top.getDefaultCell().setBorder(Rectangle.NO_BORDER);
        top.setSpacingAfter(0);

        PdfPCell logoCell = new PdfPCell();
        logoCell.setBorder(Rectangle.NO_BORDER);
        logoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        logoCell.setPaddingRight(PdfDesignTokens.LOGO_GAP);
        logoCell.setFixedHeight(PdfDesignTokens.HEADER_HEIGHT);
        Image logo = tryLoadClinicLogo();
        if (logo != null) {
            logo.scaleToFit(PdfDesignTokens.LOGO_SIZE, PdfDesignTokens.LOGO_SIZE);
            logoCell.addElement(logo);
        }
        top.addCell(logoCell);

        PdfPCell textCell = new PdfPCell();
        textCell.setBorder(Rectangle.NO_BORDER);
        textCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        textCell.setFixedHeight(PdfDesignTokens.HEADER_HEIGHT);
        Paragraph name = new Paragraph(PdfDesignTokens.CLINIC_NAME, theme.clinicName);
        name.setSpacingAfter(2f);
        textCell.addElement(name);
        textCell.addElement(new Paragraph(PdfDesignTokens.CLINIC_ADDRESS, theme.contact));
        textCell.addElement(new Paragraph(PdfDesignTokens.CLINIC_PHONE, theme.contact));
        top.addCell(textCell);

        document.add(top);

        LineSeparator divider = new LineSeparator(
                PdfDesignTokens.HEADER_DIVIDER_THICKNESS,
                100f,
                PdfDesignTokens.PRIMARY_NAVY,
                Element.ALIGN_CENTER,
                -2f);
        document.add(new Chunk(divider));
        Paragraph spacer = new Paragraph(" ");
        spacer.setLeading(PdfDesignTokens.SPACE_BELOW_HEADER_DIVIDER);
        spacer.setSpacingAfter(0);
        document.add(spacer);
    }

    public static void addDocumentTitle(Document document, PdfReportTheme theme, String title)
            throws DocumentException {
        Paragraph p = new Paragraph(title, theme.documentTitle);
        p.setSpacingBefore(PdfDesignTokens.SPACE_ABOVE_TITLE);
        p.setSpacingAfter(PdfDesignTokens.SPACE_BELOW_TITLE);
        document.add(p);
    }

    public static void addMetadata(Document document, PdfReportTheme theme, Map<String, String> entries)
            throws DocumentException {
        if (entries == null || entries.isEmpty()) {
            return;
        }
        boolean first = true;
        for (Map.Entry<String, String> e : entries.entrySet()) {
            Paragraph line = new Paragraph();
            line.add(new Chunk(e.getKey() + ": ", theme.metaLabel));
            line.add(new Chunk(e.getValue() != null ? e.getValue() : "", theme.metaValue));
            if (first) {
                line.setSpacingBefore(0);
                first = false;
            } else {
                line.setSpacingBefore(PdfDesignTokens.META_LINE_GAP - 4f);
            }
            line.setSpacingAfter(0);
            document.add(line);
        }
        Paragraph after = new Paragraph(" ");
        after.setLeading(PdfDesignTokens.SPACE_BELOW_METADATA);
        document.add(after);
    }

    public static Map<String, String> metadataWithGenerated(Map<String, String> base) {
        LinkedHashMap<String, String> out = new LinkedHashMap<>();
        if (base != null) {
            out.putAll(base);
        }
        out.putIfAbsent("Generated", formatGeneratedNow());
        return out;
    }

    public static String formatGeneratedNow() {
        return GENERATED_FMT.format(LocalDateTime.now());
    }

    public static void addSectionHeading(Document document, PdfReportTheme theme, String heading)
            throws DocumentException {
        Paragraph p = new Paragraph(heading, theme.sectionHeading);
        p.setSpacingBefore(PdfDesignTokens.BETWEEN_SECTIONS);
        p.setSpacingAfter(PdfDesignTokens.SECTION_TO_TABLE);
        document.add(p);
    }

    public static PdfPTable createTable(PdfReportTheme theme, PdfColumn... columns) throws DocumentException {
        float[] widths = new float[columns.length];
        for (int i = 0; i < columns.length; i++) {
            widths[i] = columns[i].relativeWidth;
        }
        PdfPTable table = new PdfPTable(widths);
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        table.setSplitLate(false);
        table.setKeepTogether(false);
        for (PdfColumn col : columns) {
            table.addCell(headerCell(col.header, theme.tableHeader, col.align.pdfAlign));
        }
        return table;
    }

    public static void addBodyRow(PdfPTable table, PdfReportTheme theme, PdfColumn[] columns, String... values) {
        // Odd rows white, even rows ALT_ROW (1-based data row index after header).
        int dataRows = table.size() - table.getHeaderRows();
        boolean alt = dataRows % 2 == 1;
        for (int i = 0; i < columns.length; i++) {
            String text = i < values.length && values[i] != null ? values[i] : "";
            table.addCell(bodyCell(text, theme.tableBody, columns[i].align.pdfAlign, alt));
        }
    }

    public static void addBodyRowImportant(
            PdfPTable table, PdfReportTheme theme, PdfColumn[] columns, boolean[] importantFlags, String... values) {
        int dataRows = table.size() - table.getHeaderRows();
        boolean alt = dataRows % 2 == 1;
        for (int i = 0; i < columns.length; i++) {
            String text = i < values.length && values[i] != null ? values[i] : "";
            boolean important = importantFlags != null && i < importantFlags.length && importantFlags[i];
            Font font = important ? theme.important : theme.tableBody;
            table.addCell(bodyCell(text, font, columns[i].align.pdfAlign, alt));
        }
    }

    public static PdfPCell headerCell(String text, Font font, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "", font));
        cell.setBackgroundColor(PdfDesignTokens.PRIMARY_NAVY);
        cell.setBorder(Rectangle.NO_BORDER);
        cell.setPaddingTop(PdfDesignTokens.TABLE_HEADER_VPAD);
        cell.setPaddingBottom(PdfDesignTokens.TABLE_HEADER_VPAD);
        cell.setPaddingLeft(PdfDesignTokens.TABLE_HEADER_HPAD);
        cell.setPaddingRight(PdfDesignTokens.TABLE_HEADER_HPAD);
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return cell;
    }

    public static PdfPCell bodyCell(String text, Font font, int align, boolean alternate) {
        PdfPCell cell = new PdfPCell(new Phrase(text != null ? text : "", font));
        cell.setBackgroundColor(alternate ? PdfDesignTokens.ALT_ROW : PdfDesignTokens.WHITE);
        cell.setBorder(Rectangle.BOTTOM);
        cell.setBorderWidthBottom(PdfDesignTokens.ROW_DIVIDER);
        cell.setBorderColor(PdfDesignTokens.BORDER);
        cell.setPaddingTop(PdfDesignTokens.TABLE_BODY_VPAD);
        cell.setPaddingBottom(PdfDesignTokens.TABLE_BODY_VPAD);
        cell.setPaddingLeft(PdfDesignTokens.TABLE_BODY_HPAD);
        cell.setPaddingRight(PdfDesignTokens.TABLE_BODY_HPAD);
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setLeading(10.5f, 0f);
        return cell;
    }

    /** Borderless key/value row used for compact info panels. */
    public static void addKeyValueRow(PdfPTable table, PdfReportTheme theme, String key, String value) {
        PdfPCell labelCell = new PdfPCell(new Phrase(key, theme.metaLabel));
        labelCell.setBorder(Rectangle.NO_BORDER);
        labelCell.setPaddingTop(3f);
        labelCell.setPaddingBottom(3f);
        labelCell.setPaddingRight(6f);
        table.addCell(labelCell);

        PdfPCell valueCell = new PdfPCell(new Phrase(value != null ? value : "", theme.metaValue));
        valueCell.setBorder(Rectangle.NO_BORDER);
        valueCell.setPaddingTop(3f);
        valueCell.setPaddingBottom(3f);
        table.addCell(valueCell);
    }

    public static Image tryLoadClinicLogo() {
        String[] classpathCandidates = {
                "/assets/logo.png",
                "/assets/logotrans.png",
                "/static/assets/logo.png",
                "/logo.png"
        };
        for (String candidate : classpathCandidates) {
            try (InputStream in = PdfLayout.class.getResourceAsStream(candidate)) {
                if (in != null) {
                    return Image.getInstance(in.readAllBytes());
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    public static String humanizeKind(String kind) {
        if (kind == null || kind.isBlank()) {
            return "Report";
        }
        String[] parts = kind.trim().split("[-_\\s]+");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) sb.append(part.substring(1).toLowerCase());
        }
        return sb.toString();
    }

    public static void addEmptyNotice(Document document, PdfReportTheme theme, String message)
            throws DocumentException {
        Paragraph p = new Paragraph(message, theme.tableBody);
        p.setSpacingBefore(4f);
        document.add(p);
    }

    public static PdfColumn[] columns(PdfColumn... cols) {
        return cols;
    }

    public static void fillTable(
            Document document,
            PdfReportTheme theme,
            PdfColumn[] columns,
            List<String[]> rows) throws DocumentException {
        if (rows == null || rows.isEmpty()) {
            addEmptyNotice(document, theme, "No records to display.");
            return;
        }
        PdfPTable table = createTable(theme, columns);
        for (String[] row : rows) {
            addBodyRow(table, theme, columns, row);
        }
        document.add(table);
    }
}
