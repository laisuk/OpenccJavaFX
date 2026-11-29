package openccjava;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Minimal, schema-specific JSON reader for {@link DictionaryMaxlength} snapshots.
 *
 * <p><strong>Supported schema</strong> (top-level object of named dictionary entries):</p>
 * <pre>{@code
 * {
 *   "st_characters": [ { "汉": "漢", ... }, 2, 1 ],
 *   "st_phrases":    [ { "后台": "後台", ... }, 16, 2 ],
 *   ...
 * }
 * }</pre>
 *
 * <p>Each value is typically an array of three elements:</p>
 * <ol>
 *   <li>a JSON object {@code {string -> string}} for the mapping</li>
 *   <li>a non-negative integer {@code maxLength}</li>
 *   <li>a non-negative integer {@code minLength}</li>
 * </ol>
 *
 * <p>For backward compatibility, older two-element arrays
 * ({@code [ map, maxLength ]}) are also accepted. In that case, {@code minLength}
 * defaults to {@code 1} for non-empty dictionaries and {@code 0} for empty ones.</p>
 *
 * <p><strong>Parser capabilities & limits</strong>:</p>
 * <ul>
 *   <li>Understands objects {@code { ... }}, arrays {@code [ ... ]} (only in the top-level values),
 *       strings (with escapes), and non-negative integers.</li>
 *   <li>Supports the standard string escapes: {@code \" \\ \/ \b \f \n \r \t \\uXXXX}.</li>
 *   <li>Does <em>not</em> support booleans, {@code null}, floating-point numbers, comments, or
 *       arbitrary nested arrays/objects outside the specified shape.</li>
 * </ul>
 *
 * <p>Input is consumed through a fixed-size character window. Only string tokens
 * that cross a window boundary or contain escapes need scratch space, which is
 * reused and grows with the largest such token.</p>
 *
 * <p>Malformed input throws {@link IllegalArgumentException} with an absolute
 * UTF-16 offset and context available in the current window.</p>
 *
 * <p><strong>Thread-safety</strong>:
 * instances are not shared; all state is confined to a single parse call.</p>
 *
 * <p>Intended use: load a snapshot produced by Jackson (or your serializer)
 * <em>without</em> bringing Jackson as a dependency.</p>
 */
final class MiniDictJson {
    private static final int BUFFER_SIZE = 8192;
    // Limit each advisory count to a 131,072-bucket initial table at load factor 0.75.
    private static final int MAX_HINT_ENTRIES = 98304;
    private final Reader reader;
    private final Map<String, Integer> capacities;
    private final char[] buffer = new char[BUFFER_SIZE];
    private char[] scratch;
    private int scratchLength;
    private long offset;
    private int cursor;
    private int limit;
    private boolean exhausted;

    /**
     * Creates a parser over a reader owned by the calling factory.
     */
    private MiniDictJson(Reader reader, Map<String, Integer> capacities) {
        this.reader = reader;
        this.capacities = capacities;
    }

    /**
     * Parses a JSON snapshot from a filesystem {@link Path}.
     *
     * @param path path to a UTF-8 JSON file
     * @return a map from top-level key to {@link DictionaryMaxlength.DictEntry}
     * @throws IOException              if an I/O error occurs while reading the file
     * @throws IllegalArgumentException if the JSON is malformed or violates the expected schema
     */
    static Map<String, DictionaryMaxlength.DictEntry> parseToMap(Path path) throws IOException {
        return parseToMap(Files.newInputStream(path));
    }

    /**
     * Parses a JSON snapshot from an {@link InputStream}.
     *
     * <p>UTF-8 is decoded as the parser consumes the input. The parser copies each
     * completed string out of the input window or scratch array. Closing the reader
     * closes the supplied stream, including when reading or parsing fails.</p>
     *
     * @param in input stream containing UTF-8 JSON
     * @return a map from top-level key to {@link DictionaryMaxlength.DictEntry}
     * @throws IOException              if an I/O error occurs while reading the stream
     * @throws IllegalArgumentException if the JSON is malformed or violates the expected schema
     */
    static Map<String, DictionaryMaxlength.DictEntry> parseToMap(InputStream in) throws IOException {
        try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return new MiniDictJson(r, null).parse();
        }
    }

    /**
     * Parses the built-in classpath snapshot with optional build-time entry counts.
     * All caller-supplied snapshots use the ordinary parse overloads.
     */
    static Map<String, DictionaryMaxlength.DictEntry> parseBundled(InputStream in) throws IOException {
        try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return new MiniDictJson(r, bundledCapacities(in)).parse();
        }
    }

    /** Uses advisory metadata when present and consistent with the available size. */
    private static Map<String, Integer> bundledCapacities(InputStream dictionary) {
        try (InputStream metadata = MiniDictJson.class.getResourceAsStream("/dicts/dictionary_maxlength.counts")) {
            if (metadata == null) return null;
            DataInputStream counts = new DataInputStream(metadata);
            int expected = counts.readInt();
            int available = dictionary.available();
            // Some embedded readers (including Wasm GC) do not report a resource length.
            if (expected <= 0 || (available != 0 && available != expected)) return null;
            int slots = counts.readUnsignedShort();
            if (slots > 256) return null;
            Map<String, Integer> result = new HashMap<>();
            for (int i = 0; i < slots; i++) {
                String name = counts.readUTF();
                int count = Math.min(counts.readInt(), MAX_HINT_ENTRIES);
                // Convert an expected distinct-entry count for the default load factor of 0.75.
                if (count > 0) result.put(name, (count * 4 + 2) / 3);
            }
            return result;
        } catch (IOException ex) {
            return null;
        }
    }

    /**
     * Parses a JSON snapshot from a {@link String}.
     *
     * <p>No leading Unicode BOM is accepted, consistently with the file and stream
     * overloads. Dictionary insertion order and duplicate-key last-wins semantics
     * are preserved.</p>
     *
     * @param json complete JSON document
     * @return a map from top-level key to {@link DictionaryMaxlength.DictEntry}
     * @throws IllegalArgumentException if the JSON is malformed or violates the expected schema
     */
    static Map<String, DictionaryMaxlength.DictEntry> parseToMap(String json) {
        try (Reader r = new StringReader(json)) {
            return new MiniDictJson(r, null).parse();
        } catch (IOException impossible) {
            throw new AssertionError(impossible);
        }
    }

    /**
     * Parses the top-level object and checks that only whitespace follows it.
     */
    private Map<String, DictionaryMaxlength.DictEntry> parse() throws IOException {
        skipWs();
        expect('{');

        Map<String, DictionaryMaxlength.DictEntry> out = new LinkedHashMap<>();

        skipWs();
        if (!peek('}')) {
            while (true) {
                skipWs();
                String key = readString();
                skipWs();
                expect(':');
                skipWs();
                out.put(key, readDictEntryArray(key));
                skipWs();
                if (peek(',')) {
                    cursor++;
                    continue;
                }
                if (peek('}')) break;
                throw err("Expected ',' or '}' after top-level entry");
            }
        }
        cursor++;
        skipWs();
        if (hasChar()) throw err("Trailing data");
        return out;
    }

    // ---- Core readers -------------------------------------------------------

    /**
     * Reads an array of the form {@code [ {string->string}, maxLength ]} or
     * {@code [ {string->string}, maxLength, minLength ]}.
     *
     * @param slot the top-level dictionary name
     * @return a {@link DictionaryMaxlength.DictEntry} constructed from the array contents
     * @throws IOException              if reading from the input fails
     * @throws IllegalArgumentException if the array does not match the expected shape
     */
    private DictionaryMaxlength.DictEntry readDictEntryArray(String slot) throws IOException {
        expect('[');
        skipWs();

        Map<String, String> map = readStringMap(slot);
        skipWs();
        expect(',');
        skipWs();

        int maxLen = readInt();
        skipWs();

        final int minLen;
        if (peek(']')) {
            minLen = map.isEmpty() ? 0 : 1;
        } else {
            expect(',');
            skipWs();
            minLen = readInt();
        }
        skipWs();
        expect(']');

        if (maxLen < 0) throw err("maxLength must be >= 0");
        if (minLen < 0) throw err("minLength must be >= 0");
        if (maxLen > 0 && minLen > maxLen) throw err("minLength cannot exceed maxLength");

        return new DictionaryMaxlength.DictEntry(map, maxLen, minLen);
    }

    /**
     * Reads a JSON object of the form {@code { "k":"v", ... }} where both keys
     * and values are strings. Supports standard string escapes and Unicode escapes.
     *
     * @param slot the top-level dictionary name
     * @return a {@code Map<String,String>} with insertion order preserved
     * @throws IOException              if reading from the input fails
     * @throws IllegalArgumentException if the object is malformed
     */
    private Map<String, String> readStringMap(String slot) throws IOException {
        expect('{');
        skipWs();
        if (peek('}')) {
            cursor++;
            return new LinkedHashMap<>();
        }
        int capacity = capacities == null ? 0 : capacities.getOrDefault(slot, 0);
        Map<String, String> m = capacity == 0 ? new LinkedHashMap<>() : new LinkedHashMap<>(capacity);

        while (true) {
            String k = readString();
            skipWs();
            expect(':');
            skipWs();
            String v = readString();
            m.put(k, v);

            skipWs();
            if (peek(',')) {
                cursor++;
                skipWs();
                continue;
            }
            if (peek('}')) {
                cursor++;
                break;
            }
            throw err("Expected ',' or '}' in object");
        }
        return m;
    }


    /**
     * Reads a string and advances past its closing quote. An unescaped token
     * ending in the current window is copied directly into the result string.
     * Otherwise, contiguous runs and decoded escapes go into reusable scratch
     * storage. Literal and escaped UTF-16 code units are preserved without
     * validating surrogate pairing or normalizing Unicode.
     *
     * @return the decoded token, independent of the input and scratch arrays
     * @throws IOException              if reading from the input fails
     * @throws IllegalArgumentException if the string is malformed
     */
    private String readString() throws IOException {
        expect('"');
        scratchLength = 0;
        while (hasChar()) {
            int start = cursor;
            while (cursor < limit) {
                char c = buffer[cursor++];
                if (c == '"') {
                    int length = cursor - start - 1;
                    if (scratchLength == 0) return new String(buffer, start, length);
                    appendRun(start, length);
                    return new String(scratch, 0, scratchLength);
                }
                if (c < 0x20) throw err("Unescaped control character");
                if (c == '\\') {
                    appendRun(start, cursor - start - 1);
                    char decoded = readEscape();
                    ensureScratch(1);
                    scratch[scratchLength++] = decoded;
                    start = cursor;
                }
            }
            appendRun(start, cursor - start);
        }
        throw err("Unterminated string");
    }

    /**
     * Decodes the escape following an already consumed backslash.
     */
    private char readEscape() throws IOException {
        if (!hasChar()) throw err("Bad escape");
        char escape = buffer[cursor++];
        switch (escape) {
            case '"':
            case '\\':
            case '/':
                return escape;
            case 'b':
                return '\b';
            case 'f':
                return '\f';
            case 'n':
                return '\n';
            case 'r':
                return '\r';
            case 't':
                return '\t';
            case 'u':
                char a = readHexChar();
                char b = readHexChar();
                char c = readHexChar();
                char d = readHexChar();
                return (char) ((hex(a) << 12) | (hex(b) << 8) | (hex(c) << 4) | hex(d));
            default:
                throw err("Bad escape: \\" + escape);
        }
    }

    /**
     * Reads one code unit of a Unicode escape, refilling the window if needed.
     */
    private char readHexChar() throws IOException {
        if (!hasChar()) throw err("Incomplete \\uXXXX escape");
        return buffer[cursor++];
    }

    /**
     * Saves a contiguous character run before the input window is reused.
     */
    private void appendRun(int start, int length) {
        if (length == 0) return;
        ensureScratch(length);
        System.arraycopy(buffer, start, scratch, scratchLength, length);
        scratchLength += length;
    }

    /**
     * Reserves room for the current token while reusing storage across tokens.
     */
    private void ensureScratch(int additional) {
        int required = scratchLength + additional;
        if (scratch == null) {
            scratch = new char[Math.max(64, required)];
        } else if (required > scratch.length) {
            int growth = scratch.length + (scratch.length >>> 1);
            scratch = Arrays.copyOf(scratch, Math.max(required, growth));
        }
    }

    /**
     * Reads an unsigned decimal integer in the Java int range. Leading zeros
     * are accepted for snapshot compatibility. Checks overflow before each
     * multiplication and addition and leaves the delimiter to the caller.
     *
     * @return the parsed value, from zero through {@link Integer#MAX_VALUE}
     * @throws IOException              if reading from the input fails
     * @throws IllegalArgumentException if there are no ASCII digits or the value overflows
     */
    private int readInt() throws IOException {
        if (!hasChar() || buffer[cursor] < '0' || buffer[cursor] > '9') throw err("Expected integer");
        int value = 0;
        while (hasChar()) {
            char c = buffer[cursor];
            if (c < '0' || c > '9') break;
            int digit = c - '0';
            if (value > (Integer.MAX_VALUE - digit) / 10) throw err("Integer overflow");
            value = value * 10 + digit;
            cursor++;
        }
        return value;
    }

    /**
     * Consumes JSON whitespace, including runs spanning multiple windows.
     */
    private void skipWs() throws IOException {
        while (hasChar()) {
            while (cursor < limit) {
                char c = buffer[cursor];
                if (c != ' ' && c != '\t' && c != '\r' && c != '\n') return;
                cursor++;
            }
        }
    }

    /**
     * Consumes the expected character or reports a syntax error.
     */
    private void expect(char c) throws IOException {
        if (!peek(c)) throw err("Expected '" + c + "'");
        cursor++;
    }

    /**
     * Checks the current character without consuming it.
     */
    private boolean peek(char c) throws IOException {
        return hasChar() && buffer[cursor] == c;
    }

    /**
     * Ensures the cursor is on a valid character, or reports end of input.
     */
    private boolean hasChar() throws IOException {
        return cursor < limit || refill();
    }

    /**
     * Refills the exhausted window and advances its absolute start offset.
     */
    private boolean refill() throws IOException {
        if (exhausted) return false;
        int count = reader.read(buffer);
        if (count < 0) {
            exhausted = true;
            return false;
        }
        offset += limit;
        cursor = 0;
        limit = count;
        return true;
    }

    /**
     * Converts an ASCII hexadecimal digit or reports a syntax error.
     */
    private int hex(char ch) {
        if (ch >= '0' && ch <= '9') return ch - '0';
        if (ch >= 'a' && ch <= 'f') return 10 + (ch - 'a');
        if (ch >= 'A' && ch <= 'F') return 10 + (ch - 'A');
        throw err("Bad hex digit: " + ch);
    }

    /**
     * Builds a syntax error with an absolute UTF-16 offset and local context.
     */
    private IllegalArgumentException err(String msg) {
        int from = Math.max(0, cursor - 16);
        int to = Math.min(limit, cursor + 16);
        String ctx = new String(buffer, from, to - from).replace("\n", "\\n");
        return new IllegalArgumentException(msg + " at pos " + (offset + cursor) + " near: \"" + ctx + "\"");
    }
}
