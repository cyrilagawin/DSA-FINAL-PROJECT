# Agentic Workflow & Prompt Log (OpenCode)

**Project**: CpE 211 Final Project: emergency dispatch engine (graph + heap + hash table)

**Main Agent**: OpenCode in VS Code, model Big Pickle (free-tier)

**Other AI use**: I also used Gemini to help draft and improve the prompt for better accuracy and lesser error and bug fixes along the way; and double-checking the main agent's output for efficiency, and to prepare proper wording structure with ARCHITECTURE.md and BENCHMARK.md. 

**Modes**: OpenCode Plan mode = read-only, analysis only. Build mode = can edit files. Frst use plan mode, the switched to Build mode after reviewing and approving the intended function of the code.

## Phase 0: Setup Phase
Created AGENTS.md in the project root with the project context, the hard rules (no PriorityQueue, HashMap, HashSet, TreeMap, or any library replacing core logic; reject negative weights; "no route" for unreachable nodes), and the project layout.

--- 

## Phase 1: Architectural Planning & Trade-off Analysis

### Entry 1.1 — Two Competing Architectures & Big-O Trade-Off Analysis

* **Agent Role:** Software Architect (Consultant)

* **Prompt Sent to OpenCode:**

  > Read AGENTS.md. Act as a software architect. Propose TWO competing architectures for this dispatch engine, as two separate sections.
  > Design A: adjacency list + binary max-heap for incidents + chained hash table for entity tracking.
  > Design B: pick a genuinely different alternative for the priority queue and the entity tracking (e.g., sorted list or unsorted array + AVL tree).
  > For each design, give: (1) exact data structure for each component, (2) Big-O time AND space for insert, lookup, edge-weight update, and shortest-path routing, (3) honest weaknesses. Do not write code yet. Do not pick a winner. Output as markdown.

* **Summary of OpenCode Result:**

  * Proposed **Design A** (Undirected Adjacency List + Indexed Min-Heap Dijkstra + Indexed Binary Max-Heap + Separate-Chaining Hash Tables) vs. **Design B** (Undirected Adjacency List + Unsorted-Array Min-PQ Dijkstra + Sorted Dynamic-Array Max-PQ + AVL Trees).

  * Provided Big-O time/space tables contrasting Design A's $O((V + E)\log V)$ routing and $O(1)$ expected lookups against Design B's $O(V^2 + E)$ Dijkstra scans, $O(I)$ sorted-array shifts, and $O(\log U)$ AVL tree operations.

* **Student Critique & Corrections:**

  1. **Architecture Selection:** Selected Design A in `ARCHITECTURE.md` for superior routing scalability at $N \ge 10,000$ and simpler oral-defense traceability compared to AVL deletion rotations.

  2. **Sparse ID Memory Fix:** OpenCode flagged that an array-backed `pos[]` map consumes $O(I + \text{IdRange})$ space for sparse incident IDs; refined the design to back arbitrary ID lookups with `ChainingHashTable<K, Integer>` ($O(I)$ space) while using a dense `int[V]` array for `0..V-1` vertex IDs.

  3. **Negative HashCode Guardrail:** Replaced OpenCode's `abs(hash(key)) mod B` formula with `(hash & 0x7fffffff) % B` so `Integer.MIN_VALUE` does not cause an out-of-bounds index.

## Phase 2: Test-Driven Implementation

---

### Entry 2.1 — Fail-First Standalone Unit & Edge-Case Test Suite (Option A)

* **Agent Role:** QA / Test Engineer (Pair Programmer)

* **Prompt Sent to OpenCode:**

  > Read AGENTS.md and ARCHITECTURE.md. Create a standalone Java 17 test suite in `tests/EngineTestRunner.java` (plain assertions, no external JUnit JARs) covering undirected graph operations, zero-weight edges, negative-weight rejection (`IllegalArgumentException`), disconnected `"no route"` results, indexed min/max heap percolation and `updateKey`/`removeById`, separate-chaining hash collisions, load-factor resizing (`> 0.75`), sign-bit masking, and end-to-end dispatch. Do not write `src/` yet.

* **Summary of OpenCode Result:**

  * Generated `tests/EngineTestRunner.java` with 16 standalone assertion tests covering every required brief edge case plus minimal observability hooks (`capacity()`, `bucketIndexForTest()`, `bucketSizeForTest()`) for verifying collision chaining and rehashing.

* **Student Critique & Corrections:**

  * **Directory / Package Mismatch Caught:** OpenCode initially assumed `package dispatch;` (`src/dispatch/*.java`) and `package tests;`, whereas the project layout requires flat source files directly inside `src/` without subdirectories. Flagged this before implementing `src/` so the package declarations and imports would be stripped.

### Entry 2.2 — Flat `src/` Implementation & Passing Test Verification

* **Agent Role:** Implementation Pair Programmer

* **Prompt Sent to OpenCode:**

  > Read AGENTS.md, ARCHITECTURE.md, and tests/EngineTestRunner.java. Place all Java source files directly in `src/` (NO `src/dispatch/` subdirectory and NO `package dispatch;` declaration). Remove `package tests;` / `import dispatch.*;` from `tests/EngineTestRunner.java` as needed. Implement `PathResult`, `AdjacencyListGraph`, `IndexedMinHeap`, `IndexedMaxHeap`, `ChainingHashTable<K, V>`, `Unit`, `Incident`, and `DispatchEngine` from scratch, then compile and run with `java -ea`.

* **Summary of OpenCode Result:**

  * Implemented all 8 classes directly in `src/` using only primitive arrays and custom node classes (zero `java.util` collection replacements).

  * Added `Double.isNaN(weight)` validation alongside `weight < 0.0` rejection, and fixed an internally inconsistent distance expectation (`9.0` via `0-3-4` instead of `7.0`) in `EngineTestRunner`'s end-to-end test.

  * Compiled cleanly on Java 17 and passed all **16/16** tests with `-ea` enabled (`Exit code: 0`).

--- 

## Phase 3: Adversarial Benchmarking & Profiling

### Entry 3.1 — Benchmark Plan (Planning Mode)

* **Agent Role:** Performance / Benchmarking Planner

* **Prompt Sent to OpenCode:**

  > Read AGENTS.md, ARCHITECTURE.md, and our existing classes in src/. We are starting Phase 3 (Adversarial Benchmarking & Profiling) — PLANNING ONLY. Do NOT create or modify any files yet. Propose a benchmark plan for comparing Design A against naive baselines across N = 1,000, 5,000, 10,000, and 25,000, covering N definitions, deterministic synthetic generation, baseline comparisons (routing, prioritization, entity tracking), warm-up/timing/memory methodology, and Markdown table output.

* **Summary of OpenCode Result:**

  * Proposed a deterministic benchmark plan using fixed seed `20261212` and a local xorshift PRNG across $N \in \{1{,}000,\; 5{,}000,\; 10{,}000,\; 25{,}000\}$ with pre-timing correctness cross-checks, warm-up + measured rounds, `System.nanoTime()` medians, approximate heap deltas, and Markdown tables.

* **Student Critique & Corrections:**

  * Approved the plan after reviewing workload definitions, fairness controls, and scaling query counts ($Q$) for large-$N$ routing so the $O(V^2 + E)$ baseline finishes within reasonable runtime.

### Entry 3.2 — Benchmark Implementation & Execution (Build Mode)

* **Agent Role:** Performance Benchmark Engineer

* **Prompt Sent to OpenCode:**

  > Proceed now with the plan. Create ONLY `tests/BenchmarkRunner.java`. Do NOT modify any files in `src/` or `tests/EngineTestRunner.java`. Implement the approved synthetic workload generator, naive baselines, warm-up + measurement harness, and Markdown table printer for N = 1,000, N = 5,000, N = 10,000, and N = 25,000 (explicitly printing what $N$ represents, plus wall-clock time in ms, approximate memory, and speedup ratios). Compile and run `tests/BenchmarkRunner.java` and report the full output.

* **Summary of OpenCode Result:**

  * Implemented `tests/BenchmarkRunner.java` with the deterministic generator and all three naive baselines, fixed an initial tie-order checksum issue during testing to validate descending order, uniqueness, and key invariants, and ran the suite on Java `22.0.1` (Windows 10 `amd64`) with exit code `0`.

  * Measured substantial speedups for Design A at $N = 25{,}000$: **60.533x** on routing queries (`10.563 ms/query` vs. `639.408 ms/query`), **115.776x** total speedup on incident prioritization (`4.252 ms` vs. `492.279 ms`), and **758.214x** total speedup on entity tracking (`3.399 ms` vs. `2576.866 ms`), with modest extra heap deltas for indexing/chaining structures.

* **Student Critique & Corrections:**

  * Verified that `src/` and `tests/EngineTestRunner.java` remained untouched, documented all results in `BENCHMARK.md`, and noted to clean up any leftover empty `tests/BenchMarker.java` stub file.


### Entry 3.3 — Benchmark Summary Result (Written in Gemini, not OpenCode)

**Prompt / Action**: Synthesized the Phase 3 benchmark console output from `tests/BenchmarkRunner.java` into `BENCHMARK.md`.

**Summary of Execution**:
- **Routing (`AdjacencyListGraph` + `IndexedMinHeap` vs. linear-scan Dijkstra):** At $N = 1,000 \to 25,000$ ($E = 4V$), Design A scaled from `0.205 ms/query` to `10.563 ms/query`, while the $O(V^2 + E)$ baseline jumped from `0.546 ms/query` to `639.408 ms/query` (**2.662x → 60.533x speedup**).
- **Incident Prioritization (`IndexedMaxHeap` vs. unsorted-array max-PQ):** Total churn time ($N$ inserts, $N/5$ updates, extract-all) scaled from `0.405 ms` to `4.252 ms` for Design A vs. `1.110 ms` to `492.279 ms` for the baseline (**2.738x → 115.776x speedup**).
- **Entity State Tracking (`ChainingHashTable` vs. linear-scan array table):** Total workload ($N$ puts, $N$ lookups 80/20, $N/10$ updates, $N/10$ removes) scaled from `0.471 ms` to `3.399 ms` for Design A vs. `4.251 ms` to `2,576.866 ms` for the baseline (**9.019x → 758.214x speedup**).
- **Artifacts Updated/Created:** `BENCHMARK.md` (full tables, methodology, and Big-O trend analysis), `PROMPTS.md` (Phase 3 log entries), and `run_tests.bat` (batch runner supporting `run_tests.bat`, `run_tests.bat unit`, and `run_tests.bat bench`).
- **Conclusion:** Empirical timings align with theoretical bounds ($O((V+E)\log V)$, $O(N\log N)$, and $O(1)$ expected vs. $O(V^2)$ / $O(N^2)$ baselines), trading modest extra memory for indexed position maps, bucket arrays, and node wrappers.


