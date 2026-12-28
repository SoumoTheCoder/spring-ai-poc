# Who Checks the Fact-Checker?

A small proof of concept that compares AI "judges" for catching hallucinations in
[Spring AI](https://docs.spring.io/spring-ai/reference/) tests. Everything runs locally
through [Ollama](https://ollama.com), on an ordinary laptop with no dedicated GPU.

📖 **Read the full write-up on Medium:** https://medium.com/@soumya.chatterjee8914/who-checks-the-fact-checker-hallucination-judges-for-spring-ai-on-an-ordinary-laptop-5266038b6ccb?postPublishedType=initial

## What it does

The project sends 37 labelled claims to four judge setups and checks whether each judge
can tell true claims from hallucinations. The claims are about **Northwind Outfitters**,
a made-up retailer, so no model can answer from memory.

| Judge | How it is wired in Spring AI |
|---|---|
| Bespoke-MiniCheck, whole answer | `FactCheckingEvaluator.forBespokeMinicheck(...)` |
| Bespoke-MiniCheck, per sentence | `SentenceLevelEvaluator` checks one sentence at a time |
| IBM Granite Guardian | `GraniteGuardianGroundednessEvaluator` (custom evaluator) |
| Llama 3.1 8B | `FactCheckingEvaluator.builder(...)` with a one-word prompt |

## Results from one run

Run on a 13th Gen Intel Core i5-1345U laptop (Windows 11, integrated graphics), Spring AI 2.1.1.

| Judge | Accuracy | Hallucinations caught | False alarms | Median time per check |
|---|---|---|---|---|
| Llama 3.1 8B | 100.0% | 21 of 21 | 0 of 16 | 3.2 s |
| Bespoke-MiniCheck, whole answer | 97.3% | 21 of 21 | 1 of 16 | 2.5 s |
| Bespoke-MiniCheck, per sentence | 97.3% | 21 of 21 | 1 of 16 | 2.1 s |
| Granite Guardian | 83.8% | 18 of 21 | 3 of 16 | 13.3 s |

> These numbers come from a single run on a small, hand-written dataset. Treat them as
> illustrative, not as a benchmark. Your results will vary with hardware and model versions.

## Quick start

You need **Java 17+**, **Maven 3.9+** and **[Ollama](https://ollama.com/download)**.

```bash
# 1. Pull the judge models (any you skip are skipped in the run)
ollama pull bespoke-minicheck
ollama pull granite3-guardian:8b
ollama pull llama3.1:8b

# 2. Run the benchmark
mvn test
```

Results are written to:

- `target/factcheck-report.md`: summary tables
- `target/factcheck-predictions.csv`: every individual verdict

### Options

```bash
mvn test -Druns=3                      # repeat each judge to measure consistency
mvn test -Dmodel.general=qwen2.5:7b    # try a different general-purpose model
mvn test -Dollama.baseUrl=http://host:11434
```

## Project structure

```
src/test/java/com/example/factcheck/
├── FactCheckBenchmarkTest.java               # runs every judge and writes the report
├── FactCheckDataset.java                     # the 37 labelled claims
├── FactCheckCase.java                        # one labelled claim
├── SentenceLevelEvaluator.java               # per-sentence wrapper
├── GraniteGuardianGroundednessEvaluator.java # Granite Guardian as a Spring AI Evaluator
└── BenchmarkReport.java                      # metrics, Markdown and CSV output
```

## Add your own claims

Open `FactCheckDataset.java` and add a line to the list:

```java
yes("C38", PARAPHRASE, REFUND_POLICY, "Your true claim here."),
no("C39", NUMERIC_ERROR, REFUND_POLICY, "Your false claim here."),
```

Claims from your own app's real answers make the results far more meaningful.

## Good to know

- **Model licenses differ.** Bespoke-MiniCheck-7B is licensed **CC BY-NC 4.0** (non-commercial
  use only). Granite Guardian is Apache 2.0. Llama 3.1 uses the Llama 3.1 Community License.
  Check each license before using a model at work.
- **Granite Guardian on Ollama** is version 3.0, and its prompt format on Ollama was not
  confirmed, so its results may reflect this setup rather than the model itself.
- **Spring AI version.** Written for Spring AI 2.1.1. Some class names differ in 1.x.

## References

- Tang, Laban and Durrett, [MiniCheck: Efficient Fact-Checking of LLMs on Grounding Documents](https://arxiv.org/abs/2404.10774), EMNLP 2024
- [LLM-AggreFact leaderboard](https://llm-aggrefact.github.io/)
- [Spring AI Evaluators documentation](https://docs.spring.io/spring-ai/reference/evaluation/evaluators.html)
- [Ollama blog: Reduce hallucinations with Bespoke-Minicheck](https://ollama.com/blog/reduce-hallucinations-with-bespoke-minicheck)
- [IBM Granite Guardian documentation](https://www.ibm.com/granite/docs/models/guardian)

## Contributing

Issues and pull requests are welcome, especially new test claims, other judge models,
and results from different hardware.
