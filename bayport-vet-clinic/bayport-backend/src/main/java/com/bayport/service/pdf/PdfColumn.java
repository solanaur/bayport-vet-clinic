package com.bayport.service.pdf;

import com.lowagie.text.Element;

/**
 * Column definition for branded report tables.
 */
public final class PdfColumn {

    public enum Align {
        LEFT(Element.ALIGN_LEFT),
        CENTER(Element.ALIGN_CENTER),
        RIGHT(Element.ALIGN_RIGHT);

        final int pdfAlign;

        Align(int pdfAlign) {
            this.pdfAlign = pdfAlign;
        }
    }

    public final String header;
    public final float relativeWidth;
    public final Align align;

    public PdfColumn(String header, float relativeWidth) {
        this(header, relativeWidth, Align.LEFT);
    }

    public PdfColumn(String header, float relativeWidth, Align align) {
        this.header = header;
        this.relativeWidth = relativeWidth;
        this.align = align != null ? align : Align.LEFT;
    }
}
