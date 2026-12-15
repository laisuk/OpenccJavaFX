package openccjava;

import java.util.Arrays;
import java.util.Collections;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Cache of lazily built {@link StarterUnion} instances for a single
 * {@link DictionaryMaxlength} provider.
 *
 * <p>Package-private: this is an internal implementation detail shared by
 * {@link ConversionPlanCache} and should not be exposed as part of the
 * supported library API.</p>
 */
final class UnionCache {
    private final ConversionPlanCache.Provider provider;
    private volatile Unions unions = new Unions();

    UnionCache(ConversionPlanCache.Provider provider) {
        this.provider = provider;
    }

    void clear() {
        this.unions = new Unions();
    }

    StarterUnion unionFor(UnionKey key) {
        final DictionaryMaxlength d = provider.get();
        final Unions slots = unions;
        switch (key) {
            case S2T:
                return getOrInit(slots.s2t,
                        () -> StarterUnion.build(Arrays.asList(d.st_phrases, d.st_characters),
                                slots.stPhraseGate(d.st_phrases)));
            case S2T_PUNCT:
                return getOrInit(slots.s2t_punct,
                        () -> StarterUnion.build(Arrays.asList(d.st_phrases, d.st_characters, d.st_punctuations),
                                slots.stPhraseGate(d.st_phrases)));
            case StPunctOnly:
                return getOrInit(slots.st_punct_only,
                        () -> StarterUnion.build(Collections.singletonList(d.st_punctuations)));
            case T2S:
                return getOrInit(slots.t2s,
                        () -> StarterUnion.build(Arrays.asList(d.ts_phrases, d.ts_characters)));
            case T2S_PUNCT:
                return getOrInit(slots.t2s_punct,
                        () -> StarterUnion.build(Arrays.asList(d.ts_phrases, d.ts_characters, d.ts_punctuations)));
            case TwTriple:
                return getOrInit(slots.tw_triple,
                        () -> StarterUnion.build(Arrays.asList(d.tw_phrases, d.tw_variants_phrases, d.tw_variants)));
            case TwVariantsPair:
                return getOrInit(slots.tw_variants_pair,
                        () -> StarterUnion.build(Arrays.asList(d.tw_variants_phrases, d.tw_variants)));
            case TwRevPair:
                return getOrInit(slots.tw_rev_pair,
                        () -> StarterUnion.build(Arrays.asList(d.tw_variants_rev_phrases, d.tw_variants_rev)));
            case TwRevTriple:
                return getOrInit(slots.tw_rev_triple,
                        () -> StarterUnion.build(Arrays.asList(d.tw_phrases_rev, d.tw_variants_rev_phrases, d.tw_variants_rev)));
            case HkVariantsPair:
                return getOrInit(slots.hk_variants_pair,
                        () -> StarterUnion.build(Arrays.asList(d.hk_variants_phrases, d.hk_variants)));
            case HkTriple:
                return getOrInit(slots.hk_triple,
                        () -> StarterUnion.build(Arrays.asList(d.hk_phrases, d.hk_variants_phrases, d.hk_variants)));
            case HkRevPair:
                return getOrInit(slots.hk_rev_pair,
                        () -> StarterUnion.build(Arrays.asList(d.hk_variants_rev_phrases, d.hk_variants_rev)));
            case HkRevTriple:
                return getOrInit(slots.hk_rev_triple,
                        () -> StarterUnion.build(Arrays.asList(d.hk_phrases_rev, d.hk_variants_rev_phrases, d.hk_variants_rev)));
            case JpsCharactersRev:
                return getOrInit(slots.jps_characters_rev,
                        () -> StarterUnion.build(Collections.singletonList(d.jps_characters_rev)));
            case JpsPair:
                return getOrInit(slots.jps_pair,
                        () -> StarterUnion.build(Arrays.asList(d.jps_phrases, d.jps_characters)));
            case SealCharactersOnly:
                return getOrInit(slots.seal_characters,
                        () -> StarterUnion.build(Collections.singletonList(d.seal_characters)));
            case SealCharactersRevOnly:
                return getOrInit(slots.seal_characters_rev,
                        () -> StarterUnion.build(Collections.singletonList(d.seal_characters_rev)));
            case SealVariantsOnly:
                return getOrInit(slots.seal_variants,
                        () -> StarterUnion.build(Collections.singletonList(d.seal_variants)));
            case SealVariantsRevOnly:
                return getOrInit(slots.seal_variants_rev,
                        () -> StarterUnion.build(Collections.singletonList(d.seal_variants_rev)));
            default:
                throw new IllegalArgumentException("Unhandled UnionKey: " + key);
        }
    }

    private static StarterUnion getOrInit(AtomicReference<StarterUnion> slot,
                                          Callable<StarterUnion> build) {
        StarterUnion value = slot.get();
        if (value != null) return value;
        try {
            StarterUnion built = build.call();
            return slot.compareAndSet(null, built) ? built : slot.get();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static final class Unions {
        private boolean stPhraseGateInitialized;
        private SecondScalarGate stPhraseGate;

        synchronized SecondScalarGate stPhraseGate(DictionaryMaxlength.DictEntry entry) {
            if (!stPhraseGateInitialized) {
                stPhraseGate = SecondScalarGate.build(entry);
                stPhraseGateInitialized = true;
            }
            return stPhraseGate;
        }

        final AtomicReference<StarterUnion> seal_characters = new AtomicReference<>();
        final AtomicReference<StarterUnion> seal_characters_rev = new AtomicReference<>();
        final AtomicReference<StarterUnion> seal_variants = new AtomicReference<>();
        final AtomicReference<StarterUnion> seal_variants_rev = new AtomicReference<>();
        final AtomicReference<StarterUnion> s2t = new AtomicReference<>();
        final AtomicReference<StarterUnion> s2t_punct = new AtomicReference<>();
        final AtomicReference<StarterUnion> st_punct_only = new AtomicReference<>();
        final AtomicReference<StarterUnion> t2s = new AtomicReference<>();
        final AtomicReference<StarterUnion> t2s_punct = new AtomicReference<>();
        final AtomicReference<StarterUnion> tw_triple = new AtomicReference<>();
        final AtomicReference<StarterUnion> tw_variants_pair = new AtomicReference<>();
        final AtomicReference<StarterUnion> tw_rev_pair = new AtomicReference<>();
        final AtomicReference<StarterUnion> tw_rev_triple = new AtomicReference<>();
        final AtomicReference<StarterUnion> hk_variants_pair = new AtomicReference<>();
        final AtomicReference<StarterUnion> hk_triple = new AtomicReference<>();
        final AtomicReference<StarterUnion> hk_rev_pair = new AtomicReference<>();
        final AtomicReference<StarterUnion> hk_rev_triple = new AtomicReference<>();
        final AtomicReference<StarterUnion> jps_characters_rev = new AtomicReference<>();
        final AtomicReference<StarterUnion> jps_pair = new AtomicReference<>();
    }
}
