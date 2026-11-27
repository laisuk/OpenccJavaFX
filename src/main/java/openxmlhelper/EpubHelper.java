package openxmlhelper;

import java.io.*;
import javax.xml.stream.*;
import java.net.URI;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.parser.Parser;
import org.jsoup.select.NodeTraversor;
import org.jsoup.select.NodeFilter;

public final class EpubHelper {

    private EpubHelper() {
    }

    // ---------------------------- Format detection ----------------------------

    public static boolean isEpub(File file) {
        if (file == null) return false;
        if (!file.exists() || !file.isFile()) return false;

        String name = file.getName();
        if (!endsWithIgnoreCase(name, ".epub")) return false;

        try (ZipFile zip = new ZipFile(file)) {
            return zip.getEntry("META-INF/container.xml") != null;
        } catch (IOException | SecurityException ex) {
            return false;
        }
    }

    /**
     * Extracts text in EPUB spine order. Well-formed XHTML is streamed using
     * StAX; malformed HTML is reparsed using Jsoup. No external XML resources
     * are resolved. Paragraphs are separated by at most two LF characters.
     *
     * @param epubPath            path to the EPUB archive
     * @param includePartHeadings include ZIP entry names as headings
     * @param normalizeNewlines   normalize CR/CRLF in headings as well as text
     * @param skipNavDocuments    omit manifest items marked as navigation
     * @return extracted plain text
     * @throws UncheckedIOException if an archive entry cannot be read
     */
    public static String extractEpubAllText(String epubPath,
                                            boolean includePartHeadings, boolean normalizeNewlines,
                                            boolean skipNavDocuments) {
        try (ZipFile zip = new ZipFile(epubPath)) {
            String opfPath = findOpfPath(zip);
            if (opfPath == null) {
                throw new IllegalStateException("container.xml has no OPF rootfile");
            }
            String opfDir = getDir(opfPath);
            OpfData opf = loadOpf(zip, opfPath);
            XMLInputFactory factory = newXmlFactory();
            StringBuilder out = new StringBuilder(32 * 1024);
            for (String idref : opf.spine) {
                ManifestItem item = opf.manifest.get(idref);
                if (item == null || !looksLikeHtml(item.mediaType, item.href)
                        || (skipNavDocuments && item.isNav)) continue;
                String name = combineZipPath(opfDir, item.href);
                if (name == null) continue;
                ZipEntry entry = zip.getEntry(name);
                if (entry == null) continue;
                if (includePartHeadings) {
                    if (out.length() > 0) newline(out, 1);
                    String heading = "=== " + name + " ===";
                    if (normalizeNewlines) heading = heading.replace("\r\n", "\n").replace('\r', '\n');
                    for (int i = 0; i < heading.length(); i++) {
                        char c = heading.charAt(i);
                        if (c == '\n') appendLf(out);
                        else out.append(c);
                    }
                    appendLf(out);
                }
                int start = out.length();
                TextAccumulator text = new TextAccumulator(out, start);
                try (InputStream in = zip.getInputStream(entry)) {
                    extractStreaming(in, factory, text);
                } catch (XMLStreamException ex) {
                    // Reopen the entry: the streaming parser may have consumed it.
                    out.setLength(start);
                    try (InputStream in = zip.getInputStream(entry)) {
                        extractWithJsoup(in, text);
                    }
                }
                newline(out, 2);
            }
            return out.toString();
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to extract EPUB: " + epubPath, ex);
        }
    }

    private static XMLInputFactory newXmlFactory() {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, true);
        factory.setXMLResolver((publicId, systemId, baseUri, namespace) -> {
            throw new XMLStreamException("External XML resources are disabled");
        });
        return factory;
    }

    // ---------------------------- container.xml ----------------------------

    private static String findOpfPath(ZipFile zip) throws IOException {
        ZipEntry entry = zip.getEntry("META-INF/container.xml");
        if (entry == null) return null;

        try (InputStream in = zip.getInputStream(entry)) {
            Document doc = Jsoup.parse(in, null, "", Parser.xmlParser());

            // EPUB container.xml: <rootfile full-path="..."/>
            for (Element rf : elementsByLocalName(doc, "rootfile")) {
                String full = rf.attr("full-path");
                if (full.trim().isEmpty()) {
                    full = rf.attr("fullpath"); // fallback seen in some broken files
                }
                if (!full.trim().isEmpty()) {
                    return full.trim();
                }
            }
            return null;
        }
    }
    // ---------------------------- OPF parsing ----------------------------

    private static final class ManifestItem {
        String href = "";
        String mediaType = "";
        boolean isNav;
    }

    private static final class OpfData {
        final Map<String, ManifestItem> manifest;
        final List<String> spine;

        OpfData(Map<String, ManifestItem> manifest, List<String> spine) {
            this.manifest = manifest;
            this.spine = spine;
        }
    }

    private static OpfData loadOpf(ZipFile zip, String opfPath) throws IOException {
        ZipEntry entry = zip.getEntry(opfPath);
        if (entry == null) throw new IllegalStateException("OPF not found: " + opfPath);

        Map<String, ManifestItem> manifest = new HashMap<>(1024);
        List<String> spine = new ArrayList<>(256);

        try (InputStream in = zip.getInputStream(entry)) {
            Document doc = Jsoup.parse(in, null, "", Parser.xmlParser());

            // manifest: <item id="x" href="y" media-type="..." properties="nav"/>
            for (Element it : elementsByLocalName(doc, "item")) {
                String id = it.attr("id");
                String href = it.attr("href");
                if (!notBlank(id) || !notBlank(href)) continue;

                ManifestItem mi = new ManifestItem();
                mi.href = href;
                mi.mediaType = it.attr("media-type");

                String props = it.attr("properties");
                mi.isNav = containsTokenIgnoreCase(props, "nav");

                manifest.put(id.trim(), mi);
            }

            // spine: <itemref idref="..."/>
            for (Element ir : elementsByLocalName(doc, "itemref")) {
                String idref = ir.attr("idref");
                if (notBlank(idref)) spine.add(idref.trim());
            }
        }

        return new OpfData(manifest, spine);
    }

    private static List<Element> elementsByLocalName(Document doc, String name) {
        List<Element> result = new ArrayList<>();
        for (Element element : doc.getAllElements()) {
            String tag = element.tagName();
            if (tag.equals(name) || tag.endsWith(":" + name)) result.add(element);
        }
        return result;
    }

    private static boolean containsTokenIgnoreCase(String spaceSeparated, String token) {
        if (spaceSeparated == null) return false;
        String s = spaceSeparated.trim();
        if (s.isEmpty()) return false;
        String[] parts = s.split("\\s+");
        for (String p : parts) {
            if (p.equalsIgnoreCase(token)) return true;
        }
        return false;
    }

    private static boolean looksLikeHtml(String mediaType, String href) {
        if (mediaType == null) mediaType = "";
        if (href == null) href = "";

        if (mediaType.isEmpty()) {
            return endsWithIgnoreCase(href, ".xhtml")
                    || endsWithIgnoreCase(href, ".html")
                    || endsWithIgnoreCase(href, ".htm");
        }

        if ("application/xhtml+xml".equalsIgnoreCase(mediaType)) return true;
        if ("text/html".equalsIgnoreCase(mediaType)) return true;

        // Java 8: no String.containsIgnoreCase, so lower-case it
        if (mediaType.toLowerCase(Locale.ROOT).contains("html")) return true;

        return endsWithIgnoreCase(href, ".xhtml")
                || endsWithIgnoreCase(href, ".html")
                || endsWithIgnoreCase(href, ".htm");
    }

    // ---------------------------- XHTML -> plain text ----------------------------

    /**
     * Streams XHTML body content without constructing a DOM.
     */
    private static void extractStreaming(InputStream in, XMLInputFactory factory,
                                         TextAccumulator text) throws XMLStreamException {
        XMLStreamReader reader = factory.createXMLStreamReader(in);
        int depth = 0, bodyDepth = -1, skipDepth = -1;
        boolean foundBody = false;
        try {
            while (reader.hasNext()) {
                switch (reader.next()) {
                    case XMLStreamConstants.START_ELEMENT -> {
                        depth++;
                        String name = reader.getLocalName().toLowerCase(Locale.ROOT);
                        if (skipDepth >= 0) continue;
                        if (bodyDepth < 0) {
                            if (isExcluded(name)) skipDepth = depth;
                            else if ("body".equals(name)) {
                                bodyDepth = depth;
                                foundBody = true;
                            }
                            continue;
                        }
                        if (isExcluded(name)) skipDepth = depth;
                        else if (isBlockElement(name)) text.paragraph();
                        else if ("br".equals(name)) text.line();
                    }
                    case XMLStreamConstants.END_ELEMENT -> {
                        if (skipDepth >= 0) {
                            if (depth == skipDepth) skipDepth = -1;
                        } else if (depth == bodyDepth) {
                            bodyDepth = -1;
                        } else if (bodyDepth >= 0 && isBlockElement(
                                reader.getLocalName().toLowerCase(Locale.ROOT))) {
                            text.paragraph();
                        }
                        depth--;
                    }
                    case XMLStreamConstants.CHARACTERS, XMLStreamConstants.CDATA,
                         XMLStreamConstants.SPACE -> {
                        if (bodyDepth >= 0 && skipDepth < 0) {
                            char[] chars = reader.getTextCharacters();
                            int end = reader.getTextStart() + reader.getTextLength();
                            for (int i = reader.getTextStart(); i < end; i++) text.append(chars[i]);
                        }
                    }
                    case XMLStreamConstants.ENTITY_REFERENCE -> throw new XMLStreamException("Unresolved entity");
                    default -> {
                    }
                }
            }
            if (!foundBody) throw new XMLStreamException("No XHTML body");
        } finally {
            reader.close();
        }
    }

    /**
     * Tolerant fallback for HTML fragments, named entities and broken XHTML.
     */
    private static void extractWithJsoup(InputStream in, TextAccumulator text) throws IOException {
        Document doc = Jsoup.parse(in, null, "");
        NodeTraversor.filter(new NodeFilter() {
            @Override
            public FilterResult head(Node node, int depth) {
                if (node instanceof Element element) {
                    String name = element.tagName();
                    if (isExcluded(name)) return FilterResult.SKIP_ENTIRELY;
                    if (isBlockElement(name)) text.paragraph();
                    else if ("br".equals(name)) text.line();
                } else if (node instanceof TextNode nodeText) {
                    String value = nodeText.getWholeText();
                    for (int i = 0; i < value.length(); i++) text.append(value.charAt(i));
                }
                return FilterResult.CONTINUE;
            }

            @Override
            public FilterResult tail(Node node, int depth) {
                if (node instanceof Element element && isBlockElement(element.tagName())) {
                    text.paragraph();
                }
                return FilterResult.CONTINUE;
            }
        }, doc.body());
    }

    private static boolean isExcluded(String name) {
        return switch (name) {
            case "script", "style", "head", "svg", "math", "noscript" -> true;
            default -> false;
        };
    }

    private static boolean isBlockElement(String name) {
        return switch (name) {
            case "p", "div", "section", "article", "blockquote", "li",
                 "h1", "h2", "h3", "h4", "h5", "h6", "hr" -> true;
            default -> false;
        };
    }

    /**
     * Writes normalized text directly to the book buffer, bounded by chapter start.
     */
    private static final class TextAccumulator {
        private final StringBuilder out;
        private final int start;

        TextAccumulator(StringBuilder out, int start) {
            this.out = out;
            this.start = start;
        }

        void append(char c) {
            if (c == '\u00AD') return;
            if (c == '\u00A0' || Character.isWhitespace(c)) {
                if (out.length() == start) return;
                char last = out.charAt(out.length() - 1);
                if (last != ' ' && last != '\n') out.append(' ');
            } else {
                out.append(c);
            }
        }

        void line() {
            appendLf(out);
        }

        void paragraph() {
            while (out.length() > start && out.charAt(out.length() - 1) == ' ') {
                out.setLength(out.length() - 1);
            }
            if (out.length() > start) newline(out, 2);
        }
    }

    private static void appendLf(StringBuilder out) {
        int n = out.length();
        if (n < 2 || out.charAt(n - 1) != '\n' || out.charAt(n - 2) != '\n') {
            out.append('\n');
        }
    }

    private static void newline(StringBuilder out, int count) {
        int n = out.length(), existing = 0;
        while (existing < count && n > existing && out.charAt(n - existing - 1) == '\n') existing++;
        while (existing++ < count) out.append('\n');
    }

    // ---------------------------- Paths / normalize ----------------------------

    private static String getDir(String path) {
        int idx = path.lastIndexOf('/');
        return idx < 0 ? "" : path.substring(0, idx + 1);
    }

    private static String combineZipPath(String dir, String href) {
        if (href == null) return null;
        String path = href.replace('\\', '/');
        try {
            URI uri = URI.create(path.replace(" ", "%20"));
            if (uri.isAbsolute() || uri.getRawAuthority() != null) return null;
            path = uri.getPath();
            if (path == null || path.isEmpty()) return null;
        } catch (IllegalArgumentException ex) {
            // Retain compatibility with malformed literal ZIP paths.
        }
        String raw = path.startsWith("/") ? path : (dir == null ? "" : dir) + path;

        String[] parts = raw.split("/");
        List<String> stack = new ArrayList<>(parts.length);

        for (String p : parts) {
            if (p == null || p.isEmpty()) continue;
            if (".".equals(p)) continue;
            if ("..".equals(p)) {
                if (stack.isEmpty()) return null;
                stack.remove(stack.size() - 1);
                continue;
            }
            stack.add(p);
        }

        // Keep forward slashes for zip entry names
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < stack.size(); i++) {
            if (i > 0) sb.append('/');
            sb.append(stack.get(i));
        }
        return sb.toString();
    }

    // ---------------------------- misc ----------------------------

    private static boolean endsWithIgnoreCase(String s, String suffix) {
        if (s == null || suffix == null) return false;
        if (s.length() < suffix.length()) return false;
        return s.regionMatches(true, s.length() - suffix.length(), suffix, 0, suffix.length());
    }

    private static boolean notBlank(String s) {
        return s != null && !s.trim().isEmpty();
    }

}
