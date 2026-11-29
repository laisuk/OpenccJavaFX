package openccjava;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class MiniDictJsonTest {
    private Map<String, DictionaryMaxlength.DictEntry> streamed(String json) throws IOException {
        return MiniDictJson.parseToMap(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

    private static String repeat(char c, int length) {
        char[] chars = new char[length];
        Arrays.fill(chars, c);
        return new String(chars);
    }

    private DictionaryMaxlength.DictEntry entry(String map, String metadata) {
        return MiniDictJson.parseToMap("{\"st_phrases\":[{" + map + "}," + metadata + "]}").get("st_phrases");
    }

    @Test
    void stringsAndUtf16() {
        String[] encoded = {"plain", "前缀\\\"尾", "前\\\\后", "a\\/b", "\\n\\t\\r\\b\\f",
                "\\u6c49\\u5B57", "\\uD840\\uDC00", "𠀀汉字", "prefix\\n中\\t尾"};
        String[] decoded = {"plain", "前缀\"尾", "前\\后", "a/b", "\n\t\r\b\f", "汉字", "𠀀", "𠀀汉字", "prefix\n中\t尾"};
        for (int n = 0; n < encoded.length; n++) {
            assertEquals(decoded[n], entry("\"key\":\"" + encoded[n] + "\"", "4,1").dict.get("key"));
            assertEquals("value", entry("\"" + encoded[n] + "\":\"value\"", "4,1").dict.get(decoded[n]));
        }
    }

    @Test
    void rejectsMalformedStrings() {
        for (String token : new String[]{"\"unterminated", "\"bad\\", "\"\\x\"", "\"\\u12\"", "\"\\uGGGG\""})
            assertThrows(IllegalArgumentException.class, () -> entry("\"k\":" + token, "1"));
        for (int c = 0; c < 32; c++) {
            String value = "\"k\":\"prefix" + (char) c + "tail\"";
            assertThrows(IllegalArgumentException.class, () -> entry(value, "1"));
            String escapedPrefix = "\"k\":\"\\n" + (char) c + "\"";
            assertThrows(IllegalArgumentException.class, () -> entry(escapedPrefix, "1"));
        }
    }

    @Test
    void integersAndMetadata() {
        for (String n : new String[]{"0", "1", "00012", "2147483647", "0000000000000000000000000"})
            assertEquals(Integer.parseInt(n), entry("", n + ",0").maxLength);
        for (String n : new String[]{"2147483648", "99999999999999999999", "-1", "1.0", "١", "１２", "1١"})
            assertThrows(IllegalArgumentException.class, () -> entry("", n));
        assertEquals(0, entry("", "0").minLength);
        assertEquals(1, entry("\"汉\":\"漢\"", "2").minLength);
        assertEquals(2, entry("\"后台\":\"後台\"", "2,2").minLength);
        assertEquals(7, entry("", "0,7").minLength); // Preserve existing metadata interpretation.
        assertThrows(IllegalArgumentException.class, () -> entry("", "1,2"));
    }

    @Test
    void structureOrderAndDuplicates() {
        assertTrue(MiniDictJson.parseToMap(" {} \n").isEmpty());
        assertTrue(entry("", "0,0").dict.isEmpty());
        DictionaryMaxlength.DictEntry e = entry("\"z\":\"一\",\"a\":\"二\",\"z\":\"三\"", "1,1");
        assertEquals(Arrays.asList("z", "a"), new ArrayList<>(e.dict.keySet()));
        assertEquals("三", e.dict.get("z"));
        Map<String, DictionaryMaxlength.DictEntry> m = MiniDictJson.parseToMap("{\"b\":[{},1],\"a\":[{},2],\"b\":[{},3]}");
        assertEquals(Arrays.asList("b", "a"), new ArrayList<>(m.keySet()));
        assertEquals(3, m.get("b").maxLength);
        for (String json : new String[]{"{\"x\":[{}]}", "{\"x\":[{},1,1,1]}", "{}x", "{\"x\"[{},1]}",
                "{\"x\":[{},1,]}", "{\"x\":[{},1],}", "{\"x\":[{\"a\":\"b\",},1]}", "{\"x\":[{} 1]}", "\uFEFF{}"})
            assertThrows(IllegalArgumentException.class, () -> MiniDictJson.parseToMap(json));
    }

    @Test
    void streamClosesOnSuccessAndFailure() throws Exception {
        for (String json : new String[]{"{}", "bad"}) {
            final boolean[] closed = {false};
            InputStream in = new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)) {
                @Override
                public void close() {
                    closed[0] = true;
                }
            };
            if (json.equals("{}")) assertTrue(MiniDictJson.parseToMap(in).isEmpty());
            else assertThrows(IllegalArgumentException.class, () -> MiniDictJson.parseToMap(in));
            assertTrue(closed[0]);
        }
    }

    @Test
    void preservesUnsortedSerializationOrder() throws Exception {
        DictionaryMaxlength d = DictionaryMaxlength.fromJsonStringNoDeps(
                "{\"st_phrases\":[{\"z\":\"one\",\"a\":\"two\",\"z\":\"three\"},1,1]}");
        String json = d.serializeToJsonString(false, false);
        assertTrue(json.indexOf("\"z\"") < json.indexOf("\"a\""));
        assertEquals("three", d.st_phrases.dict.get("z"));
    }

    @Test
    void streamClosesOnReadFailure() {
        final boolean[] closed = {false};
        InputStream in = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("read failed");
            }

            @Override
            public void close() {
                closed[0] = true;
            }
        };
        assertThrows(IOException.class, () -> MiniDictJson.parseToMap(in));
        assertTrue(closed[0]);
    }

    @Test
    void largeSnapshot() {
        StringBuilder map = new StringBuilder();
        for (int n = 0; n < 30000; n++) {
            if (n != 0) map.append(',');
            map.append('"').append("词").append(n).append("\":\"詞").append(n).append('"');
        }
        DictionaryMaxlength.DictEntry e = entry(map.toString(), "6,2");
        assertEquals(30000, e.dict.size());
        assertEquals("詞29999", e.dict.get("词29999"));
    }

    @Test
    void windowCanEndAtAnyPartOfAnEntry() throws IOException {
        String entry = "{\"s\":[{\"𠀀\":\"\\uD840\\uDC00\\u6c49\\n\\\"\\\\\\/\"},2147483647,1]}";
        for (int split = 0; split <= entry.length(); split++) {
            String input = repeat(' ', 8192 - split) + entry;
            for (Map<String, DictionaryMaxlength.DictEntry> result :
                    Arrays.asList(streamed(input), MiniDictJson.parseToMap(input))) {
                assertEquals("𠀀汉\n\"\\/", result.get("s").dict.get("𠀀"), "split " + split);
                assertEquals(Integer.MAX_VALUE, result.get("s").maxLength);
                assertEquals(1, result.get("s").minLength);
            }
        }
    }

    @Test
    void longTokensAndScratchReusePreserveEarlierStrings() throws IOException {
        String key = repeat('甲', 25000) + "𠀀";
        String part = repeat('乙', 19000);
        String json = "{\"s\":[{\"" + key + "\":\"" + part + "\\u6c49" + part +
                "\",\"\\uD800\":\"\\uDC00\",\"short\":\"last\"},1]}";
        Map<String, String> dict = streamed(json).get("s").dict;
        assertEquals(Arrays.asList(key, "\uD800", "short"), new ArrayList<>(dict.keySet()));
        assertEquals(part + "汉" + part, dict.get(key));
        assertEquals("\uDC00", dict.get("\uD800"));
        assertEquals("last", dict.get("short"));
        assertEquals("\uDC00", MiniDictJson.parseToMap(
                "{\"s\":[{\"\uD800\":\"\uDC00\"},1]}").get("s").dict.get("\uD800"));
    }

    @Test
    void shortByteReadsPreserveUtf8AndDuplicateOrder() throws IOException {
        byte[] bytes = ("{\"b\":[{},1],\"a\":[{},0],\"b\":[{\"𠀀\":\"旧\",\"中\":\"中\"," +
                "\"\\uD840\\uDC00\":\"新\"},2]}").getBytes(StandardCharsets.UTF_8);
        InputStream in = new ByteArrayInputStream(bytes) {
            @Override
            public synchronized int read(byte[] buffer, int offset, int length) {
                return super.read(buffer, offset, Math.min(length, 1));
            }

            @Override
            public synchronized int available() {
                return 0;
            }
        };
        Map<String, DictionaryMaxlength.DictEntry> result = MiniDictJson.parseToMap(in);
        assertEquals(Arrays.asList("b", "a"), new ArrayList<>(result.keySet()));
        assertEquals(Arrays.asList("𠀀", "中"), new ArrayList<>(result.get("b").dict.keySet()));
        assertEquals("新", result.get("b").dict.get("𠀀"));
        assertEquals(1, result.get("b").minLength);
        assertEquals(0, result.get("a").minLength);
    }

    @Test
    void streamingErrorsReportAbsoluteOffsets() {
        String padding = repeat(' ', 16384);
        IllegalArgumentException trailing = assertThrows(IllegalArgumentException.class,
                () -> streamed("{}" + padding + "X"));
        assertTrue(trailing.getMessage().contains("Trailing data at pos 16386"));
        for (String json : new String[]{"{\"s\":[{\"k\":\"\\u12", "{\"s\":[{\"k\":\"\\u0XX0\"},1]}",
                "{\"s\":[{\"k\":\"a\tb\"},1]}", "{\"s\":[{},2147483648]}", "{\"s\":[{},1,]}"}) {
            IllegalArgumentException failure = assertThrows(IllegalArgumentException.class,
                    () -> streamed(padding + json));
            assertTrue(failure.getMessage().matches("(?s).* at pos 16[34]\\d\\d near: .*"));
        }
        assertThrows(IllegalArgumentException.class, () -> streamed("\uFEFF{}"));
    }

    @Test
    void pathLoadsEmptyAndLegacySnapshots(@TempDir Path directory) throws IOException {
        Path path = directory.resolve("dict.json");
        Files.write(path, ("{}" + repeat(' ', 17000)).getBytes(StandardCharsets.UTF_8));
        assertTrue(MiniDictJson.parseToMap(path).isEmpty());
        Files.write(path, ("{\"empty\":[{},0],\"s\":[{\"汉\":\"漢\"},2]}" + repeat(' ', 17000))
                .getBytes(StandardCharsets.UTF_8));
        Map<String, DictionaryMaxlength.DictEntry> result = MiniDictJson.parseToMap(path);
        assertTrue(result.get("empty").dict.isEmpty());
        assertEquals(0, result.get("empty").minLength);
        assertEquals(1, result.get("s").minLength);
        assertEquals("漢", result.get("s").dict.get("汉"));
    }

    @Test
    void bundledHintsPreserveEverySlotAndItsOrder() throws IOException {
        String resource = "/dicts/dictionary_maxlength.json";
        Map<String, DictionaryMaxlength.DictEntry> unhinted =
                MiniDictJson.parseToMap(MiniDictJson.class.getResourceAsStream(resource));
        Map<String, DictionaryMaxlength.DictEntry> hinted =
                MiniDictJson.parseBundled(MiniDictJson.class.getResourceAsStream(resource));
        assertEquals(new ArrayList<>(unhinted.keySet()), new ArrayList<>(hinted.keySet()));
        for (Map.Entry<String, DictionaryMaxlength.DictEntry> slot : unhinted.entrySet()) {
            DictionaryMaxlength.DictEntry actual = hinted.get(slot.getKey());
            assertEquals(slot.getValue().maxLength, actual.maxLength, slot.getKey());
            assertEquals(slot.getValue().minLength, actual.minLength, slot.getKey());
            assertEquals(new ArrayList<>(slot.getValue().dict.entrySet()),
                    new ArrayList<>(actual.dict.entrySet()), slot.getKey());
        }
        assertTrue(hinted.get("st_phrases").dict.size() > 50_000);
    }

    @Test
    void externalSnapshotsCanUseLargeSlotNamesForSmallLegacyMaps(@TempDir Path directory) throws IOException {
        String json = "{\"st_phrases\":[{\"z\":\"one\",\"a\":\"two\",\"z\":\"three\"},5]," +
                "\"seal_characters\":[{},0],\"unrecognized\":[{\"new\":\"value\"},3,2]}";
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        Path path = directory.resolve("external.json");
        Files.write(path, bytes);
        for (Map<String, DictionaryMaxlength.DictEntry> parsed : Arrays.asList(
                MiniDictJson.parseToMap(json), MiniDictJson.parseToMap(path), streamed(json),
                MiniDictJson.parseBundled(new ByteArrayInputStream(bytes)))) {
            assertEquals(Arrays.asList("st_phrases", "seal_characters", "unrecognized"),
                    new ArrayList<>(parsed.keySet()));
            assertEquals(Arrays.asList("z", "a"), new ArrayList<>(parsed.get("st_phrases").dict.keySet()));
            assertEquals("three", parsed.get("st_phrases").dict.get("z"));
            assertEquals(1, parsed.get("st_phrases").minLength);
            assertTrue(parsed.get("seal_characters").dict.isEmpty());
            assertEquals(0, parsed.get("seal_characters").minLength);
            assertEquals("value", parsed.get("unrecognized").dict.get("new"));
        }
    }
}
