package openxmlhelper;

import javax.xml.stream.*;
import java.io.*;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class OpenDocumentHelper {

    private OpenDocumentHelper() {
    }

    // ODF namespaces (ODT)
    private static final String NS_TEXT = "urn:oasis:names:tc:opendocument:xmlns:text:1.0";
    private static final String NS_TABLE = "urn:oasis:names:tc:opendocument:xmlns:table:1.0";

    /**
     * Extract all user-visible text from an ODT file (content.xml).
     * - Paragraphs/headings end with '\n'
     * - Tables rows are tab-separated, ending with '\n'
     */
    public static String extractOdtAllText(File odtFile) throws IOException, XMLStreamException {
        if (odtFile == null) throw new IllegalArgumentException("odtFile is null");

        try (ZipFile zip = new ZipFile(odtFile)) {
            ZipEntry content = zip.getEntry("content.xml");
            if (content == null) {
                throw new IOException("Invalid ODT: missing content.xml");
            }

            try (InputStream in = zip.getInputStream(content)) {
                return extractOdfContentXml(in);
            }
        }
    }

    private static String extractOdfContentXml(InputStream xmlStream) throws XMLStreamException {
        XMLStreamReader r = Utils.secureFactory().createXMLStreamReader(xmlStream);
        StringBuilder out = new StringBuilder(64 * 1024);
        Deque<Utils.Row> rows = new ArrayDeque<>();
        int paragraphs = 0;
        try {
            while (r.hasNext()) {
                int event = r.next();
                if (event == XMLStreamConstants.START_ELEMENT) {
                    String ns = r.getNamespaceURI();
                    String local = r.getLocalName();
                    if (NS_TABLE.equals(ns)) {
                        switch (local) {
                            case "table-row" -> {
                                Utils.Row row = new Utils.Row(out.length());
                                row.repeat = repeat(r, NS_TABLE, "number-rows-repeated");
                                rows.push(row);
                            }
                            case "table-cell", "covered-table-cell" -> {
                                if (!rows.isEmpty()) {
                                    Utils.Row row = rows.peek();
                                    row.beginCell(out);
                                    row.cellRepeat = repeat(r, NS_TABLE, "number-columns-repeated");
                                }
                            }
                        }
                    } else if (NS_TEXT.equals(ns)) {
                        switch (local) {
                            case "p", "h" -> paragraphs++;
                            case "tab" -> out.append('\t');
                            case "line-break" -> out.append('\n');
                            case "s" -> {
                                int count = repeat(r, NS_TEXT, "c");
                                for (int i = 0; i < count; i++) out.append(' ');
                            }
                        }
                    }
                } else if (event == XMLStreamConstants.CHARACTERS || event == XMLStreamConstants.CDATA
                        || event == XMLStreamConstants.SPACE) {
                    if (paragraphs > 0) Utils.appendXmlText(r, out);
                } else if (event == XMLStreamConstants.END_ELEMENT) {
                    String ns = r.getNamespaceURI();
                    String local = r.getLocalName();
                    if (NS_TEXT.equals(ns) && ("p".equals(local) || "h".equals(local))) {
                        if (paragraphs > 0) {
                            paragraphs--;
                            out.append('\n');
                        }
                    } else if (NS_TABLE.equals(ns) && !rows.isEmpty()) {
                        switch (local) {
                            case "table-cell", "covered-table-cell" -> rows.peek().endCell(out);
                            case "table-row" -> rows.pop().finish(out);
                        }
                    }
                }
            }
        } finally {
            r.close();
        }
        return out.toString();
    }

    /**
     * Rejects unreasonable repeat counts rather than silently truncating text.
     */
    private static int repeat(XMLStreamReader r, String ns, String name) throws XMLStreamException {
        String value = r.getAttributeValue(ns, name);
        if (value == null) return 1;
        Integer count = Utils.tryParseInt(value);
        if (count == null || count < 1 || count > 1_000_000) {
            throw new XMLStreamException("Invalid or excessive repeat: " + name, r.getLocation());
        }
        return count;
    }
}
