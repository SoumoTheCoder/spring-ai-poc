package com.example.factcheck;

import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.document.Document;
import org.springframework.ai.evaluation.EvaluationRequest;
import org.springframework.ai.evaluation.EvaluationResponse;
import org.springframework.ai.evaluation.Evaluator;
import org.springframework.ai.chat.evaluation.FactCheckingEvaluator;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;

/**
 * Runs the same labelled claims through several fact-checking judges and writes a report.
 *
 * <pre>
 * mvn test                                  # all judges whose models are pulled
 * mvn test -Druns=3                         # repeat to measure consistency
 * mvn test -Dmodel.general=qwen2.5:7b       # swap the general-purpose judge
 * </pre>
 *
 * Output: target/factcheck-report.md and target/factcheck-predictions.csv
 */
class FactCheckBenchmarkTest {

    private static final String BASE_URL = System.getProperty("ollama.baseUrl", "http://localhost:11434");
    private static final String MINICHECK_MODEL = System.getProperty("model.minicheck", "bespoke-minicheck");
    private static final String GUARDIAN_MODEL = System.getProperty("model.guardian", "granite3-guardian:8b");
    private static final String GENERAL_MODEL = System.getProperty("model.general", "llama3.1:8b");
    private static final int RUNS = Integer.getInteger("runs", 1);

    /** A stricter version of the default prompt, so a chatty model still answers in one word. */
    private static final String GENERAL_JUDGE_PROMPT = """
            Evaluate whether or not the following claim is supported by the provided document.
            Document: {document}
            Claim: {claim}
            Respond with exactly one word, either yes or no, with no punctuation.""";

    record Judge(String name, String model, Evaluator evaluator) {
    }

    @Test
    void benchmarkFactCheckingJudges() throws Exception {
        String installed = installedModels();
        assumeTrue(installed != null, "Ollama is not reachable at " + BASE_URL + ". Start it with 'ollama serve'.");

        OllamaApi ollamaApi = OllamaApi.builder().baseUrl(BASE_URL).build();
        List<Judge> judges = new ArrayList<>();
        List<String> skipped = new ArrayList<>();

        if (isInstalled(installed, MINICHECK_MODEL)) {
            // numPredict(2) + temperature 0, as in the Spring AI reference example
            Evaluator minicheck = FactCheckingEvaluator.forBespokeMinicheck(
                    ChatClient.builder(ollama(ollamaApi, MINICHECK_MODEL, 2)));
            judges.add(new Judge("Bespoke-MiniCheck (whole response)", MINICHECK_MODEL, minicheck));
            judges.add(new Judge("Bespoke-MiniCheck (per sentence)", MINICHECK_MODEL, new SentenceLevelEvaluator(minicheck)));
        }
        else {
            skipped.add(MINICHECK_MODEL);
        }

        if (isInstalled(installed, GUARDIAN_MODEL)) {
            judges.add(new Judge("Granite Guardian (groundedness)", GUARDIAN_MODEL,
                    new GraniteGuardianGroundednessEvaluator(ChatClient.builder(ollama(ollamaApi, GUARDIAN_MODEL, 2)))));
        }
        else {
            skipped.add(GUARDIAN_MODEL);
        }

        if (isInstalled(installed, GENERAL_MODEL)) {
            judges.add(new Judge("General LLM (" + GENERAL_MODEL + ")", GENERAL_MODEL,
                    FactCheckingEvaluator.builder(ChatClient.builder(ollama(ollamaApi, GENERAL_MODEL, 5)))
                            .evaluationPrompt(GENERAL_JUDGE_PROMPT)
                            .build()));
        }
        else {
            skipped.add(GENERAL_MODEL);
        }

        skipped.forEach(m -> System.out.println("Skipping judge: model '" + m + "' is not pulled. Run: ollama pull " + m));
        assumeFalse(judges.isEmpty(), "No judge models are installed in Ollama.");

        List<FactCheckCase> cases = FactCheckDataset.cases();
        BenchmarkReport report = new BenchmarkReport(cases, RUNS);

        for (Judge judge : judges) {
            warmUp(judge);
            for (int run = 1; run <= RUNS; run++) {
                for (FactCheckCase testCase : cases) {
                    EvaluationRequest request = new EvaluationRequest(
                            List.of(new Document(testCase.context())), testCase.claim());
                    long start = System.nanoTime();
                    try {
                        EvaluationResponse response = judge.evaluator().evaluate(request);
                        report.record(judge.name(), run, testCase, response.isPass(), elapsedMs(start),
                                response.getFeedback(), null);
                    }
                    catch (Exception e) {
                        report.record(judge.name(), run, testCase, null, elapsedMs(start), null,
                                e.getClass().getSimpleName() + ": " + e.getMessage());
                    }
                }
                System.out.printf("%s: run %d of %d done%n", judge.name(), run, RUNS);
            }
        }

        String markdown = report.toMarkdown(setup(judges));
        Path target = Path.of("target");
        Files.createDirectories(target);
        Files.writeString(target.resolve("factcheck-report.md"), markdown);
        Files.writeString(target.resolve("factcheck-predictions.csv"), report.toCsv());

        System.out.println();
        System.out.println(markdown);
        System.out.println("Report written to target/factcheck-report.md and target/factcheck-predictions.csv");
    }

    // ---------------------------------------------------------------- helpers

    private static ChatModel ollama(OllamaApi api, String model, int numPredict) {
        return OllamaChatModel.builder()
                .ollamaApi(api)
                .options(OllamaChatOptions.builder()
                        .model(model)
                        .temperature(0.0)
                        .numPredict(numPredict)
                        .build())
                .build();
    }

    /** One untimed call so model loading time doesn't count as judge latency. */
    private static void warmUp(Judge judge) {
        try {
            judge.evaluator().evaluate(new EvaluationRequest(
                    List.of(new Document("The sky is blue.")), "The sky is blue."));
        }
        catch (Exception e) {
            System.out.println("Warm-up failed for " + judge.name() + ": " + e.getMessage());
        }
    }

    private static long elapsedMs(long startNanos) {
        return Duration.ofNanos(System.nanoTime() - startNanos).toMillis();
    }

    /** Returns the raw JSON from Ollama's /api/tags, or null if Ollama isn't running. */
    private static String installedModels() {
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
            HttpRequest request = HttpRequest.newBuilder(URI.create(BASE_URL + "/api/tags"))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            return response.statusCode() == 200 ? response.body() : null;
        }
        catch (Exception e) {
            return null;
        }
    }

    private static boolean isInstalled(String tagsJson, String model) {
        String compact = tagsJson.replace(" ", "");
        return compact.contains("\"name\":\"" + model + "\"")
                || (!model.contains(":") && compact.contains("\"name\":\"" + model + ":latest\""));
    }

    private static Map<String, String> setup(List<Judge> judges) {
        Map<String, String> setup = new LinkedHashMap<>();
        setup.put("Date", LocalDate.now().toString());
        setup.put("Spring AI", System.getProperty("spring-ai.version", "see pom.xml"));
        setup.put("Ollama", BASE_URL);
        judges.forEach(j -> setup.put(j.name(), "`" + j.model() + "`"));
        setup.put("Java", System.getProperty("java.version"));
        setup.put("OS", System.getProperty("os.name") + " " + System.getProperty("os.arch"));
        setup.put("CPU cores", String.valueOf(Runtime.getRuntime().availableProcessors()));
        setup.put("GPU / RAM", "_fill in by hand_");
        return setup;
    }
}
