package com.bayport.service.pdf;

import com.lowagie.text.PageSize;
import com.lowagie.text.Rectangle;

import java.awt.Color;

/**
 * Global PDF design tokens for Bayport Veterinary Clinic corporate reports.
 * Measurements follow the clinic PDF design system (A4, mm-based spacing).
 */
public final class PdfDesignTokens {

    private PdfDesignTokens() {}

    /** 1 mm in PDF points (1/72"). */
    public static final float MM = 72f / 25.4f;

    public static final Rectangle PAGE_SIZE = PageSize.A4;
    public static final float MARGIN_LEFT = 16f * MM;
    public static final float MARGIN_RIGHT = 16f * MM;
    public static final float MARGIN_TOP = 18f * MM;
    public static final float MARGIN_BOTTOM = 17f * MM;

    public static final Color PRIMARY_NAVY = new Color(0x12, 0x3F, 0x73);
    public static final Color SECONDARY_BLUE = new Color(0x1D, 0x5F, 0xA7);
    public static final Color LIGHT_BLUE = new Color(0xEA, 0xF2, 0xFA);
    public static final Color ALT_ROW = new Color(0xF5, 0xF8, 0xFC);
    public static final Color TEXT_MAIN = new Color(0x26, 0x34, 0x45);
    public static final Color TEXT_SECONDARY = new Color(0x64, 0x74, 0x8B);
    public static final Color BORDER = new Color(0xDC, 0xE3, 0xEB);
    public static final Color WHITE = Color.WHITE;

    public static final String CLINIC_NAME = "BAYPORT VETERINARY CLINIC";
    public static final String CLINIC_ADDRESS = "322 Quirino Avenue, Brgy. Don Galo, Para\u00f1aque City";
    public static final String CLINIC_PHONE = "Contact number: 0968 633 2940";
    public static final String CLINIC_SHORT_NAME = "Bayport Veterinary Clinic";

    public static final float HEADER_HEIGHT = 24f * MM;
    public static final float LOGO_SIZE = 16f * MM;
    public static final float LOGO_GAP = 4f * MM;
    public static final float HEADER_DIVIDER_THICKNESS = 0.8f;
    public static final float SPACE_BELOW_HEADER_DIVIDER = 7f * MM;

    public static final float TITLE_SIZE = 17f;
    public static final float CLINIC_NAME_SIZE = 15f;
    public static final float SECTION_SIZE = 11f;
    public static final float TABLE_HEADER_SIZE = 9f;
    public static final float TABLE_BODY_SIZE = 8.5f;
    public static final float IMPORTANT_SIZE = 9f;
    public static final float META_LABEL_SIZE = 8f;
    public static final float META_VALUE_SIZE = 8.5f;
    public static final float FOOTER_SIZE = 7.5f;

    public static final float SPACE_ABOVE_TITLE = 3f * MM;
    public static final float SPACE_BELOW_TITLE = 2f * MM;
    public static final float META_LINE_GAP = 2f * MM;
    public static final float SPACE_BELOW_METADATA = 6f * MM;
    public static final float SECTION_TO_TABLE = 4f * MM;
    public static final float BETWEEN_SECTIONS = 8f * MM;

    public static final float TABLE_HEADER_VPAD = 7f;
    public static final float TABLE_HEADER_HPAD = 7f;
    public static final float TABLE_BODY_VPAD = 6f;
    public static final float TABLE_BODY_HPAD = 7f;
    public static final float ROW_DIVIDER = 0.4f;
    public static final float FOOTER_DIVIDER = 0.5f;
}
