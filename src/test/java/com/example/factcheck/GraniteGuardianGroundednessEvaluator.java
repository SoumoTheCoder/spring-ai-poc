package com.example.factcheck;

import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.evaluation.EvaluationRequest;
import org.springframework.ai.evaluation.EvaluationResponse;
import org.springframework.ai.evaluation.Evaluator;

/**
 * Uses IBM Granite Guardian's "groundedness" check as a Spring AI evaluator.
 *
 * <p>Granite Guardian answers a different question from FactCheckingEvaluator. It asks
 * "is there a groundedness risk?", so "Yes" means the response is NOT grounded. That is the
 * opposite of FactCheckingEvaluator, which passes on "yes". This class flips the verdict so
 * {@code isPass()} means the same thing for every judge in the benchmark.
 *
 * <p>On Ollama, the risk is chosen with the system prompt (here: "groundedness"). The context
 * and response are sent as plain text in the user message. Check the model card for the
 * version you pull, and confirm the sanity results in the report look right before you
 * trust the numbers.
 */
public final class GraniteGuardianGroundednessEvaluator implements Evaluator {

    private final ChatClient chatClient;

    public GraniteGuardianGroundednessEvaluator(ChatClient.Builder chatClientBuilder) {
        this.chatClient = chatClientBuilder.build();
    }

    @Override
    public EvaluationResponse evaluate(EvaluationRequest request) {
        String context = request.getDataList()
                .stream()
                .map(Document::getText)
                .collect(Collectors.joining(System.lineSeparator()));

        String verdict = chatClient.prompt()
                .system("groundedness")
                .user("Context:\n" + context + "\n\nAssistant response:\n" + request.getResponseContent())
                .call()
                .content();

        String normalized = verdict == null ? "" : verdict.trim().toLowerCase(Locale.ROOT);
        boolean riskDetected;
        if (normalized.startsWith("yes")) {
            riskDetected = true;
        }
        else if (normalized.startsWith("no")) {
            riskDetected = false;
        }
        else {
            throw new IllegalStateException("Unexpected Granite Guardian verdict: '" + verdict + "'");
        }

        boolean pass = !riskDetected;
        return new EvaluationResponse(pass, pass ? 1.0f : 0.0f,
                "Granite Guardian groundedness risk: " + (riskDetected ? "Yes" : "No"),
                Map.of("rawVerdict", verdict));
    }
}
