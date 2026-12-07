package com.example.voiceassistant.features.sheets;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * A minimal .xlsx (SpreadsheetML) writer with no library: a zip of [Content_Types].xml, _rels, workbook, worksheets and styles.
 * Numbers are numbers, dates are date serials with a date format, the header row is bold and filled, columns have widths and the
 * header row is frozen. Text is written as inline strings. Pure Java.
 */
public final class Xlsx {
    private Xlsx() {}

    /** Style ids = indexes into cellXfs of {@link #styles()}. */
    public static final int S_DEFAULT = 0, S_HEADER = 1, S_DATE = 2, S_DATETIME = 3, S_MONEY = 4, S_HOURS = 5,
            S_BOLD = 6, S_BOLD_MONEY = 7, S_BOLD_HOURS = 8, S_INT = 9;

    /** One cell: text, a number, or empty. */
    public static final class Cell {
        final String text;
        final double number;
        final boolean isNumber;
        final int style;

        private Cell(String text, double number, boolean isNumber, int style) {
            this.text = text;
            this.number = number;
            this.isNumber = isNumber;
            this.style = style;
        }

        public static Cell text(String s) {
            return new Cell(s == null ? "" : s, 0, false, S_DEFAULT);
        }

        public static Cell bold(String s) {
            return new Cell(s == null ? "" : s, 0, false, S_BOLD);
        }

        public static Cell header(String s) {
            return new Cell(s == null ? "" : s, 0, false, S_HEADER);
        }

        public static Cell num(double v, int style) {
            return new Cell("", v, true, style);
        }

        public static Cell money(double v) {
            return num(v, S_MONEY);
        }

        public static Cell hours(double v) {
            return num(v, S_HOURS);
        }

        public static Cell integer(long v) {
            return num(v, S_INT);
        }

        public static Cell date(LocalDate d) {
            return d == null ? blank() : num(serial(d), S_DATE);
        }

        public static Cell dateTime(long millis, ZoneId zone) {
            return num(serial(LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(millis), zone)), S_DATETIME);
        }

        public static Cell blank() {
            return new Cell("", 0, false, S_DEFAULT);
        }

        boolean isBlank() {
            return !isNumber && text.isEmpty() && style == S_DEFAULT;
        }
    }

    /** One worksheet. */
    public static final class Sheet {
        final String name;
        final List<List<Cell>> rows = new ArrayList<>();
        double[] widths = new double[0];
        boolean freezeHeader = true;

        public Sheet(String name) {
            this.name = safeName(name);
        }

        public Sheet widths(double... w) {
            this.widths = w;
            return this;
        }

        public Sheet noFreeze() {
            this.freezeHeader = false;
            return this;
        }

        public Sheet row(Cell... cells) {
            List<Cell> r = new ArrayList<>();
            for (Cell c : cells) r.add(c);
            rows.add(r);
            return this;
        }

        public Sheet row(List<Cell> cells) {
            rows.add(new ArrayList<>(cells));
            return this;
        }

        public Sheet headerRow(String... titles) {
            List<Cell> r = new ArrayList<>();
            for (String t : titles) r.add(Cell.header(t));
            rows.add(r);
            return this;
        }

        public int rowCount() {
            return rows.size();
        }

        public String name() {
            return name;
        }
    }

    /** The workbook: sheets in order. */
    public static final class Workbook {
        final List<Sheet> sheets = new ArrayList<>();

        public Workbook add(Sheet s) {
            sheets.add(s);
            return this;
        }

        public List<Sheet> sheets() {
            return sheets;
        }
    }

    /** Excel date serial (days since 1899-12-30, which makes 1900-03-01 onwards correct). */
    public static double serial(LocalDate d) {
        return d.toEpochDay() + 25569.0;
    }

    public static double serial(LocalDateTime t) {
        return serial(t.toLocalDate()) + t.toLocalTime().toSecondOfDay() / 86400.0;
    }

    /** Sheet names: at most 31 characters, none of []:*?/\ , never empty. */
    static String safeName(String n) {
        String s = n == null ? "" : n.replaceAll("[\\[\\]:*?/\\\\]", " ").trim();
        if (s.isEmpty()) s = "Sheet";
        return s.length() > 31 ? s.substring(0, 31) : s;
    }

    /** A text safe for XML 1.0: control characters and broken surrogates dropped, the five specials escaped. */
    static String esc(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isHighSurrogate(c) && i + 1 < s.length() && Character.isLowSurrogate(s.charAt(i + 1))) {
                sb.append(c).append(s.charAt(++i));
                continue;
            }
            if (Character.isSurrogate(c) || c == 0xFFFE || c == 0xFFFF) continue;
            if (c < 0x20 && c != '\t' && c != '\n' && c != '\r') continue;
            switch (c) {
                case '&': sb.append("&amp;"); break;
                case '<': sb.append("&lt;"); break;
                case '>': sb.append("&gt;"); break;
                case '"': sb.append("&quot;"); break;
                case '\'': sb.append("&apos;"); break;
                default: sb.append(c);
            }
        }
        return sb.toString();
    }

    /** "A", "B", ... "Z", "AA". */
    static String column(int index) {
        StringBuilder sb = new StringBuilder();
        int n = index + 1;
        while (n > 0) {
            int r = (n - 1) % 26;
            sb.insert(0, (char) ('A' + r));
            n = (n - 1) / 26;
        }
        return sb.toString();
    }

    /** The finished file's bytes, or an empty array when writing failed (it cannot, in memory, but the method never throws). */
    public static byte[] toBytes(Workbook wb) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ZipOutputStream zip = new ZipOutputStream(bos);
            put(zip, "[Content_Types].xml", contentTypes(wb.sheets.size()));
            put(zip, "_rels/.rels", rootRels());
            put(zip, "xl/workbook.xml", workbookXml(wb));
            put(zip, "xl/_rels/workbook.xml.rels", workbookRels(wb.sheets.size()));
            put(zip, "xl/styles.xml", styles());
            for (int i = 0; i < wb.sheets.size(); i++) put(zip, "xl/worksheets/sheet" + (i + 1) + ".xml", sheetXml(wb.sheets.get(i)));
            zip.close();
            return bos.toByteArray();
        } catch (IOException | RuntimeException e) {
            return new byte[0];
        }
    }

    private static void put(ZipOutputStream zip, String name, String xml) {
        try {
            zip.putNextEntry(new ZipEntry(name));
            zip.write(xml.getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final String HEAD = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n";
    private static final String NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private static final String REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";

    static String contentTypes(int sheets) {
        StringBuilder sb = new StringBuilder(HEAD);
        sb.append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
                .append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
                .append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
                .append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>")
                .append("<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>");
        for (int i = 1; i <= sheets; i++) {
            sb.append("<Override PartName=\"/xl/worksheets/sheet").append(i)
                    .append(".xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>");
        }
        return sb.append("</Types>").toString();
    }

    static String rootRels() {
        return HEAD + "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                + "<Relationship Id=\"rId1\" Type=\"" + REL_NS + "/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>";
    }

    static String workbookXml(Workbook wb) {
        StringBuilder sb = new StringBuilder(HEAD);
        sb.append("<workbook xmlns=\"").append(NS).append("\" xmlns:r=\"").append(REL_NS).append("\"><sheets>");
        List<String> used = new ArrayList<>();
        for (int i = 0; i < wb.sheets.size(); i++) {
            String name = wb.sheets.get(i).name;
            String unique = name;
            int n = 2;
            while (used.contains(unique.toLowerCase(java.util.Locale.ROOT))) {
                String suffix = " " + n++;
                unique = (name.length() + suffix.length() > 31 ? name.substring(0, 31 - suffix.length()) : name) + suffix;
            }
            used.add(unique.toLowerCase(java.util.Locale.ROOT));
            sb.append("<sheet name=\"").append(esc(unique)).append("\" sheetId=\"").append(i + 1)
                    .append("\" r:id=\"rId").append(i + 1).append("\"/>");
        }
        return sb.append("</sheets></workbook>").toString();
    }

    static String workbookRels(int sheets) {
        StringBuilder sb = new StringBuilder(HEAD);
        sb.append("<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">");
        for (int i = 1; i <= sheets; i++) {
            sb.append("<Relationship Id=\"rId").append(i).append("\" Type=\"").append(REL_NS)
                    .append("/worksheet\" Target=\"worksheets/sheet").append(i).append(".xml\"/>");
        }
        sb.append("<Relationship Id=\"rId").append(sheets + 1).append("\" Type=\"").append(REL_NS)
                .append("/styles\" Target=\"styles.xml\"/>");
        return sb.append("</Relationships>").toString();
    }

    static String styles() {
        return HEAD + "<styleSheet xmlns=\"" + NS + "\">"
                + "<numFmts count=\"4\">"
                + "<numFmt numFmtId=\"164\" formatCode=\"yyyy\\-mm\\-dd\"/>"
                + "<numFmt numFmtId=\"165\" formatCode=\"yyyy\\-mm\\-dd\\ hh:mm\"/>"
                + "<numFmt numFmtId=\"166\" formatCode=\"#,##0.00\"/>"
                + "<numFmt numFmtId=\"167\" formatCode=\"0.00\"/>"
                + "</numFmts>"
                + "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font>"
                + "<font><b/><sz val=\"11\"/><name val=\"Calibri\"/></font></fonts>"
                + "<fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill>"
                + "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FFD9E1F2\"/><bgColor indexed=\"64\"/></patternFill></fill></fills>"
                + "<borders count=\"1\"><border><left/><right/><top/><bottom/><diagonal/></border></borders>"
                + "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>"
                + "<cellXfs count=\"10\">"
                + xf(0, 0, 0)      // 0 default
                + xf(0, 1, 2)      // 1 header
                + xf(164, 0, 0)    // 2 date
                + xf(165, 0, 0)    // 3 date time
                + xf(166, 0, 0)    // 4 money
                + xf(167, 0, 0)    // 5 hours
                + xf(0, 1, 0)      // 6 bold
                + xf(166, 1, 0)    // 7 bold money
                + xf(167, 1, 0)    // 8 bold hours
                + xf(1, 0, 0)      // 9 integer
                + "</cellXfs>"
                + "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles>"
                + "</styleSheet>";
    }

    private static String xf(int numFmt, int font, int fill) {
        return "<xf numFmtId=\"" + numFmt + "\" fontId=\"" + font + "\" fillId=\"" + fill + "\" borderId=\"0\" xfId=\"0\""
                + (numFmt != 0 ? " applyNumberFormat=\"1\"" : "") + (font != 0 ? " applyFont=\"1\"" : "")
                + (fill != 0 ? " applyFill=\"1\"" : "") + "/>";
    }

    static String sheetXml(Sheet s) {
        StringBuilder sb = new StringBuilder(HEAD);
        sb.append("<worksheet xmlns=\"").append(NS).append("\">");
        sb.append("<sheetViews><sheetView workbookViewId=\"0\">");
        if (s.freezeHeader && !s.rows.isEmpty()) {
            sb.append("<pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/>");
        }
        sb.append("</sheetView></sheetViews><sheetFormatPr defaultRowHeight=\"15\"/>");
        if (s.widths.length > 0) {
            sb.append("<cols>");
            for (int i = 0; i < s.widths.length; i++) {
                sb.append("<col min=\"").append(i + 1).append("\" max=\"").append(i + 1).append("\" width=\"")
                        .append(num(s.widths[i])).append("\" customWidth=\"1\"/>");
            }
            sb.append("</cols>");
        }
        sb.append("<sheetData>");
        for (int r = 0; r < s.rows.size(); r++) {
            List<Cell> row = s.rows.get(r);
            sb.append("<row r=\"").append(r + 1).append("\">");
            for (int c = 0; c < row.size(); c++) {
                Cell cell = row.get(c);
                if (cell.isBlank()) continue;
                String ref = column(c) + (r + 1);
                if (cell.isNumber && !Double.isNaN(cell.number) && !Double.isInfinite(cell.number)) {
                    sb.append("<c r=\"").append(ref).append("\" s=\"").append(cell.style).append("\"><v>")
                            .append(num(cell.number)).append("</v></c>");
                } else if (cell.isNumber) {
                    continue;
                } else {
                    sb.append("<c r=\"").append(ref).append("\" s=\"").append(cell.style).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                            .append(esc(cell.text)).append("</t></is></c>");
                }
            }
            sb.append("</row>");
        }
        return sb.append("</sheetData></worksheet>").toString();
    }

    static String num(double v) {
        return new BigDecimal(Double.toString(v)).stripTrailingZeros().toPlainString();
    }
}
