package openxmlhelper;

import javax.xml.stream.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

public final class OpenXmlHelper {

    private OpenXmlHelper() {
    }

    // ---------------------------- Format detection ----------------------------

    public static boolean isDocx(File file) {
        if (file == null)
            return false;

        if (!file.isFile())
            return false;

        String name = file.getName().toLowerCase(Locale.ROOT);
        if (!name.endsWith(".docx"))
            return false;

        try (ZipFile zip = new ZipFile(file)) {
            return zip.getEntry("word/document.xml") != null
                    && zip.getEntry("[Content_Types].xml") != null;
        } catch (IOException ex) {
            return false;
        }
    }

    public static boolean isOdt(File file) {
        if (file == null)
            return false;

        if (!file.isFile())
            return false;

        String name = file.getName().toLowerCase(Locale.ROOT);
        if (!name.endsWith(".odt"))
            return false;

        try (ZipFile zip = new ZipFile(file)) {

            // Required ODT content
            ZipEntry content = zip.getEntry("content.xml");
            if (content == null)
                return false;

            // Optional mimetype verification (the best effort)
            ZipEntry mimetype = zip.getEntry("mimetype");
            if (mimetype != null) {
                try (InputStream s = zip.getInputStream(mimetype);
                     Reader r = new InputStreamReader(s, StandardCharsets.US_ASCII);
                     BufferedReader br = new BufferedReader(r)) {

                    String mt = Utils.readAll(br).trim();
                    if (!"application/vnd.oasis.opendocument.text".equals(mt))
                        return false;
                }
            }

            return true;
        } catch (IOException ex) {
            return false;
        }
    }

    // ---------------------------- DOCX extraction ----------------------------

    public static String extractDocxAllText(
            String docxPath,
            boolean includePartHeadings,
            boolean normalizeNewlines
    ) throws IOException, XMLStreamException {

        try (ZipFile zip = new ZipFile(docxPath)) {
            XMLInputFactory factory = Utils.secureFactory();
            NumberingContext ctx = NumberingContext.load(zip, factory);

            List<String> parts = new ArrayList<>();
            parts.add("word/document.xml");
            parts.add("word/footnotes.xml");
            parts.add("word/endnotes.xml");
            parts.add("word/comments.xml");

            // headers
            List<String> headers = new ArrayList<String>();
            // footers
            List<String> footers = new ArrayList<String>();

            Enumeration<? extends ZipEntry> en = zip.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                String name = e.getName();
                String lower = name.toLowerCase(Locale.ROOT);

                if (lower.startsWith("word/header") && lower.endsWith(".xml")) {
                    headers.add(name);
                } else if (lower.startsWith("word/footer") && lower.endsWith(".xml")) {
                    footers.add(name);
                }
            }

            headers.sort(String.CASE_INSENSITIVE_ORDER);
            footers.sort(String.CASE_INSENSITIVE_ORDER);

            parts.addAll(headers);
            parts.addAll(footers);

            // Distinct (case-insensitive) but preserve first-seen order like C# Distinct+ToList
            List<String> distinctParts = Utils.distinctIgnoreCasePreserveOrder(parts);

            StringBuilder output = new StringBuilder(128 * 1024);

            for (String partName : distinctParts) {
                ZipEntry entry = zip.getEntry(partName);
                if (entry == null) continue;

                if (includePartHeadings) {
                    if (output.length() > 0 && !Utils.endsWithNewline(output))
                        output.append('\n');
                    output.append("=== ").append(partName).append(" ===").append('\n');
                }

                try (InputStream stream = zip.getInputStream(entry)) {
                    // Reset counters per part (same as C#)
                    ctx.resetCountersForPart();

                    extractWordprocessingMlText(stream, ctx, factory, output);

                    if (!Utils.endsWithNewline(output))
                        output.append('\n');
                }
            }

            if (normalizeNewlines) Utils.normalizeNewlinesToLf(output);
            return output.toString();
        }
    }

    //===============

    private static void extractWordprocessingMlText(InputStream xmlStream, NumberingContext ctx,
                                                    XMLInputFactory factory, StringBuilder sb)
            throws XMLStreamException {

        final String nsW = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";

        int partStart = sb.length();
        Deque<Utils.Row> rows = new ArrayDeque<>();
        int tableDepth = 0;

        boolean inParagraph = false;
        boolean paraPrefixEmitted = false;

        Integer paraNumId = null;
        Integer paraIlvl = null;
        String paraStyleId = null;


        XMLStreamReader r = factory.createXMLStreamReader(xmlStream);
        try {
            while (r.hasNext()) {
                int event = r.next();

                if (event == XMLStreamConstants.START_ELEMENT) {
                    String ns = r.getNamespaceURI();
                    if (!nsW.equals(ns))
                        continue;

                    String local = r.getLocalName();

                    if ("footnote".equals(local) || "endnote".equals(local)) {
                        if (shouldSkipNoteElement(r, nsW)) Utils.skipElement(r);
                        continue;
                    }
                    if ("tbl".equals(local)) {
                        tableDepth++;
                        continue;
                    }
                    if ("tr".equals(local) && tableDepth > 0) {
                        rows.push(new Utils.Row(sb.length()));
                        continue;
                    }
                    if ("tc".equals(local) && !rows.isEmpty()) {
                        rows.peek().beginCell(sb);
                        continue;
                    }

                    if ("p".equals(local)) {
                        inParagraph = true;
                        paraPrefixEmitted = false;
                        paraNumId = null;
                        paraIlvl = null;
                        paraStyleId = null;
                        continue;
                    }

                    if ("pStyle".equals(local)) {
                        if (inParagraph) {
                            String val = Utils.getAttr(r, nsW, "val");
                            if (val != null && !val.isEmpty())
                                paraStyleId = val;
                        }
                        continue;
                    }

                    if ("numId".equals(local)) {
                        if (inParagraph) {
                            String val = Utils.getAttr(r, nsW, "val");
                            Integer id = Utils.tryParseInt(val);
                            if (id != null)
                                paraNumId = id;
                        }
                        continue;
                    }

                    if ("ilvl".equals(local)) {
                        if (inParagraph) {
                            String val = Utils.getAttr(r, nsW, "val");
                            Integer lvl = Utils.tryParseInt(val);
                            if (lvl != null)
                                paraIlvl = lvl;
                        }
                        continue;
                    }

                    if ("t".equals(local)) {

                        paraPrefixEmitted = emitPrefixIfNeeded(ctx, inParagraph, paraPrefixEmitted,
                                paraNumId, paraIlvl, paraStyleId,
                                sb);

                        Utils.appendElementText(r, sb);
                        continue;
                    }

                    if ("tab".equals(local)) {

                        paraPrefixEmitted = emitPrefixIfNeeded(ctx, inParagraph, paraPrefixEmitted,
                                paraNumId, paraIlvl, paraStyleId,
                                sb);

                        sb.append('\t');
                        continue;
                    }

                    if ("br".equals(local) || "cr".equals(local)) {

                        paraPrefixEmitted = emitPrefixIfNeeded(ctx, inParagraph, paraPrefixEmitted,
                                paraNumId, paraIlvl, paraStyleId,
                                sb);

                        sb.append('\n');
                        continue;
                    }

                } else if (event == XMLStreamConstants.END_ELEMENT) {

                    String ns = r.getNamespaceURI();
                    if (!nsW.equals(ns))
                        continue;

                    String local = r.getLocalName();

                    if ("p".equals(local)) {
                        sb.append('\n');
                        inParagraph = false;
                        paraPrefixEmitted = false; // reset for safety
                        continue;
                    }

                    if ("tc".equals(local) && !rows.isEmpty()) {
                        rows.peek().endCell(sb);
                    } else if ("tr".equals(local) && !rows.isEmpty()) {
                        rows.pop().finish(sb);
                    } else if ("tbl".equals(local) && tableDepth > 0) {
                        if (sb.length() > partStart && !Utils.endsWithNewline(sb)) sb.append('\n');
                        tableDepth--;
                    }
                }
            }
        } finally {
            try {
                r.close();
            } catch (Exception ignore) {
            }
        }

    }

    // ---------------------------- Note skipping ----------------------------

    private static boolean shouldSkipNoteElement(XMLStreamReader r, String nsW) {
        String type = Utils.getAttr(r, nsW, "type");
        if (type != null) {
            String t = type.trim();
            if ("separator".equalsIgnoreCase(t) || "continuationSeparator".equalsIgnoreCase(t))
                return true;
        }

        String idStr = Utils.getAttr(r, nsW, "id");
        Integer id = Utils.tryParseInt(idStr);
        if (id != null) {
            return id <= 0;
        }

        return false;
    }

    /**
     * A proper port of EmitPrefixIfNeeded(), but returns updated paraPrefixEmitted flag.
     */
    private static boolean emitPrefixIfNeeded(
            NumberingContext ctx,
            boolean inParagraph,
            boolean paraPrefixEmitted,
            Integer paraNumId,
            Integer paraIlvl,
            String paraStyleId,
            StringBuilder sb
    ) {
        if (!inParagraph || paraPrefixEmitted) return paraPrefixEmitted;

        NumberingContext.ResolvedNum rn = ctx.resolveNum(paraNumId, paraIlvl, paraStyleId);
        if (rn.numId != null && rn.ilvl != null) {
            String prefix = ctx.nextPrefix(rn.numId, rn.ilvl);
            if (!prefix.isEmpty()) {
                sb.append(prefix);
                return true;
            }
        }
        return true; // Resolution attempted once per paragraph.
    }

}
