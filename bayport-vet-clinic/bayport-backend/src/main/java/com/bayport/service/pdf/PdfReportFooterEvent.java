package com.bayport.service.pdf;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.ColumnText;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPageEventHelper;
import com.lowagie.text.pdf.PdfTemplate;
import com.lowagie.text.pdf.PdfWriter;

/**
 * Standard report footer: Prepared by (left) · clinic name (center) · Page X of Y (right).
 */
public final class PdfReportFooterEvent extends PdfPageEventHelper {

    private final String preparedBy;
    private final PdfReportTheme theme;
    private PdfTemplate totalPages;
    private float footerBaseline;

    public PdfReportFooterEvent(String preparedBy, PdfReportTheme theme) {
        this.preparedBy = (preparedBy == null || preparedBy.isBlank()) ? "Front Office" : preparedBy.trim();
        this.theme = theme != null ? theme : PdfReportTheme.create();
    }

    @Override
    public void onOpenDocument(PdfWriter writer, Document document) {
        totalPages = writer.getDirectContent().createTemplate(48, 14);
        footerBaseline = Math.max(10f, document.bottom() - (3f * PdfDesignTokens.MM));
    }

    @Override
    public void onEndPage(PdfWriter writer, Document document) {
        PdfContentByte cb = writer.getDirectContent();
        float left = document.left();
        float right = document.right();
        float mid = (left + right) / 2f;
        float y = footerBaseline;
        float dividerY = y + 8f;

        cb.saveState();
        cb.setColorStroke(PdfDesignTokens.BORDER);
        cb.setLineWidth(PdfDesignTokens.FOOTER_DIVIDER);
        cb.moveTo(left, dividerY);
        cb.lineTo(right, dividerY);
        cb.stroke();
        cb.restoreState();

        Font footer = theme.footer;
        Font pageFont = theme.pageNumber;

        ColumnText.showTextAligned(
                cb,
                Element.ALIGN_LEFT,
                new Phrase("Prepared by: " + preparedBy, footer),
                left,
                y,
                0);

        ColumnText.showTextAligned(
                cb,
                Element.ALIGN_CENTER,
                new Phrase(PdfDesignTokens.CLINIC_SHORT_NAME, footer),
                mid,
                y,
                0);

        int page = writer.getPageNumber();
        String prefix = "Page " + page + " of ";
        float prefixWidth = theme.family.medium.getWidthPoint(prefix, PdfDesignTokens.FOOTER_SIZE);
        float totalBoxWidth = 18f;
        float blockWidth = prefixWidth + totalBoxWidth;
        float blockLeft = right - blockWidth;

        ColumnText.showTextAligned(
                cb,
                Element.ALIGN_LEFT,
                new Phrase(prefix, pageFont),
                blockLeft,
                y,
                0);
        cb.addTemplate(totalPages, blockLeft + prefixWidth, y);
    }

    @Override
    public void onCloseDocument(PdfWriter writer, Document document) {
        try {
            int total = Math.max(1, writer.getPageNumber() - 1);
            totalPages.beginText();
            totalPages.setFontAndSize(theme.family.medium, PdfDesignTokens.FOOTER_SIZE);
            totalPages.setColorFill(PdfDesignTokens.TEXT_SECONDARY);
            totalPages.showText(String.valueOf(total));
            totalPages.endText();
        } catch (Exception ignored) {
            // page total is non-critical
        }
    }
}
