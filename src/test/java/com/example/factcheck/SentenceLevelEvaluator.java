package com.example.factcheck;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.ai.evaluation.EvaluationRequest;
import org.springframework.ai.evaluation.EvaluationResponse;
import org.springframework.ai.evaluation.Evaluator;

/**
 * Wraps another evaluator and checks the response one sentence at a time.
 *
 * <p>Bespoke-MiniCheck is trained on single-sentence claims, while Spring AI's
 * FactCheckingEvaluator sends the whole response as one claim. This wrapper splits the
 * response into sentences, sends each one to the delegate with the same context, and fails
 * as soon as one sentence is unsupported.
 */
public final class SentenceLevelEvaluator implements Evaluator {

    private final Evaluator delegate;

    public SentenceLevelEvaluator(Evaluator delegate) {
        this.delegate = delegate;
    }

    @Override
    public EvaluationResponse evaluate(EvaluationRequest request) {
        List<String> sentences = split(request.getResponseContent());
        int checked = 0;
        for (String sentence : sentences) {
            checked++;
            EvaluationResponse result = delegate.evaluate(new EvaluationRequest(request.getDataList(), sentence));
            if (!result.isPass()) {
                return new EvaluationResponse(false, 0.0f,
                        "Unsupported sentence: " + sentence,
                        Map.of("sentences", sentences.size(), "checked", checked));
            }
        }
        return new EvaluationResponse(true, 1.0f,
                "All " + sentences.size() + " sentence(s) supported",
                Map.of("sentences", sentences.size(), "checked", checked));
    }

    /** Abbreviations after which BreakIterator wrongly ends a sentence ("2 p.m. Eastern"). */
    private static final List<String> ABBREVIATIONS =
            List.of("a.m.", "p.m.", "e.g.", "i.e.", "etc.", "vs.", "mr.", "mrs.", "ms.", "dr.", "u.s.", "no.");

    static List<String> split(String text) {
        List<String> sentences = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return sentences;
        }
        BreakIterator iterator = BreakIterator.getSentenceInstance(Locale.ENGLISH);
        iterator.setText(text);
        int start = iterator.first();
        for (int end = iterator.next(); end != BreakIterator.DONE; start = end, end = iterator.next()) {
            String sentence = text.substring(start, end).trim();
            if (sentence.isEmpty()) {
                continue;
            }
            int last = sentences.size() - 1;
            if (last >= 0 && endsWithAbbreviation(sentences.get(last))) {
                sentences.set(last, sentences.get(last) + " " + sentence);
            }
            else {
                sentences.add(sentence);
            }
        }
        return sentences;
    }

    private static boolean endsWithAbbreviation(String sentence) {
        String lower = sentence.toLowerCase(Locale.ROOT);
        for (String abbreviation : ABBREVIATIONS) {
            if (lower.endsWith(" " + abbreviation) || lower.equals(abbreviation)) {
                return true;
            }
        }
        return false;
    }
}
