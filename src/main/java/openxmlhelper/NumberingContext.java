package openxmlhelper;

import javax.xml.stream.*;
import java.io.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

// -----------------------------------------------------------------------------
// Numbering support (DOCX lists: 1., 1.1, •, etc.) — Java 8 port of your C# logic
// -----------------------------------------------------------------------------

/**
 * DOCX list numbering resolver.
 *
 * <p>Currently optional and safe to ignore.
 * When not used, it produces no prefixes and does not affect text extraction.
 *
 * <p>Designed for future fidelity improvements (1., 1.1, •, etc.)
 * without impacting OpenCC conversion workflows.
 */
final class NumberingContext {

    // numId -> abstractNumId
    private final HashMap<Integer, Integer> numToAbstract = new HashMap<Integer, Integer>();

    // abstractNumId -> (ilvl -> LevelDef)
    private final HashMap<Integer, HashMap<Integer, LevelDef>> abstractLevels =
            new HashMap<Integer, HashMap<Integer, LevelDef>>();

    // styleId -> (numId, ilvl)
    private final HashMap<String, StyleNum> styleNum = new HashMap<String, StyleNum>();

    // numId -> counters[0..8]
    private final HashMap<Integer, int[]> counters = new HashMap<Integer, int[]>();

    private static final String NS_W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final ResolvedNum UNNUMBERED = new ResolvedNum(null, null);

    void resetCountersForPart() {
        counters.clear();
    }

    ResolvedNum resolveNum(Integer directNumId, Integer directIlvl, String styleId) {
        if (directNumId != null) {
            return new ResolvedNum(directNumId, directIlvl != null ? directIlvl : 0);
        }
        if (styleId != null && !styleId.isEmpty()) {
            StyleNum s = styleNum.get(styleId);
            if (s != null) {
                return new ResolvedNum(s.numId, s.ilvl);
            }
        }
        return UNNUMBERED;
    }

    String nextPrefix(int numId, int ilvl) {
        // clamp ilvl to 0..8
        if (ilvl < 0) ilvl = 0;
        if (ilvl > 8) ilvl = 8;

        Integer absId = numToAbstract.get(numId);
        if (absId == null) return "";

        HashMap<Integer, LevelDef> lvls = abstractLevels.get(absId);
        if (lvls == null) return "";

        LevelDef def = lvls.get(ilvl);
        if (def == null) return "";

        int[] arr = counters.computeIfAbsent(numId, k -> new int[9]);

        // increment this level, reset deeper levels
        arr[ilvl]++;
        for (int d = ilvl + 1; d < arr.length; d++) arr[d] = 0;

        // bullets
        if (Utils.equalsIgnoreCase(def.numFmt, "bullet")) {
            String bullet = resolveBulletGlyph(def.lvlText, def.fontHint);
            return bullet + " ";
        }

        String lvlText = (def.lvlText == null || def.lvlText.isEmpty()) ? "%1." : def.lvlText;

        // Substitute the nine possible tokens without a regex or temporary strings.
        StringBuilder sb = new StringBuilder(lvlText.length() + 8);
        for (int i = 0; i < lvlText.length(); i++) {
            char c = lvlText.charAt(i);
            if (c == '%' && i + 1 < lvlText.length()) {
                int k = lvlText.charAt(i + 1) - '1';
                if (k >= 0 && k < 9) {
                    LevelDef ref = lvls.get(k);
                    sb.append(formatCounter(Math.max(1, arr[k]), ref == null ? "decimal" : ref.numFmt));
                    i++;
                    continue;
                }
            }
            sb.append(c == '\t' || c == '\u00A0' ? ' ' : c);
        }
        if (!sb.isEmpty() && !Character.isWhitespace(sb.charAt(sb.length() - 1))) sb.append(' ');
        return sb.toString();
    }

    static NumberingContext load(ZipFile zip, XMLInputFactory factory) throws IOException, XMLStreamException {
        NumberingContext ctx = new NumberingContext();
        ctx.loadNumbering(zip, factory);
        ctx.loadStyles(zip, factory);
        return ctx;
    }

    // ------------------------------ numbering.xml ------------------------------

    private void loadNumbering(ZipFile zip, XMLInputFactory factory) throws IOException, XMLStreamException {
        ZipEntry entry = zip.getEntry("word/numbering.xml");
        if (entry == null) return;

        try (InputStream stream = zip.getInputStream(entry)) {
            XMLStreamReader r = factory.createXMLStreamReader(stream);

            Integer currentAbstractId = null;
            Integer currentLevel = null;

            try {
                while (r.hasNext()) {
                    int ev = r.next();

                    if (ev == XMLStreamConstants.START_ELEMENT) {
                        if (!NS_W.equals(r.getNamespaceURI())) continue;

                        String local = r.getLocalName();

                        if ("num".equals(local)) {
                            Integer numId = Utils.tryParseInt(Utils.getAttrAny(r, NS_W, "numId"));
                            if (numId != null) {
                                // Read inside <w:num> ... </w:num> to find <w:abstractNumId w:val="X"/>
                                int depth = 1;
                                while (depth > 0 && r.hasNext()) {
                                    int ev2 = r.next();
                                    if (ev2 == XMLStreamConstants.START_ELEMENT) {
                                        if (NS_W.equals(r.getNamespaceURI()) && "abstractNumId".equals(r.getLocalName())) {
                                            Integer absId = Utils.tryParseInt(Utils.getAttrAny(r, NS_W, "val"));
                                            if (absId != null) {
                                                numToAbstract.put(numId, absId);
                                            }
                                        }
                                        depth++;
                                    } else if (ev2 == XMLStreamConstants.END_ELEMENT) {
                                        depth--;
                                    }
                                }
                            }
                            continue;
                        }

                        if ("abstractNum".equals(local)) {
                            Integer absId = Utils.tryParseInt(Utils.getAttrAny(r, NS_W, "abstractNumId"));
                            if (absId != null) {
                                currentAbstractId = absId;
                                if (!abstractLevels.containsKey(absId)) {
                                    abstractLevels.put(absId, new HashMap<>());
                                }
                            }
                            continue;
                        }

                        if ("lvl".equals(local)) {
                            if (currentAbstractId != null) {
                                Integer ilvl = Utils.tryParseInt(Utils.getAttrAny(r, NS_W, "ilvl"));
                                if (ilvl != null) {
                                    currentLevel = ilvl;
                                    HashMap<Integer, LevelDef> map = abstractLevels.get(currentAbstractId);
                                    if (map != null && !map.containsKey(ilvl)) {
                                        map.put(ilvl, new LevelDef());
                                    }
                                }
                            }
                            continue;
                        }

                        if ("numFmt".equals(local)) {
                            if (currentAbstractId != null && currentLevel != null) {
                                String val = Utils.getAttrAny(r, NS_W, "val");
                                if (val == null) val = "";
                                HashMap<Integer, LevelDef> map = abstractLevels.get(currentAbstractId);
                                if (map != null) map.get(currentLevel).numFmt = val;
                            }
                            continue;
                        }

                        if ("lvlText".equals(local)) {
                            if (currentAbstractId != null && currentLevel != null) {
                                String val = Utils.getAttrAny(r, NS_W, "val");
                                if (val == null) val = "";
                                HashMap<Integer, LevelDef> map = abstractLevels.get(currentAbstractId);
                                if (map != null) map.get(currentLevel).lvlText = val;
                            }
                        }

                        if ("rFonts".equals(local)) {
                            if (currentAbstractId != null && currentLevel != null) {
                                String ascii = Utils.getAttrAny(r, NS_W, "ascii");
                                String hansi = Utils.getAttrAny(r, NS_W, "hAnsi");
                                String hint = (ascii != null && !ascii.isEmpty()) ? ascii : hansi;

                                if (hint != null && !hint.isEmpty()) {
                                    HashMap<Integer, LevelDef> map = abstractLevels.get(currentAbstractId);
                                    if (map != null) map.get(currentLevel).fontHint = hint;
                                }
                            }
                        }
                    } else if (ev == XMLStreamConstants.END_ELEMENT) {
                        if (!NS_W.equals(r.getNamespaceURI())) continue;

                        String local = r.getLocalName();
                        if ("abstractNum".equals(local)) {
                            currentAbstractId = null;
                            currentLevel = null;
                        } else if ("lvl".equals(local)) {
                            currentLevel = null;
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
    }

    // ------------------------------- styles.xml -------------------------------

    private void loadStyles(ZipFile zip, XMLInputFactory factory) throws IOException, XMLStreamException {
        ZipEntry entry = zip.getEntry("word/styles.xml");
        if (entry == null) return;

        try (InputStream stream = zip.getInputStream(entry)) {
            XMLStreamReader r = factory.createXMLStreamReader(stream);

            String currentStyleId = null;
            Integer styleNumId = null;
            Integer styleIlvl = null;

            try {
                while (r.hasNext()) {
                    int ev = r.next();

                    if (ev == XMLStreamConstants.START_ELEMENT) {
                        if (!NS_W.equals(r.getNamespaceURI())) continue;

                        String local = r.getLocalName();

                        if ("style".equals(local)) {
                            currentStyleId = Utils.getAttrAny(r, NS_W, "styleId");
                            styleNumId = null;
                            styleIlvl = null;
                            continue;
                        }

                        if ("numId".equals(local)) {
                            if (currentStyleId != null) {
                                styleNumId = Utils.tryParseInt(Utils.getAttrAny(r, NS_W, "val"));
                            }
                            continue;
                        }

                        if ("ilvl".equals(local)) {
                            if (currentStyleId != null) {
                                styleIlvl = Utils.tryParseInt(Utils.getAttrAny(r, NS_W, "val"));
                            }
                        }
                    } else if (ev == XMLStreamConstants.END_ELEMENT) {
                        if (!NS_W.equals(r.getNamespaceURI())) continue;

                        if ("style".equals(r.getLocalName())) {
                            if (currentStyleId != null && !currentStyleId.isEmpty()
                                    && styleNumId != null && styleIlvl != null) {
                                styleNum.put(currentStyleId, new StyleNum(styleNumId, styleIlvl));
                            }
                            currentStyleId = null;
                            styleNumId = null;
                            styleIlvl = null;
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
    }

    static final class ResolvedNum {
        final Integer numId;
        final Integer ilvl;

        ResolvedNum(Integer numId, Integer ilvl) {
            this.numId = numId;
            this.ilvl = ilvl;
        }

        boolean isValid() {
            return numId != null && ilvl != null;
        }
    }

    // ------------------------------- helpers --------------------------------

    private static String formatCounter(int v, String numFmt) {
        if (v <= 0) v = 1;

        switch (numFmt == null ? "" : numFmt.trim()) {
            case "lowerLetter":
                return toLetters(v, false);
            case "upperLetter":
                return toLetters(v, true);
            case "lowerRoman":
                return toRoman(v).toLowerCase(Locale.ROOT);
            case "upperRoman":
                return toRoman(v);
            case "decimalZero":
                return v < 10 ? "0" + v : Integer.toString(v);
            default:
                return Integer.toString(v);
        }
    }

    private static String toLetters(int v, boolean upper) {
        StringBuilder sb = new StringBuilder();
        while (v > 0) {
            v--;
            char c = (char) ('a' + (v % 26));
            sb.insert(0, c);
            v /= 26;
        }
        String s = sb.toString();
        return upper ? s.toUpperCase(Locale.ROOT) : s;
    }

    private static String toRoman(int v) {
        if (v <= 0) return "I";
        int[] nums = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
        String[] strs = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};

        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < nums.length; i++) {
            while (v >= nums[i]) {
                sb.append(strs[i]);
                v -= nums[i];
            }
        }
        return sb.toString();
    }

    // ------------------------------- models ---------------------------------

    private static final class StyleNum {
        final int numId;
        final int ilvl;

        StyleNum(int numId, int ilvl) {
            this.numId = numId;
            this.ilvl = ilvl;
        }
    }

    private static final class LevelDef {
        String numFmt = "";
        String lvlText = "";
        String fontHint = null;
    }

    private static String resolveBulletGlyph(String lvlText, String fontHint) {
        String t = (lvlText == null ? "" : lvlText)
                .replace("\t", "")
                .replace("\u00A0", " ")
                .trim();

        if (t.isEmpty()) return "•";

        char ch = t.charAt(0);
        String font = fontHint == null ? "" : fontHint.trim();

        if (isGoodUnicodeGlyph(ch)) return String.valueOf(ch);

        if (font.equalsIgnoreCase("Symbol")) {
            return "•";
        }

        if (font.toLowerCase(Locale.ROOT).startsWith("wingdings")) {
            switch (ch) {
                case '':
                    return "✓";
                case '':
                    return "➤";
                case '':
                    return "▪";
                case 'n':
                    return "■";
                case 'u':
                    return "◆";
                case 'v':
                    return "◇";
                default:
                    return "•";
            }
        }

        if (font.equalsIgnoreCase("Courier New")) {
            return ch == 'o' ? "○" : "•";
        }

        return "•";
    }

    private static boolean isGoodUnicodeGlyph(char c) {
        return "•●○■▪◆◇✓✔➤➔➢".indexOf(c) >= 0;
    }
}
