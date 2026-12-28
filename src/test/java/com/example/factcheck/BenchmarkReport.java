package com.example.factcheck;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.TreeMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Collects every judge's verdicts and turns them into a Markdown report and a CSV file.
 * Plain Java on purpose: no Spring dependency, so it is easy to read and reuse.
 */
public final class BenchmarkReport {

    public record Prediction(String judge, int run, FactCheckCase testCase, Boolean pass,
                             long latencyMs, String feedback, String error) {

        boolean isError() {
            return error != null || pass == null;
        }

        boolean isCorrect() {
            return !isError() && pass == testCase.supported();
        }
    }

    record Stats(double accuracy, double balancedAccuracy, double hallucinationsCaught,
                 double falseAlarms, double meanLatency, long p95Latency, int errors, double consistency) {
    }

    private final List<FactCheckCase> cases;
    private final int runs;
    private final List<String> judges = new ArrayList<>();
    private final List<Prediction> predictions = new ArrayList<>();

    public BenchmarkReport(List<FactCheckCase> cases, int runs) {
        this.cases = List.copyOf(cases);
        this.runs = runs;
    }

    public void record(String judge, int run, FactCheckCase testCase, Boolean pass,
                       long latencyMs, String feedback, String error) {
        if (!judges.contains(judge)) {
            judges.add(judge);
        }
        predictions.add(new Prediction(judge, run, testCase, pass, latencyMs, feedback, error));
    }

    // ---------------------------------------------------------------- metrics

    Stats stats(String judge) {
        List<Prediction> all = forJudge(judge);
        List<Prediction> ok = all.stream().filter(p -> !p.isError()).toList();

        double accuracy = ratio(ok, Prediction::isCorrect);
        List<Prediction> unsupported = ok.stream().filter(p -> !p.testCase().supported()).toList();
        List<Prediction> supported = ok.stream().filter(p -> p.testCase().supported()).toList();
        double caught = ratio(unsupported, p -> !p.pass());          // recall on hallucinations
        double supportedRecall = ratio(supported, Prediction::pass); // supported claims accepted
        double falseAlarms = Double.isNaN(supportedRecall) ? Double.NaN : 1.0 - supportedRecall;
        double balanced = (Double.isNaN(caught) || Double.isNaN(supportedRecall))
                ? Double.NaN : (caught + supportedRecall) / 2.0;

        List<Long> latencies = ok.stream().map(Prediction::latencyMs).sorted().toList();
        double mean = latencies.stream().mapToLong(Long::longValue).average().orElse(Double.NaN);
        long p95 = latencies.isEmpty() ? -1 : latencies.get(Math.max(0, (int) Math.ceil(0.95 * latencies.size()) - 1));

        return new Stats(accuracy, balanced, caught, falseAlarms, mean, p95,
                all.size() - ok.size(), consistency(judge));
    }

    /** Share of cases where the judge gave the same verdict in every run. */
    private double consistency(String judge) {
        if (runs < 2) {
            return Double.NaN;
        }
        Map<String, Set<Boolean>> verdicts = new HashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        for (Prediction p : forJudge(judge)) {
            if (p.isError()) {
                continue;
            }
            verdicts.computeIfAbsent(p.testCase().id(), k -> new HashSet<>()).add(p.pass());
            counts.merge(p.testCase().id(), 1, Integer::sum);
        }
        long stable = cases.stream()
                .filter(c -> counts.getOrDefault(c.id(), 0) == runs && verdicts.get(c.id()).size() == 1)
                .count();
        return (double) stable / cases.size();
    }

    // ---------------------------------------------------------------- output

    public String toMarkdown(Map<String, String> setup) {
        StringBuilder md = new StringBuilder();
        long supportedCount = cases.stream().filter(FactCheckCase::supported).count();

        md.append("# Fact-checking judge benchmark\n\n## Setup\n\n");
        setup.forEach((key, value) -> md.append("- **").append(key).append(":** ").append(value).append('\n'));
        md.append("- **Dataset:** ").append(cases.size()).append(" hand-labelled claims (")
                .append(supportedCount).append(" supported, ").append(cases.size() - supportedCount)
                .append(" unsupported)\n");
        md.append("- **Runs per judge:** ").append(runs).append("\n\n");

        md.append("## Overall results\n\n");
        md.append("| Judge | Accuracy | Balanced accuracy | Hallucinations caught | False alarms | Mean latency (ms) | p95 latency (ms) | Errors |");
        md.append(runs > 1 ? " Consistency |\n" : "\n");
        md.append("|---|---|---|---|---|---|---|---|");
        md.append(runs > 1 ? "---|\n" : "\n");
        for (String judge : judges) {
            Stats s = stats(judge);
            md.append("| ").append(judge)
                    .append(" | ").append(pct(s.accuracy()))
                    .append(" | ").append(pct(s.balancedAccuracy()))
                    .append(" | ").append(pct(s.hallucinationsCaught()))
                    .append(" | ").append(pct(s.falseAlarms()))
                    .append(" | ").append(Double.isNaN(s.meanLatency()) ? "n/a" : String.format(Locale.ROOT, "%.0f", s.meanLatency()))
                    .append(" | ").append(s.p95Latency() < 0 ? "n/a" : s.p95Latency())
                    .append(" | ").append(s.errors());
            md.append(runs > 1 ? " | " + pct(s.consistency()) + " |\n" : " |\n");
        }
        md.append("\n*Hallucinations caught* = unsupported claims the judge rejected (higher is better). ")
                .append("*False alarms* = supported claims the judge rejected (lower is better). ")
                .append("*Balanced accuracy* is the mean of the two per-class recalls, the metric LLM-AggreFact reports. ")
                .append("Latency excludes one warm-up call per judge.\n\n");

        md.append("## Accuracy by category\n\n| Category | Cases |");
        judges.forEach(j -> md.append(' ').append(j).append(" |"));
        md.append("\n|---|---|");
        judges.forEach(j -> md.append("---|"));
        md.append('\n');
        for (FactCheckCase.Category category : FactCheckCase.Category.values()) {
            long count = cases.stream().filter(c -> c.category() == category).count();
            if (count == 0) {
                continue;
            }
            md.append("| ").append(category).append(" | ").append(count).append(" |");
            for (String judge : judges) {
                List<Prediction> inCategory = forJudge(judge).stream()
                        .filter(p -> !p.isError() && p.testCase().category() == category).toList();
                md.append(' ').append(pct(ratio(inCategory, Prediction::isCorrect))).append(" |");
            }
            md.append('\n');
        }

        md.append("\n## Hallucinations that slipped through\n\n");
        appendCaseList(md, p -> !p.testCase().supported() && Boolean.TRUE.equals(p.pass()));
        md.append("\n## False alarms\n\n");
        appendCaseList(md, p -> p.testCase().supported() && Boolean.FALSE.equals(p.pass()));

        md.append("\n## Sanity check\n\n");
        for (String judge : judges) {
            Stats s = stats(judge);
            boolean suspicious = s.errors() > predictionsPerJudge() / 10
                    || (!Double.isNaN(s.balancedAccuracy()) && s.balancedAccuracy() < 0.6);
            md.append("- **").append(judge).append(":** ")
                    .append(suspicious
                            ? "results look unusual (many errors or near-chance accuracy). Check the model name, prompt format and verdict parsing before publishing."
                            : "no configuration problems detected.")
                    .append('\n');
        }
        return md.toString();
    }

    public String toCsv() {
        StringBuilder csv = new StringBuilder(
                "judge,run,case_id,category,expected_supported,judge_pass,correct,latency_ms,feedback,error\n");
        for (Prediction p : predictions) {
            csv.append(String.join(",",
                    csvCell(p.judge()),
                    String.valueOf(p.run()),
                    p.testCase().id(),
                    p.testCase().category().name(),
                    String.valueOf(p.testCase().supported()),
                    p.pass() == null ? "" : String.valueOf(p.pass()),
                    p.isError() ? "" : String.valueOf(p.isCorrect()),
                    String.valueOf(p.latencyMs()),
                    csvCell(p.feedback()),
                    csvCell(p.error()))).append('\n');
        }
        return csv.toString();
    }

    // ---------------------------------------------------------------- helpers

    private void appendCaseList(StringBuilder md, Predicate<Prediction> filter) {
        for (String judge : judges) {
            Map<String, Long> ids = forJudge(judge).stream()
                    .filter(filter)
                    .collect(Collectors.groupingBy(p -> p.testCase().id(), TreeMap::new, Collectors.counting()));
            String list = ids.isEmpty() ? "none"
                    : ids.entrySet().stream()
                            .map(e -> runs > 1 ? e.getKey() + " (" + e.getValue() + "/" + runs + " runs)" : e.getKey())
                            .collect(Collectors.joining(", "));
            md.append("- **").append(judge).append(":** ").append(list).append('\n');
        }
    }

    private List<Prediction> forJudge(String judge) {
        return predictions.stream().filter(p -> p.judge().equals(judge)).toList();
    }

    private int predictionsPerJudge() {
        return cases.size() * runs;
    }

    private static double ratio(List<Prediction> list, Predicate<Prediction> condition) {
        return list.isEmpty() ? Double.NaN : (double) list.stream().filter(condition).count() / list.size();
    }

    private static String pct(double value) {
        return Double.isNaN(value) ? "n/a" : String.format(Locale.ROOT, "%.1f%%", value * 100);
    }

    private static String csvCell(String value) {
        if (value == null) {
            return "";
        }
        String flat = value.replace('\n', ' ').replace('\r', ' ');
        return "\"" + flat.replace("\"", "\"\"") + "\"";
    }
}
