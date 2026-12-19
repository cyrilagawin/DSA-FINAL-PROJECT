# Emergency Medical & Disaster Dispatch Engine
CpE 211 (Data Structures and Algorithms) Final Project.

A Java 17 dispatch engine built from scratch for **CpE 211 (Data Structures and Algorithms)** with zero built-in Java collections (`PriorityQueue`, `HashMap`, `ArrayList`, etc.) used in core data structures.

## Overview

The engine models a road network, prioritizes active emergency incidents, tracks unit and incident state, and routes the nearest available response unit to the highest-priority incident. It was developed using a 4-phase agentic workflow documented in `ARCHITECTURE.md`, `BENCHMARK.md`, and `PROMPTS.md`.

### Core Features & Guarantees
- **From-Scratch Data Structures:** Implemented solely with primitive arrays and custom node classes.
- **Weighted Undirected Road Graph:** Supports adding, updating, and removing bidirectional edges, allows zero-weight edges (`0.0`), and rejects negative or `NaN` weights with `IllegalArgumentException` without mutating existing state.
- **Explicit Unreachable Handling:** Dijkstra's shortest-path routing returns an explicit `"no route"` `PathResult` (`hasRoute() == false`, distance `Double.POSITIVE_INFINITY`) when a destination is disconnected or no available unit can reach an incident.
- **Indexed Binary Heaps:** Supports $O(\log N)$ insertion, extraction, key updates (`decreaseKey` / `increaseKey` / `updateKey`), and removal by ID via position-map tracking.
- **Separate-Chaining Hash Table:** Supports automatic rehashing when load factor exceeds `0.75` and uses sign-bit masking (`hash & 0x7fffffff`) so negative `hashCode()` values (including `Integer.MIN_VALUE`) are safe.

## Repository Structure

All core Java source files live directly in a flat `src/` directory (no subpackages).

```text
.
├── src/
│   ├── PathResult.java            # Explicit routing result ("no route" or distance + path)
│   ├── AdjacencyListGraph.java    # Undirected adjacency list + Dijkstra routing
│   ├── IndexedMinHeap.java        # Array-based indexed min-heap for Dijkstra
│   ├── IndexedMaxHeap.java        # Array-based indexed max-heap for incident triage
│   ├── ChainingHashTable.java     # Generic separate-chaining hash table
│   ├── Unit.java                  # Response unit domain model
│   ├── Incident.java              # Emergency incident domain model
│   └── DispatchEngine.java        # Coordinator linking graph, heaps, and hash tables
├── tests/
│   ├── EngineTestRunner.java      # 16 standalone unit & edge-case tests (-ea)
│   └── BenchmarkRunner.java       # Phase 3 benchmarks (Design A vs. naive baselines)
├── run_tests.bat                  # Windows batch script to compile and run suites
├── ARCHITECTURE.md                # Phase 1 design comparison & trade-off analysis
├── BENCHMARK.md                   # Phase 3 empirical performance & memory report
├── PROMPTS.md                     # Agentic workflow prompt & verification log
└── README.md                      # Project overview (this file)
```

## Build & Run

Requires **JDK 17+** (verified on Java `22.0.1`).

### Using Windows Batch Script (`run_tests.bat`)
```bat
run_tests.bat          :: Compile and run both unit tests and benchmarks
run_tests.bat unit     :: Compile and run only unit & edge-case tests (-ea)
run_tests.bat bench    :: Compile and run only performance benchmarks
```

### Manual Commands (`javac` / `java`)
```bash
# Compile
javac -d out src/*.java tests/EngineTestRunner.java tests/BenchmarkRunner.java

# Run unit & edge-case tests (16/16 passing with assertions enabled)
java -ea -cp out EngineTestRunner

# Run Phase 3 performance benchmarks
java -cp out BenchmarkRunner
```

## Testing & Benchmark Summary

- **Unit & Edge-Case Suite (`tests/EngineTestRunner.java`):** Covers undirected edge insert/update/remove, zero-weight edges, negative-weight rejection, disconnected `"no route"` handling, min/max heap percolation and `updateKey`/`removeById`, hash collisions via separate chaining, resizing/rehashing (`> 0.75`), sign-bit masking, and end-to-end dispatch. **16 passed, 0 failed.**
- **Benchmark Highlights (`tests/BenchmarkRunner.java` at $N = 25{,}000$, see `BENCHMARK.md`):**
  - **Routing** (`AdjacencyListGraph` + `IndexedMinHeap` vs. linear-scan Dijkstra): **60.533x** query speedup (`10.563 ms/query` vs. `639.408 ms/query`).
  - **Incident Prioritization** (`IndexedMaxHeap` vs. unsorted-array max-PQ): **115.776x** total speedup (`4.252 ms` vs. `492.279 ms`).
  - **Entity State Tracking** (`ChainingHashTable` vs. linear-scan array table): **758.214x** total speedup (`3.399 ms` vs. `2,576.866 ms`).

## Documentation
- **`ARCHITECTURE.md`** — Competing Design A vs. Design B evaluation and Big-O justification.
- **`BENCHMARK.md`** — Full Phase 3 methodology, raw median tables ($N = 1{,}000$ to $25{,}000$), memory deltas, and scaling analysis.
- **`PROMPTS.md`** — Log of prompts, summaries, and corrections across the workflow.