# Project Context
Java 17 console application: an Emergency Medical & Disaster Dispatch Engine for a CpE 211 (Data Structures and Algorithms) final project.

## Core Data Structures (ALL Implemented From Scratch)
1. **Weighted Undirected Graph (`AdjacencyListGraph`)**:
   - Adjacency list representation supporting vertex addition, undirected edge addition, dynamic edge-weight updates (updating both directions), and edge removal.
   - Shortest-path routing via **Dijkstra's algorithm** from an incident node to find the nearest available unit.
2. **Indexed Binary Heap (`IndexedMinHeap` / `IndexedMaxHeap`)**:
   - Array-based binary heap with an internal position-index map supporting $O(\log n)$ `insert`, `extract`, and `updateKey` (`decreaseKey`/`increaseKey`).
   - Used both inside Dijkstra's algorithm and for incident triage prioritization.
3. **Hash Table (`ChainingHashTable<K, V>`)**:
   - Separate chaining with linked buckets and automatic dynamic resizing (re-hashing when load factor > 0.75) for $O(1)$ expected tracking/lookup of active units and incidents by ID.

## Hard Rules & Constraints
- **Zero Built-in Collections for Core Logic**: NEVER use `java.util.PriorityQueue`, `HashMap`, `HashSet`, `TreeMap`, `TreeSet`, `LinkedList`, or `ArrayList` for graph, heap, or hash table internals. Use primitive arrays, custom node classes, and custom dynamic arrays if needed.
- **Edge Validation**: Reject negative edge weights (`weight < 0`) by throwing `IllegalArgumentException`. Zero-weight edges (`weight == 0`) are valid and must be supported.
- **Unreachable Destinations**: Dijkstra must explicitly handle disconnected components and return a clear `"no route"` result (never silently fail or return `Integer.MAX_VALUE` as a valid distance).
- **Explainable Code**: Keep implementations modular, clean, and well-commented. Every line, pointer/reference, and complexity bound must be straightforward to trace during a live oral "Break & Fix" defense.
- **Workflow Discipline**: Do one task at a time. Do not modify files not explicitly named in the current prompt.

## Repository Layout
- `src/` — Application entry point, domain models (`Unit`, `Incident`), and from-scratch data structures
- `tests/` — Standalone unit tests, edge-case tests, synthetic workload generator, and benchmark runner
- `README.md` — Setup, build, test, and benchmark run instructions
- `ARCHITECTURE.md` — Two competing architectural proposals, critique, and Big-O time/space analysis
- `BENCHMARK.md` — Runtime and memory benchmarks vs. naive baselines ($N \ge 10,000$) and complexity trend analysis
- `PROMPTS.md` — Log of key agent prompts, debugging loops, and corrected/rejected agent suggestions