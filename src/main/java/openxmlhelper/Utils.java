package openxmlhelper;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

public final class Utils {

    private Utils() {
    }

    /**
     * Creates a fail-closed, per-extraction XML factory.
     */
    static XMLInputFactory secureFactory() {
        XMLInputFactory f = XMLInputFactory.newDefaultFactory();
        f.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        f.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        f.setXMLResolver((publicId, systemId, base, namespace) -> {
            throw new XMLStreamException("External XML resolution prohibited");
        });
        return f;
    }

    /**
     * Appends the current parser text without allocating a String.
     */
    static void appendXmlText(XMLStreamReader r, StringBuilder out) {
        out.append(r.getTextCharacters(), r.getTextStart(), r.getTextLength());
    }

    /**
     * Reads a text-only element, leaving the reader at its closing tag.
     */
    static void appendElementText(XMLStreamReader r, StringBuilder out) throws XMLStreamException {
        while (r.hasNext()) {
            switch (r.next()) {
                case XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA,
                     XMLStreamConstants.SPACE -> appendXmlText(r, out);
                case XMLStreamConstants.ENTITY_REFERENCE -> out.append(r.getText());
                case XMLStreamConstants.END_ELEMENT -> {
                    return;
                }
                case XMLStreamConstants.COMMENT, XMLStreamConstants.PROCESSING_INSTRUCTION -> {
                }
                default -> throw new XMLStreamException("Expected text-only element", r.getLocation());
            }
        }
        throw new XMLStreamException("Unclosed text element", r.getLocation());
    }

    static void trimTrailingNewlines(StringBuilder out, int start) {
        while (out.length() > start && endsWithNewline(out)) out.setLength(out.length() - 1);
    }

    /**
     * In-place LF normalization, preserving CRLF as a single newline.
     */
    static void normalizeNewlinesToLf(StringBuilder out) {
        int read = out.indexOf("\r");
        if (read < 0) return;
        int write = read;
        while (read < out.length()) {
            char c = out.charAt(read++);
            if (c == '\r') {
                if (read < out.length() && out.charAt(read) == '\n') read++;
                c = '\n';
            }
            out.setCharAt(write++, c);
        }
        out.setLength(write);
    }

    /**
     * Row state uses offsets rather than temporary cell strings.
     */
    static final class Row {
        final int start;
        int cellStart = -1;
        int cells;
        int repeat = 1;
        int cellRepeat = 1;

        Row(int start) {
            this.start = start;
        }

        void beginCell(StringBuilder out) {
            if (cells++ > 0) out.append('\t');
            cellStart = out.length();
        }

        void endCell(StringBuilder out) throws XMLStreamException {
            if (cellStart < 0) return;
            trimTrailingNewlines(out, cellStart);
            int end = out.length();
            checkExpansion(out, (long) (cellRepeat - 1) * (end - cellStart + 1L));
            for (int i = 1; i < cellRepeat; i++) {
                out.append('\t');
                out.append(out, cellStart, end);
            }
            cellStart = -1;
        }

        private static void checkExpansion(StringBuilder out, long extra) throws XMLStreamException {
            if (extra > 0 && out.length() + extra > 64L * 1024 * 1024)
                throw new XMLStreamException("Repeated table content exceeds expansion limit");
        }

        void finish(StringBuilder out) throws XMLStreamException {
            out.append('\n');
            int end = out.length();
            checkExpansion(out, (long) (repeat - 1) * (end - start));
            for (int i = 1; i < repeat; i++) out.append(out, start, end);
        }
    }

    static boolean endsWithNewline(StringBuilder sb) {
        if (sb.length() == 0)
            return true;

        char c = sb.charAt(sb.length() - 1);
        return c == '\n' || c == '\r';
    }

    static String trimTrailingNewlines(String s) {
        int i = s.length();
        while (i > 0) {
            char c = s.charAt(i - 1);
            if (c == '\n' || c == '\r')
                i--;
            else
                break;
        }
        return (i == s.length()) ? s : s.substring(0, i);
    }

    static String normalizeNewlinesToLf(String s) {
        return s.replace("\r\n", "\n").replace("\r", "\n");
    }

    static String readAll(BufferedReader br) throws IOException {
        StringBuilder sb = new StringBuilder(4096);
        char[] buf = new char[8192];
        int n;
        while ((n = br.read(buf)) >= 0) {
            sb.append(buf, 0, n);
        }
        return sb.toString();
    }

    static List<String> distinctIgnoreCasePreserveOrder(List<String> input) {
        List<String> out = new ArrayList<>(input.size());
        HashSet<String> seenLower = new HashSet<>(input.size() * 2);
        for (String s : input) {
            String k = s.toLowerCase(Locale.ROOT);
            if (seenLower.add(k)) {
                out.add(s);
            }
        }
        return out;
    }

    static StringBuilder currentTarget(boolean inCell, StringBuilder currentCell, StringBuilder sb) {
        return (inCell && currentCell != null) ? currentCell : sb;
    }

    static void trySet(XMLInputFactory f, String key, Object value) {
        try {
            f.setProperty(key, value);
        } catch (Exception ignore) {
        }
    }

    static String getAttr(XMLStreamReader r, String ns, String localName) {
        String v = r.getAttributeValue(ns, localName);
        if (v != null) return v;

        for (int i = 0; i < r.getAttributeCount(); i++) {
            String ln = r.getAttributeLocalName(i);
            if (localName.equals(ln)) {
                return r.getAttributeValue(i);
            }
        }
        return null;
    }

    static String getAttrAny(XMLStreamReader r, String ns, String localName) {
        String v = r.getAttributeValue(ns, localName);
        if (v != null) return v;
        for (int i = 0; i < r.getAttributeCount(); i++) {
            if (localName.equals(r.getAttributeLocalName(i))) {
                return r.getAttributeValue(i);
            }
        }
        return null;
    }

    static Integer tryParseInt(String s) {
        if (s == null) return null;
        try {
            return Integer.valueOf(s.trim());
        } catch (Exception ex) {
            return null;
        }
    }

    static void skipElement(XMLStreamReader r) throws XMLStreamException {
        int depth = 1;
        while (depth > 0 && r.hasNext()) {
            int e = r.next();
            if (e == XMLStreamConstants.START_ELEMENT) depth++;
            else if (e == XMLStreamConstants.END_ELEMENT) depth--;
        }
    }

    static boolean equalsIgnoreCase(String a, String b) {
        return a != null && a.equalsIgnoreCase(b);
    }

    /**
     * Flushes a collected table row into the output:
     * joins cells with TAB, then appends LF.
     *
     * @param out      output buffer
     * @param rowCells cells collected for the current row (maybe null)
     */
    static void appendRowAsTsvLine(StringBuilder out, List<String> rowCells) {
        if (rowCells == null) return;

        for (int i = 0; i < rowCells.size(); i++) {
            if (i > 0) out.append('\t');
            String cell = rowCells.get(i);
            if (cell != null) out.append(cell);
        }
        out.append('\n');
    }
}
