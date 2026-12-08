package com.bayport.service.pdf;

import com.lowagie.text.Font;

/**
 * Pre-built font roles for corporate report PDFs.
 */
public final class PdfReportTheme {

    public final PdfFonts.Family family;
    public final Font clinicName;
    public final Font documentTitle;
    public final Font sectionHeading;
    public final Font tableHeader;
    public final Font tableBody;
    public final Font important;
    public final Font metaLabel;
    public final Font metaValue;
    public final Font footer;
    public final Font pageNumber;
    public final Font contact;

    private PdfReportTheme(PdfFonts.Family family) {
        this.family = family;
        this.clinicName = family.bold(PdfDesignTokens.CLINIC_NAME_SIZE, PdfDesignTokens.PRIMARY_NAVY);
        this.documentTitle = family.bold(PdfDesignTokens.TITLE_SIZE, PdfDesignTokens.PRIMARY_NAVY);
        this.sectionHeading = family.bold(PdfDesignTokens.SECTION_SIZE, PdfDesignTokens.PRIMARY_NAVY);
        this.tableHeader = family.bold(PdfDesignTokens.TABLE_HEADER_SIZE, PdfDesignTokens.WHITE);
        this.tableBody = family.regular(PdfDesignTokens.TABLE_BODY_SIZE, PdfDesignTokens.TEXT_MAIN);
        this.important = family.semibold(PdfDesignTokens.IMPORTANT_SIZE, PdfDesignTokens.TEXT_MAIN);
        this.metaLabel = family.semibold(PdfDesignTokens.META_LABEL_SIZE, PdfDesignTokens.TEXT_SECONDARY);
        this.metaValue = family.medium(PdfDesignTokens.META_VALUE_SIZE, PdfDesignTokens.TEXT_MAIN);
        this.footer = family.regular(PdfDesignTokens.FOOTER_SIZE, PdfDesignTokens.TEXT_SECONDARY);
        this.pageNumber = family.medium(PdfDesignTokens.FOOTER_SIZE, PdfDesignTokens.TEXT_SECONDARY);
        this.contact = family.regular(PdfDesignTokens.META_LABEL_SIZE, PdfDesignTokens.TEXT_SECONDARY);
    }

    public static PdfReportTheme create() {
        return new PdfReportTheme(PdfFonts.load());
    }
}
