package openccjava;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Lossy prefix membership for one STPhrases map. Collisions only admit extra lookups.
 */
final class SecondScalarGate {
    private static final int MIX = 0x9E3779B9;

    private final DictionaryMaxlength.DictEntry entry;
    private final Map<String, String> dictionary;
    private final long[] masks;

    private SecondScalarGate(DictionaryMaxlength.DictEntry entry, Map<String, String> dictionary,
                             long[] masks) {
        this.entry = entry;
        this.dictionary = dictionary;
        this.masks = masks;
    }

    static SecondScalarGate build(DictionaryMaxlength.DictEntry entry) {
        Map<String, String> dictionary = entry.dict;
        Class<?> mapType = dictionary.getClass();
        if (mapType != HashMap.class && mapType != LinkedHashMap.class) return null;

        long[] masks = null;
        for (String key : dictionary.keySet()) {
            if (key == null || key.length() < 2) continue;
            int first = key.codePointAt(0);
            int width = Character.charCount(first);
            if (isSurrogate(first)) return null;
            if (width == key.length()) continue;

            int second = key.codePointAt(width);
            // A key ending in a lone high surrogate can match a slice through an input pair.
            if (isSurrogate(second)) return null;
            if (masks == null) masks = new long[16384];
            masks[bucket(first)] |= bit(second);
        }
        return masks == null ? null : new SecondScalarGate(entry, dictionary, masks);
    }

    boolean describes(DictionaryMaxlength.DictEntry candidate) {
        return entry == candidate && dictionary == candidate.dict;
    }

    // The caller has an eligible candidate extending beyond the first code point.
    boolean allows(String input, int first, int secondOffset) {
        if (isSurrogate(first)) return true;
        int second = input.codePointAt(secondOffset);
        return isSurrogate(second) || (masks[bucket(first)] & bit(second)) != 0;
    }

    private static boolean isSurrogate(int codePoint) {
        return codePoint >= Character.MIN_SURROGATE && codePoint <= Character.MAX_SURROGATE;
    }

    private static int bucket(int first) {
        return (first * MIX) >>> 18;
    }

    private static long bit(int second) {
        return 1L << ((second * MIX) >>> 26);
    }
}
