package com.bayport.service.pdf;

import com.lowagie.text.Font;
import com.lowagie.text.pdf.BaseFont;

import java.awt.Color;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Loads Inter (embedded) with Arial / Helvetica fallbacks for PDF reports.
 */
public final class PdfFonts {

    private PdfFonts() {}

    public static final class Family {
        public final BaseFont regular;
        public final BaseFont medium;
        public final BaseFont semibold;
        public final BaseFont bold;
        public final String familyName;

        Family(BaseFont regular, BaseFont medium, BaseFont semibold, BaseFont bold, String familyName) {
            this.regular = regular;
            this.medium = medium != null ? medium : regular;
            this.semibold = semibold != null ? semibold : (bold != null ? bold : regular);
            this.bold = bold != null ? bold : regular;
            this.familyName = familyName;
        }

        public Font regular(float size, Color color) {
            return new Font(regular, size, Font.NORMAL, color);
        }

        public Font medium(float size, Color color) {
            return new Font(medium, size, Font.NORMAL, color);
        }

        public Font semibold(float size, Color color) {
            return new Font(semibold, size, Font.NORMAL, color);
        }

        public Font bold(float size, Color color) {
            // BaseFont is already the bold face; avoid synthetic bold.
            return new Font(bold, size, Font.NORMAL, color);
        }
    }

    public static Family load() {
        Family inter = tryLoadInter();
        if (inter != null) {
            return inter;
        }
        Family arial = tryLoadArial();
        if (arial != null) {
            return arial;
        }
        return loadHelvetica();
    }

    private static Family tryLoadInter() {
        try {
            BaseFont regular = loadClasspathFont("/fonts/Inter-Regular.ttf");
            BaseFont medium = loadClasspathFont("/fonts/Inter-Medium.ttf");
            BaseFont semibold = loadClasspathFont("/fonts/Inter-SemiBold.ttf");
            BaseFont bold = loadClasspathFont("/fonts/Inter-Bold.ttf");
            if (regular == null || bold == null) {
                return null;
            }
            return new Family(regular, medium, semibold, bold, "Inter");
        } catch (Exception e) {
            return null;
        }
    }

    private static Family tryLoadArial() {
        String[] regularPaths = {
                "/Library/Fonts/Arial.ttf",
                "/System/Library/Fonts/Supplemental/Arial.ttf",
                "C:/Windows/Fonts/arial.ttf"
        };
        String[] boldPaths = {
                "/Library/Fonts/Arial Bold.ttf",
                "/System/Library/Fonts/Supplemental/Arial Bold.ttf",
                "C:/Windows/Fonts/arialbd.ttf"
        };
        try {
            BaseFont regular = loadFileFont(regularPaths);
            BaseFont bold = loadFileFont(boldPaths);
            if (regular == null) {
                return null;
            }
            return new Family(regular, regular, bold, bold != null ? bold : regular, "Arial");
        } catch (Exception e) {
            return null;
        }
    }

    private static Family loadHelvetica() {
        try {
            BaseFont base;
            try {
                base = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            } catch (Exception e) {
                base = BaseFont.createFont(BaseFont.HELVETICA, BaseFont.WINANSI, BaseFont.EMBEDDED);
            }
            BaseFont bold;
            try {
                bold = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            } catch (Exception e) {
                try {
                    bold = BaseFont.createFont(BaseFont.HELVETICA_BOLD, BaseFont.WINANSI, BaseFont.EMBEDDED);
                } catch (Exception ignored) {
                    bold = base;
                }
            }
            return new Family(base, base, bold, bold, "Helvetica");
        } catch (Exception e) {
            throw new IllegalStateException("Unable to load PDF fonts", e);
        }
    }

    private static BaseFont loadClasspathFont(String resource) throws Exception {
        try (InputStream in = PdfFonts.class.getResourceAsStream(resource)) {
            if (in == null) {
                return null;
            }
            byte[] bytes = in.readAllBytes();
            String name = resource.substring(resource.lastIndexOf('/') + 1);
            return BaseFont.createFont(name, BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, bytes, null);
        }
    }

    private static BaseFont loadFileFont(String[] paths) throws Exception {
        for (String path : paths) {
            Path p = Path.of(path);
            if (Files.isRegularFile(p)) {
                return BaseFont.createFont(p.toAbsolutePath().toString(), BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            }
        }
        return null;
    }
}
