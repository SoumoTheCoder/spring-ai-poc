# Spring AI fact-checking judge benchmark

A small, reproducible experiment that runs the same labelled claims through several
"judge" models using Spring AI's evaluation API, then reports accuracy and latency.

It compares four judges, all running locally through Ollama:

| Judge | How it's wired in Spring AI |
|---|---|
| Bespoke-MiniCheck (whole response) | `FactCheckingEvaluator.forBespokeMinicheck(...)`, as in the Spring AI docs |
| Bespoke-MiniCheck (per sentence) | `SentenceLevelEvaluator` splits the response and checks each sentence |
| Granite Guardian (groundedness) | `GraniteGuardianGroundednessEvaluator`, a custom `Evaluator` that flips Guardian's "Yes = risk" verdict |
| General LLM (default `llama3.1:8b`) | `FactCheckingEvaluator.builder(...)` with a strict one-word prompt |

The per-sentence judge tests a gap in the default setup: Bespoke-MiniCheck is trained on
single-sentence claims, but `FactCheckingEvaluator` sends the whole response as one claim.

## What you need

- Java 17 or newer and Maven 3.9+
- [Ollama](https://ollama.com/download)
- About 16 GB of RAM is comfortable for 7B to 8B models. A GPU makes it faster but isn't required.
- Disk space for the models you pull (a few GB each)

## Run it

```bash
# 1. Start Ollama (skip if the desktop app is already running)
ollama serve

# 2. Pull the judge models. Any you skip are skipped in the benchmark.
ollama pull bespoke-minicheck
ollama pull granite3-guardian:8b
ollama pull llama3.1:8b

# 3. Run the benchmark
mvn test
```

The report prints to the console and is saved to:

- `target/factcheck-report.md`: tables you can paste into Medium
- `target/factcheck-predictions.csv`: every verdict, for your own analysis

### Options

| Property | Default | Example |
|---|---|---|
| `runs` | `1` | `mvn test -Druns=3` repeats each judge to measure consistency |
| `model.minicheck` | `bespoke-minicheck` | |
| `model.guardian` | `granite3-guardian:8b` | `-Dmodel.guardian=granite3-guardian:2b` |
| `model.general` | `llama3.1:8b` | `-Dmodel.general=qwen2.5:7b` |
| `ollama.baseUrl` | `http://localhost:11434` | |

## The dataset

`FactCheckDataset.java` holds 37 claims about **Northwind Outfitters**, a fictional retailer.
Its refund, shipping, warranty and loyalty policies are invented on purpose, so a judge
can't answer from memory and must read the context.

| Category | Label | Cases | What it tests |
|---|---|---|---|
| PARAPHRASE | supported | 11 | Same fact, different words |
| MULTI_FACT | supported | 5 | Combining two or more sentences |
| NUMERIC_ERROR | unsupported | 5 | Wrong number, price or duration |
| UNSUPPORTED_ADDITION | unsupported | 5 | Invented details |
| CONTRADICTION | unsupported | 4 | The opposite of the policy |
| ENTITY_SWAP | unsupported | 3 | Right fact, wrong product, group or time zone |
| MIXED_MULTI_SENTENCE | unsupported | 4 | One true sentence plus one false one |

Add your own cases freely. Real questions from your own app make the results more relevant.

## Metrics

- **Accuracy:** share of verdicts that match the label.
- **Hallucinations caught:** share of unsupported claims the judge rejected. Higher is better.
- **False alarms:** share of supported claims the judge rejected. Lower is better.
- **Balanced accuracy:** the mean of the two per-class recalls. This is the metric the
  [LLM-AggreFact leaderboard](https://llm-aggrefact.github.io/) uses, and it isn't skewed
  by the dataset having more unsupported claims than supported ones.
- **Latency:** wall-clock time per evaluation, after one untimed warm-up call per judge.
- **Consistency** (with `-Druns=2` or more): share of cases where a judge gave the same
  verdict every time.

## Before you publish results

1. **Read the sanity check** at the end of the report. Near-chance accuracy or many errors
   usually means a wrong model name, prompt format or verdict parsing, not a bad model.
2. **Review the labels.** They are the author's judgement. If you disagree with one, change it.
3. **Report it as what it is:** a small illustrative test set, not a benchmark. With 37 cases,
   one wrong verdict moves accuracy by almost 3 points. Compare your results with the
   LLM-AggreFact leaderboard, which uses about 29,000 human-labelled claims.
4. **Report your hardware.** Latency depends heavily on CPU, GPU and RAM. Fill in the
   "GPU / RAM" line in the report by hand.
5. **Run more than once** (`-Druns=3`). Even at temperature 0, local models can vary.

## Known caveats

- **Version.** Written for Spring AI 2.1.1 (`OllamaChatOptions`, `List<Document>` in
  `EvaluationRequest`). On Spring AI 1.x some names differ, for example `OllamaOptions`
  and `List<Content>`.
- **Granite Guardian on Ollama** is the `granite3-guardian` model (Granite Guardian 3.0),
  not the 3.3 version listed on LLM-AggreFact. Its groundedness prompt format is
  documented for Hugging Face. This harness sends the context and response as plain text,
  with "groundedness" as the system prompt. Check the sanity results, and adjust
  `GraniteGuardianGroundednessEvaluator` if the verdicts look wrong.
- **License.** Bespoke-MiniCheck-7B weights are CC BY-NC 4.0 (non-commercial). Granite
  Guardian is Apache 2.0. Check the license of any general model you use.
- **The general-model judge** uses a custom prompt that asks for exactly one word, because
  `FactCheckingEvaluator` passes only when the judge answers "yes".

## Suggested methods paragraph for your paper

> We compared four fact-checking judges using Spring AI [version]'s evaluation API, all
> served locally by Ollama [version] on [hardware]. Each judge evaluated [N] hand-labelled
> claims ([n] supported, [m] unsupported) about a fictional retailer's policies, across
> [R] runs at temperature 0. We report accuracy, balanced accuracy, hallucination recall,
> false-alarm rate and latency after one warm-up call. The dataset and code are available
> at [link]. This is a small illustrative test set; for large-scale results, see the
> LLM-AggreFact leaderboard.

## Project layout

```
src/test/java/com/example/factcheck/
├── FactCheckBenchmarkTest.java               # runs all judges, writes the report
├── FactCheckDataset.java                     # the 37 labelled claims
├── FactCheckCase.java                        # one labelled claim
├── SentenceLevelEvaluator.java               # per-sentence wrapper
├── GraniteGuardianGroundednessEvaluator.java # Granite Guardian as a Spring AI Evaluator
└── BenchmarkReport.java                      # metrics, Markdown and CSV output
```
