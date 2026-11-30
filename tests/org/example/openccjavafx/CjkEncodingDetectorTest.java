package org.example.openccjavafx;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;

import static org.example.openccjavafx.CjkEncodingDetector.EncodingKind.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class CjkEncodingDetectorTest {
    private static final Charset CP932 = Charset.forName("windows-31j");
    private static final byte[] JAPANESE =
            "これはひらがなの文章です。日本語の文字コードを判定します。".getBytes(Charset.forName("Shift_JIS"));

    @Test
    void originalFixtureDetectsAndDecodesExactly() throws Exception {
        Path fixture = Path.of("..", "..", "avolonia", "OpenccNetLibGui", "Tests", "《背影》_shift-jis.txt");
        assumeTrue(Files.isRegularFile(fixture), "Requires the original fixture in the OpenccNetLibGui checkout");
        byte[] bytes = Files.readAllBytes(fixture);
        assertEquals(9101, bytes.length);
        assertEquals("52f3129fdd79a6bec4c12beb661da680448a26046159d2876167e76790ea22fe",
                HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)));
        assertEquals(SHIFT_JIS, CjkEncodingDetector.detect(bytes).getEncoding());
        String decoded = OpenccJavaFxController.decodePlainText(bytes, true);
        assertEquals(CP932.newDecoder().decode(ByteBuffer.wrap(bytes)).toString(), decoded);
        assertFalse(decoded.contains("\uFFFD"));
    }

    @Test
    void assignedExtensionsPreserveStatisticsAndUnassignedPairsAreRejected() throws Exception {
        float originalConfidence = CjkEncodingDetector.detect(JAPANESE).getConfidence();
        for (String hex : new String[]{"8740", "ed81", "eed6", "f040", "f9fc", "fa40", "fbe8", "fc4b"}) {
            byte[] pair = HexFormat.of().parseHex(hex);
            assertEquals(1, CP932.newDecoder().decode(ByteBuffer.wrap(pair)).length(), hex);
            var result = CjkEncodingDetector.detect(append(JAPANESE, hex));
            assertEquals(SHIFT_JIS, result.getEncoding(), hex);
            assertEquals(originalConfidence, result.getConfidence(), hex);
        }
        assertEquals(SHIFT_JIS, CjkEncodingDetector.detect(append(JAPANESE, "89fb")).getEncoding());
        for (String hex : new String[]{"fb20", "fb7f", "fbfd", "875e", "eeed", "fc4c", "fb", "82", "8220"}) {
            assertEquals(UNKNOWN, CjkEncodingDetector.detect(append(JAPANESE, hex)).getEncoding(), hex);
        }
    }

    @Test
    void extensionsBreakHiraganaContext() {
        String hiragana = "これはひらがなのみです";
        String[] characters = hiragana.split("");
        byte[] adjacent = hiragana.getBytes(CP932);
        byte[] spaced = String.join(" ", characters).getBytes(CP932);
        byte[] separated = String.join("閒", characters).getBytes(CP932);
        float separatedConfidence = CjkEncodingDetector.detect(separated).getConfidence();
        assertEquals(CjkEncodingDetector.detect(spaced).getConfidence(), separatedConfidence);
        assertTrue(separatedConfidence < CjkEncodingDetector.detect(adjacent).getConfidence());
    }

    @Test
    void clippedSampleAndActualEndAreHandledSeparately() {
        int limit = 128 * 1024;
        byte[] bytes = new byte[limit + 1];
        Arrays.fill(bytes, (byte) ' ');
        System.arraycopy(JAPANESE, 0, bytes, 0, JAPANESE.length);
        bytes[limit - 1] = (byte) 0xFB;
        bytes[limit] = (byte) 0xE8;
        assertEquals(SHIFT_JIS, CjkEncodingDetector.detect(bytes).getEncoding());
        assertEquals(UNKNOWN, CjkEncodingDetector.detect(bytes, 0, limit).getEncoding());
        bytes[limit] = 0x20;
        assertEquals(SHIFT_JIS, CjkEncodingDetector.detect(bytes).getEncoding());
        bytes[limit - 2] = (byte) 0xFB;
        bytes[limit - 1] = 0x20;
        assertEquals(UNKNOWN, CjkEncodingDetector.detect(bytes).getEncoding());
        bytes[limit - 1] = (byte) 0xE8;
        assertEquals(SHIFT_JIS, CjkEncodingDetector.detect(bytes).getEncoding());
        bytes[limit - 2] = 0x20;
        bytes[limit - 1] = (byte) 0x82;
        bytes[limit] = (byte) 0xA0;
        assertEquals(SHIFT_JIS, CjkEncodingDetector.detect(bytes).getEncoding());
        assertEquals(UNKNOWN, CjkEncodingDetector.detect(bytes, 0, limit).getEncoding());
    }

    @Test
    void legacyAndUnicodeControlsStillDetect() {
        String traditional = "這是一個中文文件，文字內容包括常見的中國文字和標點符號。";
        String simplified = "这是一个中文文件，文字内容包括常见的中国文字和标点符号。";
        assertEquals(SHIFT_JIS, CjkEncodingDetector.detect(JAPANESE).getEncoding());
        assertEquals(BIG5, CjkEncodingDetector.detect(traditional.getBytes(Charset.forName("Big5"))).getEncoding());
        assertEquals(GB18030, CjkEncodingDetector.detect(simplified.getBytes(Charset.forName("GB2312"))).getEncoding());
        assertEquals(GB18030, CjkEncodingDetector.detect((simplified + "𠀀").getBytes(Charset.forName("GB18030"))).getEncoding());
        assertEquals(ASCII, CjkEncodingDetector.detect("plain text".getBytes(StandardCharsets.US_ASCII)).getEncoding());
        assertEquals(UTF8, CjkEncodingDetector.detect(simplified.getBytes(StandardCharsets.UTF_8)).getEncoding());
        assertEquals(UTF8_BOM, CjkEncodingDetector.detect(("\uFEFF" + simplified).getBytes(StandardCharsets.UTF_8)).getEncoding());
        assertEquals(UTF16_LE, CjkEncodingDetector.detect("café au lait".getBytes(StandardCharsets.UTF_16LE)).getEncoding());
        assertEquals(UTF16_BE_BOM, CjkEncodingDetector.detect(("\uFEFF" + traditional).getBytes(StandardCharsets.UTF_16BE)).getEncoding());
    }

    @Test
    void gb18030ResumesAfterFourByteSignatures() {
        byte[] pairs = "这是一个中文文件，文字内容包括常见的中国文字和标点符号。".getBytes(Charset.forName("GB2312"));
        byte[] signatures = HexFormat.of().parseHex("9030813090308130");
        assertEquals(UNKNOWN, CjkEncodingDetector.detect(signatures).getEncoding());
        byte[] mixed = append(signatures, HexFormat.of().formatHex(pairs));
        var result = CjkEncodingDetector.detect(mixed);
        assertEquals(GB18030, result.getEncoding());
        assertEquals(CjkEncodingDetector.detect(pairs).getConfidence(), result.getConfidence());
        for (String suffix : new String[]{"ff", "81308030", "8431a530", "fe39fe39"}) {
            assertEquals(UNKNOWN, CjkEncodingDetector.detect(append(mixed, suffix)).getEncoding(), suffix);
        }
    }

    @Test
    void gb18030SeparatesSampleClippingFromActualEnd() {
        byte[] four = HexFormat.of().parseHex("90308130");
        byte[] mixed = append("这是一个中文文件，文字内容包括常见的中国文字和标点符号。"
                .getBytes(Charset.forName("GB2312")), "90308130");
        int limit = 128 * 1024;
        int offset = 3;
        for (int prefix = 1; prefix < four.length; prefix++) {
            byte[] bytes = new byte[offset + limit + four.length - prefix];
            Arrays.fill(bytes, (byte) ' ');
            System.arraycopy(mixed, 0, bytes, offset, mixed.length);
            System.arraycopy(four, 0, bytes, offset + limit - prefix, four.length);
            assertEquals(UNKNOWN, CjkEncodingDetector.detect(bytes, offset, limit).getEncoding());
            assertEquals(GB18030, CjkEncodingDetector.detect(bytes, offset, bytes.length - offset).getEncoding());
            bytes[offset + limit - 1] = (byte) 0xff;
            assertEquals(UNKNOWN, CjkEncodingDetector.detect(bytes, offset, bytes.length - offset).getEncoding());
        }
    }

    private static byte[] append(byte[] prefix, String hex) {
        byte[] suffix = HexFormat.of().parseHex(hex);
        byte[] result = Arrays.copyOf(prefix, prefix.length + suffix.length);
        System.arraycopy(suffix, 0, result, prefix.length, suffix.length);
        return result;
    }
}
