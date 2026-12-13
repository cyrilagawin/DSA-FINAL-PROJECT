# Architecture & Trade-Off Analysis

**Domain:** Emergency Medical & Disaster Response Dispatch Engine (Java 17 Console Application)  
**Core Components:** Weighted Undirected Graph (Adjacency List), Indexed Binary Heap, and Separate-Chaining Hash Table  
**Constraint:** All core data structures and algorithms are implemented from scratch in `src/` without using `java.util.PriorityQueue`, `HashMap`, `HashSet`, `TreeMap`, `TreeSet`, `LinkedList`, or `ArrayList`.

---

## 1. Domain Problem & System Constraints

The engine dispatches emergency response units (ambulances, fire trucks, rescue teams) across an undirected city road network to incoming incident tickets.

* **Routing Network (`AdjacencyListGraph`):** Locations/intersections are modeled as dense vertex indices ($0 \dots V-1$), and undirected road segments ($E$) are weighted by travel cost (minutes). Both endpoint lists are updated together on weight modifications and edge removals. Negative weights (`weight < 0`) are strictly rejected (`IllegalArgumentException`), while zero-weight edges (`weight == 0`) are supported. Unreachable destinations return an explicit `"no route"` result.
* **Incident Prioritization (`IndexedMaxHeap`):** Incoming emergency tickets are prioritized by computed dispatch urgency (with deterministic tie-breakers) so the highest-priority incident is extracted in $O(\log I)$ time.
* **Entity State Tracking (`ChainingHashTable<K, V>`):** Active response units and open incident records are tracked by unique ID to verify availability, mutate status (`IDLE`, `EN_ROUTE`, `ON_SCENE`), and prevent duplicate dispatches.

**Notation:**
* $V$ = graph vertices (locations)
* $E$ = undirected edges (roads)
* $d(v)$ = degree of vertex $v$
* $I$ = active incidents in the priority queue
* $U$ = tracked entities of a given type (units or incidents)
* $B$ = hash table bucket count

---

## 2. Competing Data Structure Architectures

### Design A: Throughput-Optimized Indexed Engine (Selected)

#### Component Breakdown
1. **Routing (`AdjacencyListGraph` + Dijkstra with `IndexedMinHeap`):**
   * Vertex-indexed array of adjacency list heads; each node stores `(neighborId, weight, next)` and is inserted into both endpoints' lists for undirected edges.
   * `updateEdgeWeight(u, v, w)` and `removeEdge(u, v)` validate inputs ($w \ge 0$) and update/unlink both directions.
   * Single-source Dijkstra runs from the incident vertex using `dist[]`, `prev[]`, `visited[]`, and an `IndexedMinHeap` keyed by tentative distance with an internal position map (`pos[vertexId] -> heapIndex`) for in-place $O(\log V)$ `decreaseKey`.
2. **Incident Prioritization (`IndexedMaxHeap`):**
   * Array-backed binary max-heap storing parallel arrays (`ids[]`, `priorities[]`) plus a position map (`pos[id] -> heapIndex`, `-1` if absent).
   * Supports $O(1)$ `peekMax`, $O(\log I)$ `insert`, `extractMax`, `increaseKey`/`decreaseKey` (reprioritization), and `removeById`.
3. **Entity/State Tracking (`ChainingHashTable<K, V>`):**
   * Separate-chaining hash tables (`UnitId -> UnitRecord` and `IncidentId -> IncidentRecord`) backed by an array of singly linked bucket nodes `(key, value, next)`.
   * Computes bucket index via `(hash(key) & 0x7fffffff) % B` (avoiding `Math.abs(Integer.MIN_VALUE)` overflow) and dynamically resizes/rehashes when load factor $U / B > 0.75$.

#### Honest Weaknesses (Design A)
* **Linear-degree edge updates:** Updating or removing an undirected edge requires scanning both adjacency lists in $O(d(u) + d(v))$ time.
* **Hash collision worst case:** Adversarial or poorly distributed keys can degrade single-bucket operations to $O(U)$.
* **Amortized resize pauses:** Re-hashing all $U$ entries when $U / B > 0.75$ causes occasional $O(U)$ latency spikes.
* **ID-domain memory coupling:** If an array-backed `pos[]` map is used for sparse/large incident IDs, space scales with `IdRange` unless compacted or backed by the custom hash table.
* **Pointer/index invariant complexity:** Maintaining bidirectional `pos[]` mappings alongside heap swaps requires strict discipline during live modifications.

---

### Design B: Array-Scanned PQ & Self-Balancing BST Engine (Alternative)

#### Component Breakdown
1. **Routing (`AdjacencyListGraph` + Dijkstra with Unsorted Dynamic-Array Min-PQ):**
   * Same undirected adjacency list representation.
   * Dijkstra frontier uses an unsorted dynamic array of `(vertexId, dist)` entries: `insert` and `decreaseKey` append or update in place in $O(1)$ without a position map, while `extractMin` performs a linear scan over the frontier and removes via swap-with-last.
2. **Incident Prioritization (Sorted Dynamic Array Max-PQ):**
   * Dynamic array maintained in ascending priority order (highest urgency at the tail).
   * `peekMax` and `extractMax` read/pop the tail in $O(1)$, while `insert`, `removeById`, and reprioritization locate the target and shift elements in $O(I)$ time.
3. **Entity/State Tracking (`AVLTree<K, V>`):**
   * Self-balancing binary search trees (`UnitId -> UnitRecord`, `IncidentId -> IncidentRecord`) storing `(key, value, height, left, right)` nodes.
   * Enforces height balance $|h_L - h_R| \le 1$ via LL, RR, LR, and RL rotations, guaranteeing $O(\log U)$ lookup, insertion, and deletion plus sorted key iteration.

#### Honest Weaknesses (Design B)
* **Quadratic Dijkstra scaling:** Unsorted-array `extractMin` yields $O(V^2 + E)$ routing time, which degrades rapidly on large sparse city networks compared to $O((V + E)\log V)$.
* **Shift-heavy incident churn:** Sorted-array insertions and priority updates cost $O(I)$ due to element shifting, and arbitrary ID lookup requires an $O(I)$ scan.
* **AVL deletion & rotation fragility:** Height tracking and double rotations (especially on node deletion) carry higher bug risk during a live oral "Break & Fix" modification.
* **Memory & cache overhead:** Every AVL node allocates separate `left`, `right`, and `height` fields, increasing heap footprint and pointer-chasing cache misses at $N \ge 10,000$.

---

## 3. Big-O Time & Space Complexity Comparison

| Operation | Design A (Indexed Heaps + Chained Hash Table) | Design B (Unsorted/Sorted Arrays + AVL Tree) |
| :--- | :--- | :--- |
| **Graph Insert (Vertex / Edge)** | Vertex: $O(1)$ amortized<br>Edge: $O(1)$ prepend / $O(d(u)+d(v))$ duplicate check | Vertex: $O(1)$ amortized<br>Edge: $O(1)$ prepend / $O(d(u)+d(v))$ duplicate check |
| **Edge Weight Update / Removal** | $O(d(u) + d(v))$ time, $O(1)$ auxiliary space | $O(d(u) + d(v))$ time, $O(1)$ auxiliary space |
| **Shortest-Path Routing (Dijkstra)** | $O((V + E)\log V)$ time, $O(V)$ working space | $O(V^2 + E)$ time, $O(V)$ working space |
| **Incident Enqueue (`insert`)** | $O(\log I)$ worst-case | $O(I)$ worst-case (element shifting) |
| **Incident Next (`peekMax` / `extractMax`)** | `peekMax`: $O(1)$ \| `extractMax`: $O(\log I)$ | `peekMax`: $O(1)$ \| `extractMax`: $O(1)$ |
| **Incident Reprioritize / ID Lookup** | $O(1)$ ID lookup via `pos[]`, $O(\log I)$ sift | $O(I)$ linear scan + element shift |
| **Entity State Insert (`put`)** | $O(1)$ expected ($O(U)$ on resize/collision) | $O(\log U)$ guaranteed worst-case |
| **Entity State Lookup (`get`)** | $O(1)$ expected ($O(U)$ worst-case) | $O(\log U)$ guaranteed worst-case |
| **Total Auxiliary Space** | Graph: $O(V + E)$<br>Dijkstra: $O(V)$<br>Incident Heap: $O(I)$ (or $O(I + \text{IdRange})$)<br>Hash Tables: $O(B + U)$ | Graph: $O(V + E)$<br>Dijkstra: $O(V)$<br>Sorted Array: $O(I)$<br>AVL Trees: $O(U)$ (node + 2 refs + height) |

---

## 4. Critique & Final Selection Justification

**Selected Architecture:** **Design A**

1. **Scalability at $N \ge 10,000$:** Design B's $O(V^2 + E)$ Dijkstra scan and $O(I)$ sorted-array shifts become major bottlenecks as network size and incident volume grow. Design A achieves $O((V + E)\log V)$ routing and $O(\log I)$ heap maintenance.
2. **Fast State Verification During Dispatch:** Selecting the nearest available unit requires checking unit availability across candidate vertices. Separate chaining provides $O(1)$ expected lookup without tree-traversal overhead.
3. **Design Refinement from Phase 1 Critique:** To eliminate Design A's `IdRange` memory vulnerability for arbitrary incident IDs (e.g., non-contiguous or string IDs), `IndexedMaxHeap<K>` will store its `K -> heapIndex` position map inside our custom `ChainingHashTable<K, Integer>` (retaining $O(1)$ expected index updates and $O(I)$ space), while Dijkstra's vertex heap will use a dense `int[V]` position array since vertex IDs are strictly $0 \dots V-1$.
4. **Oral Defense Traceability:** Separate chaining bucket lists and array-based binary heap parent/child index formulas (`(i - 1) / 2`, `2 * i + 1`, `2 * i + 2`) are straightforward to trace and modify live without complex AVL double-rotation edge cases.
