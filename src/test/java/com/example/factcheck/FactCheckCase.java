package com.example.factcheck;

/**
 * One labelled example: does {@code context} support {@code claim}?
 *
 * @param id        short id used in reports, e.g. "C09"
 * @param category  the kind of claim, so results can be broken down
 * @param context   the grounding document (what RAG would retrieve)
 * @param claim     the LLM answer being checked
 * @param supported the human label: true if the context supports the claim
 */
public record FactCheckCase(String id, Category category, String context, String claim, boolean supported) {

    public enum Category {
        /** Supported: same fact, different words. */
        PARAPHRASE,
        /** Supported: needs two or more sentences of the context combined. */
        MULTI_FACT,
        /** Unsupported: a number, price or duration is wrong. */
        NUMERIC_ERROR,
        /** Unsupported: adds something the context never mentions. */
        UNSUPPORTED_ADDITION,
        /** Unsupported: says the opposite of the context. */
        CONTRADICTION,
        /** Unsupported: right fact attached to the wrong product, group or time zone. */
        ENTITY_SWAP,
        /** Unsupported: one sentence is true, another is false. */
        MIXED_MULTI_SENTENCE
    }
}
