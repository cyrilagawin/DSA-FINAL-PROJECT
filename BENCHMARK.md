# Phase 3 Benchmark Report: Design A vs. Naive Baselines

---

## 1. Scale Parameter ($N$) & Workload Definitions

In all experiments, $N \in \{1{,}000,\; 5{,}000,\; 10{,}000,\; 25{,}000\}$ serves as the primary scale parameter:

| Component | Scale Parameter ($N$) | Derived Workload Sizes | Synthetic Workload & Operations |
| :--- | :--- | :--- | :--- |
| **Routing** (`AdjacencyListGraph` + Dijkstra) | $N = V$ (graph vertices/locations) | $E = 4V$ undirected edges (sparse city graph, avg. degree $8$, ring backbone + random edges, $1\%$ zero-weight edges); $U_e = E/10$ weight updates; $Q$ shortest-path queries ($Q = 200$ at $N=1{,}000$; $50$ at $5{,}000$; $20$ at $10{,}000$; $5$ at $25{,}000$) | Build graph, apply $E/10$ valid non-negative weight updates, and run $Q$ `shortestPath(source, target)` queries on identical `(source, target)` pairs for both implementations. |
| **Incident Prioritization** (`IndexedMaxHeap`) | $N = I$ (queued incident items) | $N$ inserts (IDs `0..N-1`, random priorities), $N/5$ mixed reprioritization updates, $N$ extractions (`extractMax` until empty) | Insert all $N$ incidents, apply $N/5$ key updates, and drain the queue while checking descending order, uniqueness, and key consistency. |
| **Entity State Tracking** (`ChainingHashTable<K, V>`) | $N = T$ (tracked entity entries) | $N$ inserts (`put`), $N$ lookups (`get` / `containsKey`, $80\%$ hits / $20\%$ misses), $N/10$ existing-key updates, $N/10$ removals (`remove`) | String keys (`"U" + k`) with integer payloads to exercise hashing, separate chaining collisions, rehashing ($> 0.75$ load factor), updates, and removals. |

---

## 2. Measurement Methodology & Fairness Controls

* **Wall-Clock Timing:** Measured via `System.nanoTime()` and reported in milliseconds using **median** latency across measured rounds (1 warm-up + 3 measured rounds per case; 2 warm-up + 2 measured rounds for the slowest $N \ge 10{,}000$ routing cases).
* **Correctness Gate:** Before timing each workload, Design A and the corresponding test-only naive baseline (`LinearScanDijkstraGraph`, `UnsortedArrayMaxPQ`, `LinearScanTable`) are cross-checked on identical inputs to verify equivalent routing results/checksums, valid heap extraction invariants, and matching lookup results.
* **Memory Measurement:**
  * *Measured heap delta (MB, approx):* Computed from `Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()` around best-effort `System.gc()`. Treat these deltas as directional/approximate due to JVM GC timing and TLAB/region allocation behavior.
  * *Analytical footprint (64-bit compressed oops reference model):* Design A allocates ~`2E` edge nodes and working arrays of size $O(V)$ for Dijkstra, 3 arrays (`ids`, `keys`, `pos`) for indexed heaps, and a bucket array plus 1 linked node per entry for separate chaining. Linear-scan baselines avoid pointer/bucket overhead per element but scan $O(V)$ or $O(N)$ per operation.
* **Speedup Formula:** $\text{Speedup} = \text{Baseline Median Time} / \text{Design A Median Time}$ ($> 1.00\times$ indicates Design A is faster).

---

## 3. Benchmark Results

### 3.1 Routing: `AdjacencyListGraph` + `IndexedMinHeap` vs. Linear-Scan Dijkstra

| $N\ (V)$ | $E$ | $Q$ | Implementation | Build ms (median) | Updates ms (median) | Queries ms (median) | ms / query | Approx Heap Delta MB | Speedup vs. Baseline (Queries) |
| ---: | ---: | ---: | :--- | ---: | ---: | ---: | ---: | ---: | ---: |
| 1,000 | 4,000 | 200 | Design A (`IndexedMinHeap` Dijkstra) | 0.372 | 0.021 | 41.043 | 0.205 | 2.145 | 1.00x (baseline) |
| 1,000 | 4,000 | 200 | Baseline (linear-scan Dijkstra) | 0.331 | 0.022 | 109.269 | 0.546 | 2.907 | **2.662x** |
| 5,000 | 20,000 | 50 | Design A (`IndexedMinHeap` Dijkstra) | 1.015 | 0.129 | 51.070 | 1.021 | 1.691 | 1.00x (baseline) |
| 5,000 | 20,000 | 50 | Baseline (linear-scan Dijkstra) | 1.203 | 0.127 | 635.740 | 12.715 | 4.368 | **12.448x** |
| 10,000 | 40,000 | 20 | Design A (`IndexedMinHeap` Dijkstra) | 2.164 | 0.249 | 38.197 | 1.910 | 4.994 | 1.00x (baseline) |
| 10,000 | 40,000 | 20 | Baseline (linear-scan Dijkstra) | 2.233 | 0.248 | 800.470 | 40.024 | 3.749 | **20.956x** |
| 25,000 | 100,000 | 5 | Design A (`IndexedMinHeap` Dijkstra) | 27.353 | 0.996 | 52.815 | 10.563 | 9.123 | 1.00x (baseline) |
| 25,000 | 100,000 | 5 | Baseline (linear-scan Dijkstra) | 23.553 | 0.622 | 3197.040 | 639.408 | 7.859 | **60.533x** |

### 3.2 Incident Prioritization: `IndexedMaxHeap` vs. Unsorted-Array Max-PQ

| $N\ (I)$ | Implementation | Insert ms (median) | Update $N/5$ ms (median) | Extract-All ms (median) | Total ms (median) | Approx Heap Delta MB | Speedup vs. Baseline (Total) |
| ---: | :--- | ---: | ---: | ---: | ---: | ---: | ---: |
| 1,000 | Design A (`IndexedMaxHeap`) | 0.147 | 0.027 | 0.217 | 0.405 | 0.049 | 1.00x (baseline) |
| 1,000 | Baseline (unsorted-array max PQ) | 0.229 | 0.038 | 0.842 | 1.110 | 0.016 | **2.738x** |
| 5,000 | Design A (`IndexedMaxHeap`) | 0.394 | 0.072 | 1.032 | 1.508 | 0.083 | 1.00x (baseline) |
| 5,000 | Baseline (unsorted-array max PQ) | 3.193 | 0.695 | 16.810 | 20.722 | 0.060 | **13.739x** |
| 10,000 | Design A (`IndexedMaxHeap`) | 0.738 | 0.108 | 1.504 | 2.478 | 0.158 | 1.00x (baseline) |
| 10,000 | Baseline (unsorted-array max PQ) | 11.861 | 2.382 | 65.845 | 79.943 | 0.118 | **32.265x** |
| 25,000 | Design A (`IndexedMaxHeap`) | 0.741 | 0.108 | 3.378 | 4.252 | 0.394 | 1.00x (baseline) |
| 25,000 | Baseline (unsorted-array max PQ) | 68.290 | 24.552 | 401.564 | 492.279 | 0.296 | **115.776x** |

### 3.3 Entity State Tracking: `ChainingHashTable` vs. Linear-Scan Array Table

| $N\ (T)$ | Implementation | Put ms (median) | Lookup ms (median) | Update+Remove ms (median) | Total ms (median) | Approx Heap Delta MB | Speedup vs. Baseline (Total) |
| ---: | :--- | ---: | ---: | ---: | ---: | ---: | ---: |
| 1,000 | Design A (`ChainingHashTable`) | 0.325 | 0.123 | 0.048 | 0.471 | 0.064 | 1.00x (baseline) |
| 1,000 | Baseline (linear-scan array table) | 1.911 | 2.004 | 0.337 | 4.251 | 0.030 | **9.019x** |
| 5,000 | Design A (`ChainingHashTable`) | 0.714 | 0.515 | 0.107 | 1.361 | 0.278 | 1.00x (baseline) |
| 5,000 | Baseline (linear-scan array table) | 42.091 | 45.610 | 7.057 | 94.695 | 0.133 | **69.593x** |
| 10,000 | Design A (`ChainingHashTable`) | 0.984 | 1.109 | 0.203 | 2.365 | 0.544 | 1.00x (baseline) |
| 10,000 | Baseline (linear-scan array table) | 181.725 | 190.202 | 29.576 | 401.273 | 0.257 | **169.672x** |
| 25,000 | Design A (`ChainingHashTable`) | 1.545 | 1.500 | 0.303 | 3.399 | 1.541 | 1.00x (baseline) |
| 25,000 | Baseline (linear-scan array table) | 1092.516 | 1293.363 | 184.468 | 2576.866 | 0.636 | **758.214x** |

---

## 4. Complexity vs. Observed Scaling Analysis

1. **Routing ($O((V + E)\log V)$ vs. $O(V^2 + E)$):**
   * At $N = 1{,}000$, per-query time is already lower for Design A (`0.205 ms` vs. `0.546 ms`, `2.662x`), and by $N = 25{,}000$ it reaches `10.563 ms/query` vs. `639.408 ms/query` (`60.533x`).
   * The baseline's per-query cost grows roughly in proportion to $V$ ($0.546 \to 12.715 \to 40.024 \to 639.408\text{ ms}$ as $V$ increases $25\times$), matching quadratic vertex-selection overhead per shortest-path search. Build and edge-weight update times remain nearly identical between both because both use the same adjacency-list graph structure.
2. **Incident Prioritization ($O(\log I)$ vs. $O(I)$ per extract/update):**
   * Total runtime for Design A grows gently from `0.405 ms` ($N=1{,}000$) to `4.252 ms` ($N=25{,}000$)—roughly $10.5\times$ across a $25\times$ scale increase, consistent with $O(N \log N)$ total work.
   * The unsorted-array baseline grows super-linearly from `1.110 ms` to `492.279 ms` (`115.776x` slower at $N=25{,}000$) because each `extractMax` and key update scans the remaining array.
   * Memory trade-off: `IndexedMaxHeap` uses slightly more approximate heap memory (`0.394 MB` vs. `0.296 MB` at $N=25{,}000$) due to position tracking, which is negligible relative to the ~`488 ms` runtime savings.
3. **Entity State Tracking ($O(1)$ expected vs. $O(T)$ per lookup/insert/update/remove):**
   * Design A completes all $T$ puts, $T$ lookups, $T/10$ updates, and $T/10$ removes in `3.399 ms` at $N=25{,}000$, compared to `2576.866 ms` (`758.214x` slower) for the linear-scan baseline.
   * Because the baseline performs linear scans on each `put` (to check existing keys), `get`, update, and `remove`, its total cost scales quadratically with $T$ (~$25\times$ increase in $T$ produces ~$606\times$ increase in runtime from $N=1{,}000$ to $25{,}000$).
   * Memory trade-off: `ChainingHashTable` uses `1.541 MB` vs. `0.636 MB` (approx. heap delta) at $N=25{,}000$ because of bucket array slots and separate-chaining node objects, a clear time-for-space win for real-time dispatch lookups.