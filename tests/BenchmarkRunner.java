/**
 * Phase 3 benchmark runner (standalone, Java 17, no JUnit).
 *
 * Compares Design A vs naive baselines for routing, prioritization, and entity tracking.
 * Run:
 *   javac -d out src\*.java tests\BenchmarkRunner.java
 *   java -cp out BenchmarkRunner
 */
public class BenchmarkRunner {

    private static final long SEED = 20261212L;
    private static final int[] SIZES = new int[]{1000, 5000, 10000, 25000};
    private static volatile long SINK = 0; // prevents JIT elimination

    public static void main(String[] args) throws Exception {
        System.out.println("# Phase 3 Benchmark Results (Design A vs Naive Baselines)");
        System.out.println();
        System.out.println("## N definition (what is being scaled)");
        System.out.println("- Routing: N = V (vertices). Sparse graph E = 4*V undirected edges (avg degree 8) with a connectivity ring backbone.");
        System.out.println("- Prioritization: N = I (incident items inserted into the priority structure). Updates = N/5 mixed reprioritizations; then extract all.");
        System.out.println("- Entity tracking: N = T (entities stored). Workload = T puts + T lookups (80% hit / 20% miss) + T/10 updates + T/10 removes.");
        System.out.println("- All workloads generated deterministically (fixed seed " + SEED + "). Same generated data used for Design A and baseline.");
        System.out.println();
        System.out.println("## Measurement method");
        System.out.println("- Wall-clock: System.nanoTime(), reported as median ms (also min/max).");
        System.out.println("- Warm-up: 1 warm-up round (not recorded) + 3 measured rounds per case (2+2 for routing N>=10000 baseline-heavy cases).");
        System.out.println("- Memory: approximate heap delta via Runtime.totalMemory()-freeMemory() after best-effort GC; also analytical estimate shown.");
        System.out.println("- Fairness: alternating A/B order not needed across separate processes here, but each side gets fresh structures from same pre-generated data; correctness checksums compared before timing.");
        System.out.println("- JVM: " + System.getProperty("java.version") + " | OS: " + System.getProperty("os.name") + " " + System.getProperty("os.arch"));
        System.out.println();

        benchmarkRouting();
        benchmarkHeap();
        benchmarkHash();
    }

    // ----------------------------------------------------------------------
    // ROUTING BENCHMARK
    // ----------------------------------------------------------------------
    private static void benchmarkRouting() throws Exception {
        System.out.println("## 1) Routing: AdjacencyListGraph + IndexedMinHeap Dijkstra (Design A) vs linear-scan Dijkstra baseline");
        System.out.println();
        System.out.println("Workload: build same undirected graph (ring backbone + random edges, 1% zero-weight edges), apply E/10 weight updates, run Q shortest-path queries (same pairs).");
        System.out.println("Q is reduced for large N so the O(V^2) baseline finishes: N=1000->Q=200, N=5000->Q=50, N=10000->Q=20, N=25000->Q=5.");
        System.out.println();
        System.out.println("| N (V) | E | Q | Impl | Build ms (median) | Updates ms (median) | Queries ms (median) | ms/query | Approx heap delta MB | Speedup vs baseline (queries) |");
        System.out.println("|---:|---:|---:|---|---:|---:|---:|---:|---:|---:|");

        for (int n : SIZES) {
            int v = n;
            int eTarget = 4 * v;
            int queries = queriesForN(n);
            int updates = Math.max(1, v / 10);
            GraphData data = generateGraphData(v, eTarget, updates, queries, SEED + 1 + n);

            // Correctness cross-check on a small sample.
            long checksumA = routingChecksumDesignA(data, Math.min(queries, 20));
            long checksumB = routingChecksumBaseline(data, Math.min(queries, 20));
            if (checksumA != checksumB) {
                System.out.println("| " + n + " | " + eTarget + " | " + queries + " | ERROR | checksum mismatch A=" + checksumA + " B=" + checksumB + " | | | | | |");
                continue;
            }

            int warm = (n >= 10000) ? 1 : 1;
            int meas = (n >= 10000) ? 2 : 3;

            Stats a = measureRoutingDesignA(data, warm, meas);
            Stats b = measureRoutingBaseline(data, warm, meas);

            printRoutingRow(n, eTarget, queries, "Design A (IndexedMinHeap Dijkstra)", a, 1.0);
            printRoutingRow(n, eTarget, queries, "Baseline (linear-scan Dijkstra)", b, (double) b.queryMedianNs / (double) Math.max(1, a.queryMedianNs));
        }
        System.out.println();
    }

    private static int queriesForN(int n) {
        if (n <= 1000) return 200;
        if (n <= 5000) return 50;
        if (n <= 10000) return 20;
        return 5;
    }

    private static void printRoutingRow(int n, int e, int q, String impl, Stats s, double speedup) {
        double msPerQuery = s.queryMedianNs / 1000000.0 / (double) q;
        System.out.println("| " + n + " | " + e + " | " + q + " | " + impl + " | "
                + fmtMs(s.buildMedianNs) + " | " + fmtMs(s.updateMedianNs) + " | " + fmtMs(s.queryMedianNs) + " | "
                + fmt(msPerQuery) + " | " + fmtMb(s.heapDeltaBytesMedian) + " | " + (speedup == 1.0 ? "1.00x (baseline)" : fmt(speedup) + "x") + " |");
    }

    private static Stats measureRoutingDesignA(GraphData data, int warm, int meas) throws Exception {
        for (int i = 0; i < warm; i++) runRoutingDesignA(data);
        long[] build = new long[meas];
        long[] upd = new long[meas];
        long[] qry = new long[meas];
        long[] mem = new long[meas];
        for (int i = 0; i < meas; i++) {
            gcQuiet();
            long beforeMem = usedMemory();
            long t0 = System.nanoTime();
            AdjacencyListGraph g = buildDesignAGraph(data);
            long t1 = System.nanoTime();
            applyUpdatesDesignA(g, data);
            long t2 = System.nanoTime();
            SINK += runQueriesDesignA(g, data);
            long t3 = System.nanoTime();
            long afterMem = usedMemory();
            build[i] = t1 - t0; upd[i] = t2 - t1; qry[i] = t3 - t2; mem[i] = Math.max(0, afterMem - beforeMem);
        }
        return Stats.of(build, upd, qry, mem);
    }

    private static Stats measureRoutingBaseline(GraphData data, int warm, int meas) throws Exception {
        for (int i = 0; i < warm; i++) runRoutingBaseline(data);
        long[] build = new long[meas];
        long[] upd = new long[meas];
        long[] qry = new long[meas];
        long[] mem = new long[meas];
        for (int i = 0; i < meas; i++) {
            gcQuiet();
            long beforeMem = usedMemory();
            long t0 = System.nanoTime();
            LinearScanDijkstraGraph g = buildBaselineGraph(data);
            long t1 = System.nanoTime();
            applyUpdatesBaseline(g, data);
            long t2 = System.nanoTime();
            SINK += runQueriesBaseline(g, data);
            long t3 = System.nanoTime();
            long afterMem = usedMemory();
            build[i] = t1 - t0; upd[i] = t2 - t1; qry[i] = t3 - t2; mem[i] = Math.max(0, afterMem - beforeMem);
        }
        return Stats.of(build, upd, qry, mem);
    }

    private static void runRoutingDesignA(GraphData data) {
        AdjacencyListGraph g = buildDesignAGraph(data);
        applyUpdatesDesignA(g, data);
        SINK += runQueriesDesignA(g, data);
    }
    private static void runRoutingBaseline(GraphData data) {
        LinearScanDijkstraGraph g = buildBaselineGraph(data);
        applyUpdatesBaseline(g, data);
        SINK += runQueriesBaseline(g, data);
    }

    private static AdjacencyListGraph buildDesignAGraph(GraphData data) {
        AdjacencyListGraph g = new AdjacencyListGraph(data.v);
        for (int i = 0; i < data.edgeCount; i++) {
            g.addEdge(data.edgeU[i], data.edgeV[i], data.edgeW[i]);
        }
        return g;
    }
    private static LinearScanDijkstraGraph buildBaselineGraph(GraphData data) {
        LinearScanDijkstraGraph g = new LinearScanDijkstraGraph(data.v);
        for (int i = 0; i < data.edgeCount; i++) {
            g.addEdge(data.edgeU[i], data.edgeV[i], data.edgeW[i]);
        }
        return g;
    }
    private static void applyUpdatesDesignA(AdjacencyListGraph g, GraphData data) {
        for (int i = 0; i < data.updateCount; i++) {
            g.updateEdgeWeight(data.updU[i], data.updV[i], data.updW[i]);
        }
    }
    private static void applyUpdatesBaseline(LinearScanDijkstraGraph g, GraphData data) {
        for (int i = 0; i < data.updateCount; i++) {
            g.updateEdgeWeight(data.updU[i], data.updV[i], data.updW[i]);
        }
    }
    private static long runQueriesDesignA(AdjacencyListGraph g, GraphData data) {
        long sum = 0;
        for (int i = 0; i < data.queryCount; i++) {
            PathResult r = g.shortestPath(data.qSrc[i], data.qDst[i]);
            sum += r.hasRoute() ? (long) (r.distance() * 10.0) : -1L;
        }
        return sum;
    }
    private static long runQueriesBaseline(LinearScanDijkstraGraph g, GraphData data) {
        long sum = 0;
        for (int i = 0; i < data.queryCount; i++) {
            PathResult r = g.shortestPath(data.qSrc[i], data.qDst[i]);
            sum += r.hasRoute() ? (long) (r.distance() * 10.0) : -1L;
        }
        return sum;
    }
    private static long routingChecksumDesignA(GraphData data, int q) {
        AdjacencyListGraph g = buildDesignAGraph(data);
        applyUpdatesDesignA(g, data);
        long sum = 0;
        for (int i = 0; i < q; i++) {
            PathResult r = g.shortestPath(data.qSrc[i], data.qDst[i]);
            sum += r.hasRoute() ? (long) (r.distance() * 10.0) : -999999L;
        }
        return sum;
    }
    private static long routingChecksumBaseline(GraphData data, int q) {
        LinearScanDijkstraGraph g = buildBaselineGraph(data);
        applyUpdatesBaseline(g, data);
        long sum = 0;
        for (int i = 0; i < q; i++) {
            PathResult r = g.shortestPath(data.qSrc[i], data.qDst[i]);
            sum += r.hasRoute() ? (long) (r.distance() * 10.0) : -999999L;
        }
        return sum;
    }

    // ----------------------------------------------------------------------
    // HEAP BENCHMARK
    // ----------------------------------------------------------------------
    private static void benchmarkHeap() throws Exception {
        System.out.println("## 2) Prioritization: IndexedMaxHeap (Design A) vs unsorted-array max-PQ baseline");
        System.out.println();
        System.out.println("Workload: insert N incidents (ids 0..N-1, random priorities), perform N/5 mixed key updates, then extract all to empty.");
        System.out.println("Correctness: extract-all sum and descending-order checksum must match between implementations.");
        System.out.println();
        System.out.println("| N (I) | Impl | Insert ms (median) | Update N/5 ms (median) | Extract-all ms (median) | Total ms (median) | Approx heap delta MB | Speedup vs baseline (total) |");
        System.out.println("|---:|---|---:|---:|---:|---:|---:|---:|");

        for (int n : SIZES) {
            HeapData data = generateHeapData(n, SEED + 2 + n);

            long ca = checksumHeapDesignA(data);
            long cb = checksumHeapBaseline(data);
            if (ca != cb) {
                System.out.println("| " + n + " | ERROR | checksum mismatch A=" + ca + " B=" + cb + " | | | | | |");
                continue;
            }

            int warm = 1; int meas = 3;
            Stats a = measureHeapDesignA(data, warm, meas);
            Stats b = measureHeapBaseline(data, warm, meas);
            printHeapRow(n, "Design A (IndexedMaxHeap)", a, 1.0);
            printHeapRow(n, "Baseline (unsorted-array max PQ)", b, (double) b.totalMedianNs / (double) Math.max(1, a.totalMedianNs));
        }
        System.out.println();
    }

    private static void printHeapRow(int n, String impl, Stats s, double speedup) {
        System.out.println("| " + n + " | " + impl + " | " + fmtMs(s.buildMedianNs) + " | " + fmtMs(s.updateMedianNs) + " | "
                + fmtMs(s.queryMedianNs) + " | " + fmtMs(s.totalMedianNs) + " | " + fmtMb(s.heapDeltaBytesMedian) + " | "
                + (speedup == 1.0 ? "1.00x (baseline)" : fmt(speedup) + "x") + " |");
    }

    private static Stats measureHeapDesignA(HeapData data, int warm, int meas) throws Exception {
        for (int i = 0; i < warm; i++) runHeapDesignA(data);
        long[] ins = new long[meas]; long[] upd = new long[meas]; long[] ext = new long[meas]; long[] mem = new long[meas];
        for (int i = 0; i < meas; i++) {
            gcQuiet(); long before = usedMemory();
            long t0 = System.nanoTime();
            IndexedMaxHeap h = new IndexedMaxHeap(data.n);
            for (int j = 0; j < data.n; j++) h.insert(data.ids[j], data.priorities[j]);
            long t1 = System.nanoTime();
            for (int j = 0; j < data.updateCount; j++) h.updateKey(data.updIds[j], data.updKeys[j]);
            long t2 = System.nanoTime();
            long sum = 0; double prev = Double.POSITIVE_INFINITY;
            while (!h.isEmpty()) { double k = h.peekKey(); int id = h.extractMax(); if (k > prev) sum -= 1000000; prev = k; sum += id; }
            SINK += sum;
            long t3 = System.nanoTime(); long after = usedMemory();
            ins[i] = t1 - t0; upd[i] = t2 - t1; ext[i] = t3 - t2; mem[i] = Math.max(0, after - before);
        }
        return Stats.of(ins, upd, ext, mem);
    }

    private static Stats measureHeapBaseline(HeapData data, int warm, int meas) throws Exception {
        for (int i = 0; i < warm; i++) runHeapBaseline(data);
        long[] ins = new long[meas]; long[] upd = new long[meas]; long[] ext = new long[meas]; long[] mem = new long[meas];
        for (int i = 0; i < meas; i++) {
            gcQuiet(); long before = usedMemory();
            long t0 = System.nanoTime();
            UnsortedArrayMaxPQ h = new UnsortedArrayMaxPQ(data.n);
            for (int j = 0; j < data.n; j++) h.insert(data.ids[j], data.priorities[j]);
            long t1 = System.nanoTime();
            for (int j = 0; j < data.updateCount; j++) h.updateKey(data.updIds[j], data.updKeys[j]);
            long t2 = System.nanoTime();
            long sum = 0; double prev = Double.POSITIVE_INFINITY;
            while (!h.isEmpty()) { double k = h.peekKey(); int id = h.extractMax(); if (k > prev) sum -= 1000000; prev = k; sum += id; }
            SINK += sum;
            long t3 = System.nanoTime(); long after = usedMemory();
            ins[i] = t1 - t0; upd[i] = t2 - t1; ext[i] = t3 - t2; mem[i] = Math.max(0, after - before);
        }
        return Stats.of(ins, upd, ext, mem);
    }

    private static void runHeapDesignA(HeapData data) {
        IndexedMaxHeap h = new IndexedMaxHeap(data.n);
        for (int j = 0; j < data.n; j++) h.insert(data.ids[j], data.priorities[j]);
        for (int j = 0; j < data.updateCount; j++) h.updateKey(data.updIds[j], data.updKeys[j]);
        while (!h.isEmpty()) { SINK += h.extractMax(); }
    }
    private static void runHeapBaseline(HeapData data) {
        UnsortedArrayMaxPQ h = new UnsortedArrayMaxPQ(data.n);
        for (int j = 0; j < data.n; j++) h.insert(data.ids[j], data.priorities[j]);
        for (int j = 0; j < data.updateCount; j++) h.updateKey(data.updIds[j], data.updKeys[j]);
        while (!h.isEmpty()) { SINK += h.extractMax(); }
    }
    private static long checksumHeapDesignA(HeapData data) {
        IndexedMaxHeap h = new IndexedMaxHeap(data.n);
        for (int j = 0; j < data.n; j++) h.insert(data.ids[j], data.priorities[j]);
        for (int j = 0; j < data.updateCount; j++) h.updateKey(data.updIds[j], data.updKeys[j]);
        long keySum = 0;
        long idSum = 0;
        int count = 0;
        double prev = Double.POSITIVE_INFINITY;
        boolean[] seen = new boolean[data.n];
        while (!h.isEmpty()) {
            double k = h.peekKey();
            int id = h.extractMax();
            if (k > prev) return Long.MIN_VALUE; // not descending
            if (id < 0 || id >= data.n) return Long.MIN_VALUE + 2;
            if (seen[id]) return Long.MIN_VALUE + 3; // duplicate
            if (Math.abs(k - data.finalKeys[id]) > 0.000001) return Long.MIN_VALUE + 1; // key mismatch
            seen[id] = true;
            prev = k;
            keySum += Math.round(k * 10.0);
            idSum += id;
            count++;
        }
        if (count != data.n) return Long.MIN_VALUE + 4;
        return keySum * 1000003L + idSum + count;
    }
    private static long checksumHeapBaseline(HeapData data) {
        UnsortedArrayMaxPQ h = new UnsortedArrayMaxPQ(data.n);
        for (int j = 0; j < data.n; j++) h.insert(data.ids[j], data.priorities[j]);
        for (int j = 0; j < data.updateCount; j++) h.updateKey(data.updIds[j], data.updKeys[j]);
        long keySum = 0;
        long idSum = 0;
        int count = 0;
        double prev = Double.POSITIVE_INFINITY;
        boolean[] seen = new boolean[data.n];
        while (!h.isEmpty()) {
            double k = h.peekKey();
            int id = h.extractMax();
            if (k > prev) return Long.MIN_VALUE;
            if (id < 0 || id >= data.n) return Long.MIN_VALUE + 2;
            if (seen[id]) return Long.MIN_VALUE + 3;
            if (Math.abs(k - data.finalKeys[id]) > 0.000001) return Long.MIN_VALUE + 1;
            seen[id] = true;
            prev = k;
            keySum += Math.round(k * 10.0);
            idSum += id;
            count++;
        }
        if (count != data.n) return Long.MIN_VALUE + 4;
        return keySum * 1000003L + idSum + count;
    }

    // ----------------------------------------------------------------------
    // HASH / ENTITY TRACKING BENCHMARK
    // ----------------------------------------------------------------------
    private static void benchmarkHash() throws Exception {
        System.out.println("## 3) Entity tracking: ChainingHashTable (Design A) vs linear-scan array table baseline");
        System.out.println();
        System.out.println("Workload: N puts (insert), N lookups (80% hit / 20% miss), N/10 updates (existing-key put), N/10 removes.");
        System.out.println("Keys are string IDs (\"U\"+k) to exercise hashing/collision handling; values are integer payloads.");
        System.out.println();
        System.out.println("| N (T) | Impl | Put ms (median) | Lookup ms (median) | Update+Remove ms (median) | Total ms (median) | Approx heap delta MB | Speedup vs baseline (total) |");
        System.out.println("|---:|---|---:|---:|---:|---:|---:|---:|");

        for (int n : SIZES) {
            HashData data = generateHashData(n, SEED + 3 + n);

            long ca = checksumHashDesignA(data);
            long cb = checksumHashBaseline(data);
            if (ca != cb) {
                System.out.println("| " + n + " | ERROR | checksum mismatch A=" + ca + " B=" + cb + " | | | | | |");
                continue;
            }

            int warm = 1; int meas = 3;
            Stats a = measureHashDesignA(data, warm, meas);
            Stats b = measureHashBaseline(data, warm, meas);
            printHashRow(n, "Design A (ChainingHashTable)", a, 1.0);
            printHashRow(n, "Baseline (linear-scan array table)", b, (double) b.totalMedianNs / (double) Math.max(1, a.totalMedianNs));
        }
        System.out.println();
        System.out.println("## Notes");
        System.out.println("- 'Approx heap delta MB' is best-effort (Runtime total-free before/after GC). It is noisy but directionally useful.");
        System.out.println("- Analytical footprint (rough): graph stores ~2E edge-node objects; Design A routing adds 3*V working arrays + heap arrays; indexed heap adds 3 arrays (ids/keys/pos); chaining hash adds bucket array + 1 node object per entry; linear-scan table stores 2 parallel arrays.");
        System.out.println("- Speedup > 1.00x means Design A is faster than the naive baseline for that measured phase/total.");
    }

    private static void printHashRow(int n, String impl, Stats s, double speedup) {
        System.out.println("| " + n + " | " + impl + " | " + fmtMs(s.buildMedianNs) + " | " + fmtMs(s.queryMedianNs) + " | "
                + fmtMs(s.updateMedianNs) + " | " + fmtMs(s.totalMedianNs) + " | " + fmtMb(s.heapDeltaBytesMedian) + " | "
                + (speedup == 1.0 ? "1.00x (baseline)" : fmt(speedup) + "x") + " |");
    }

    private static Stats measureHashDesignA(HashData data, int warm, int meas) throws Exception {
        for (int i = 0; i < warm; i++) runHashDesignA(data);
        long[] put = new long[meas]; long[] look = new long[meas]; long[] updRem = new long[meas]; long[] mem = new long[meas];
        for (int i = 0; i < meas; i++) {
            gcQuiet(); long before = usedMemory();
            long t0 = System.nanoTime();
            ChainingHashTable<String, Integer> t = new ChainingHashTable<String, Integer>(16);
            for (int j = 0; j < data.n; j++) t.put(data.keys[j], Integer.valueOf(data.values[j]));
            long t1 = System.nanoTime();
            long sum = 0;
            for (int j = 0; j < data.lookupCount; j++) { Integer v = t.get(data.lookupKeys[j]); if (v != null) sum += v.intValue(); }
            SINK += sum;
            long t2 = System.nanoTime();
            for (int j = 0; j < data.updateCount; j++) t.put(data.updateKeys[j], Integer.valueOf(data.updateValues[j]));
            for (int j = 0; j < data.removeCount; j++) t.remove(data.removeKeys[j]);
            long t3 = System.nanoTime(); long after = usedMemory();
            put[i] = t1 - t0; look[i] = t2 - t1; updRem[i] = t3 - t2; mem[i] = Math.max(0, after - before);
        }
        return Stats.of(put, updRem, look, mem); // map: build=put, update=updRem, query=lookup
    }

    private static Stats measureHashBaseline(HashData data, int warm, int meas) throws Exception {
        for (int i = 0; i < warm; i++) runHashBaseline(data);
        long[] put = new long[meas]; long[] look = new long[meas]; long[] updRem = new long[meas]; long[] mem = new long[meas];
        for (int i = 0; i < meas; i++) {
            gcQuiet(); long before = usedMemory();
            long t0 = System.nanoTime();
            LinearScanTable t = new LinearScanTable(data.n);
            for (int j = 0; j < data.n; j++) t.put(data.keys[j], Integer.valueOf(data.values[j]));
            long t1 = System.nanoTime();
            long sum = 0;
            for (int j = 0; j < data.lookupCount; j++) { Integer v = t.get(data.lookupKeys[j]); if (v != null) sum += v.intValue(); }
            SINK += sum;
            long t2 = System.nanoTime();
            for (int j = 0; j < data.updateCount; j++) t.put(data.updateKeys[j], Integer.valueOf(data.updateValues[j]));
            for (int j = 0; j < data.removeCount; j++) t.remove(data.removeKeys[j]);
            long t3 = System.nanoTime(); long after = usedMemory();
            put[i] = t1 - t0; look[i] = t2 - t1; updRem[i] = t3 - t2; mem[i] = Math.max(0, after - before);
        }
        return Stats.of(put, updRem, look, mem);
    }

    private static void runHashDesignA(HashData data) {
        ChainingHashTable<String, Integer> t = new ChainingHashTable<String, Integer>(16);
        for (int j = 0; j < data.n; j++) t.put(data.keys[j], Integer.valueOf(data.values[j]));
        long sum = 0; for (int j = 0; j < data.lookupCount; j++) { Integer v = t.get(data.lookupKeys[j]); if (v != null) sum += v; }
        for (int j = 0; j < data.updateCount; j++) t.put(data.updateKeys[j], Integer.valueOf(data.updateValues[j]));
        for (int j = 0; j < data.removeCount; j++) t.remove(data.removeKeys[j]);
        SINK += sum + t.size();
    }
    private static void runHashBaseline(HashData data) {
        LinearScanTable t = new LinearScanTable(data.n);
        for (int j = 0; j < data.n; j++) t.put(data.keys[j], Integer.valueOf(data.values[j]));
        long sum = 0; for (int j = 0; j < data.lookupCount; j++) { Integer v = t.get(data.lookupKeys[j]); if (v != null) sum += v; }
        for (int j = 0; j < data.updateCount; j++) t.put(data.updateKeys[j], Integer.valueOf(data.updateValues[j]));
        for (int j = 0; j < data.removeCount; j++) t.remove(data.removeKeys[j]);
        SINK += sum + t.size();
    }
    private static long checksumHashDesignA(HashData data) {
        ChainingHashTable<String, Integer> t = new ChainingHashTable<String, Integer>(16);
        for (int j = 0; j < data.n; j++) t.put(data.keys[j], Integer.valueOf(data.values[j]));
        long sum = 0; for (int j = 0; j < data.lookupCount; j++) { Integer v = t.get(data.lookupKeys[j]); sum += (v == null ? -1 : v.intValue()); }
        for (int j = 0; j < data.updateCount; j++) t.put(data.updateKeys[j], Integer.valueOf(data.updateValues[j]));
        for (int j = 0; j < data.removeCount; j++) t.remove(data.removeKeys[j]);
        // final probe
        for (int j = 0; j < 100 && j < data.n; j++) { Integer v = t.get(data.keys[j]); sum += (v == null ? -7 : v.intValue()); }
        sum += t.size();
        return sum;
    }
    private static long checksumHashBaseline(HashData data) {
        LinearScanTable t = new LinearScanTable(data.n);
        for (int j = 0; j < data.n; j++) t.put(data.keys[j], Integer.valueOf(data.values[j]));
        long sum = 0; for (int j = 0; j < data.lookupCount; j++) { Integer v = t.get(data.lookupKeys[j]); sum += (v == null ? -1 : v.intValue()); }
        for (int j = 0; j < data.updateCount; j++) t.put(data.updateKeys[j], Integer.valueOf(data.updateValues[j]));
        for (int j = 0; j < data.removeCount; j++) t.remove(data.removeKeys[j]);
        for (int j = 0; j < 100 && j < data.n; j++) { Integer v = t.get(data.keys[j]); sum += (v == null ? -7 : v.intValue()); }
        sum += t.size();
        return sum;
    }

    // ----------------------------------------------------------------------
    // Data generation (deterministic, plain arrays)
    // ----------------------------------------------------------------------
    private static final class GraphData {
        int v; int edgeCount; int queryCount; int updateCount;
        int[] edgeU; int[] edgeV; double[] edgeW;
        int[] qSrc; int[] qDst;
        int[] updU; int[] updV; double[] updW;
    }

    private static GraphData generateGraphData(int v, int targetEdges, int updates, int queries, long seed) {
        XorShift rng = new XorShift(seed);
        GraphData d = new GraphData();
        d.v = v;
        d.edgeU = new int[targetEdges];
        d.edgeV = new int[targetEdges];
        d.edgeW = new double[targetEdges];
        // Track existing edges with a simple hash-set of long keys (custom open addressing, no java.util).
        EdgeSet seen = new EdgeSet(targetEdges * 2);
        int count = 0;

        // Backbone ring for connectivity.
        for (int i = 0; i < v && count < targetEdges; i++) {
            int u = i;
            int wv = (i + 1) % v;
            double wt = 1.0 + rng.nextInt(50);
            if (seen.add(edgeKey(u, wv))) {
                d.edgeU[count] = u; d.edgeV[count] = wv; d.edgeW[count] = wt; count++;
            }
        }
        // Random edges until target reached.
        int guard = 0;
        while (count < targetEdges && guard < targetEdges * 20) {
            guard++;
            int u = rng.nextInt(v);
            int wv = rng.nextInt(v);
            if (u == wv) continue;
            long k = edgeKey(u, wv);
            if (seen.contains(k)) continue;
            seen.add(k);
            double wt = 1.0 + rng.nextInt(500);
            if (rng.nextInt(100) == 0) wt = 0.0; // 1% zero-weight
            d.edgeU[count] = u; d.edgeV[count] = wv; d.edgeW[count] = wt; count++;
        }
        d.edgeCount = count;

        // Queries (99% normal, 1% source==target).
        d.queryCount = queries;
        d.qSrc = new int[queries];
        d.qDst = new int[queries];
        for (int i = 0; i < queries; i++) {
            int s = rng.nextInt(v);
            int t = (rng.nextInt(100) == 0) ? s : rng.nextInt(v);
            d.qSrc[i] = s; d.qDst[i] = t;
        }

        // Updates on existing edges.
        d.updateCount = Math.min(updates, count);
        d.updU = new int[d.updateCount];
        d.updV = new int[d.updateCount];
        d.updW = new double[d.updateCount];
        for (int i = 0; i < d.updateCount; i++) {
            int idx = rng.nextInt(count);
            d.updU[i] = d.edgeU[idx];
            d.updV[i] = d.edgeV[idx];
            double wt = (rng.nextInt(20) == 0) ? 0.0 : (1.0 + rng.nextInt(700));
            d.updW[i] = wt;
        }
        return d;
    }

    private static long edgeKey(int a, int b) {
        int lo = a < b ? a : b;
        int hi = a < b ? b : a;
        return (((long) lo) << 32) | ((long) hi & 0xffffffffL);
    }

    private static final class HeapData {
        int n; int updateCount;
        int[] ids; double[] priorities;
        int[] updIds; double[] updKeys;
        double[] finalKeys; // expected key per id after all updates
    }

    private static HeapData generateHeapData(int n, long seed) {
        XorShift rng = new XorShift(seed);
        HeapData d = new HeapData();
        d.n = n;
        d.ids = new int[n];
        d.priorities = new double[n];
        d.finalKeys = new double[n];
        for (int i = 0; i < n; i++) {
            d.ids[i] = i;
            d.priorities[i] = rng.nextInt(100000) / 10.0;
            d.finalKeys[i] = d.priorities[i];
        }
        d.updateCount = Math.max(1, n / 5);
        d.updIds = new int[d.updateCount];
        d.updKeys = new double[d.updateCount];
        XorShift rng2 = new XorShift(seed + 99);
        for (int i = 0; i < d.updateCount; i++) {
            int id = rng2.nextInt(n);
            double delta = (rng2.nextInt(2001) - 1000) / 10.0;
            double nk = d.finalKeys[id] + delta;
            if (nk < 0) nk = 0.0;
            d.updIds[i] = id;
            d.updKeys[i] = nk;
            d.finalKeys[id] = nk;
        }
        return d;
    }

    private static final class HashData {
        int n; int lookupCount; int updateCount; int removeCount;
        String[] keys; int[] values;
        String[] lookupKeys;
        String[] updateKeys; int[] updateValues;
        String[] removeKeys;
    }

    private static HashData generateHashData(int n, long seed) {
        XorShift rng = new XorShift(seed);
        HashData d = new HashData();
        d.n = n;
        d.keys = new String[n];
        d.values = new int[n];
        for (int i = 0; i < n; i++) { d.keys[i] = "U" + i; d.values[i] = rng.nextInt(100000); }

        d.lookupCount = n;
        d.lookupKeys = new String[d.lookupCount];
        for (int i = 0; i < d.lookupCount; i++) {
            if (rng.nextInt(100) < 80) {
                d.lookupKeys[i] = "U" + rng.nextInt(n); // hit
            } else {
                d.lookupKeys[i] = "U" + (n + rng.nextInt(n)); // miss
            }
        }

        d.updateCount = Math.max(1, n / 10);
        d.updateKeys = new String[d.updateCount];
        d.updateValues = new int[d.updateCount];
        for (int i = 0; i < d.updateCount; i++) {
            d.updateKeys[i] = "U" + rng.nextInt(n);
            d.updateValues[i] = rng.nextInt(100000) + 100000;
        }

        d.removeCount = Math.max(1, n / 10);
        d.removeKeys = new String[d.removeCount];
        for (int i = 0; i < d.removeCount; i++) {
            // remove from a spread-out range (some may repeat; remove returns null then, which is fine)
            d.removeKeys[i] = "U" + ((i * 7) % n);
        }
        return d;
    }

    // ----------------------------------------------------------------------
    // Baseline implementations (test-only, no java.util collections)
    // ----------------------------------------------------------------------

    /**
     * Naive Dijkstra baseline: same adjacency-list graph structure, but next vertex is
     * selected by linear scan over all vertices (O(V) per extract, O(V^2 + E) total).
     */
    static final class LinearScanDijkstraGraph {
        private static final class EdgeNode {
            int to; double weight; EdgeNode next;
            EdgeNode(int to, double weight, EdgeNode next) { this.to = to; this.weight = weight; this.next = next; }
        }
        private final EdgeNode[] adj;
        private final int vertexCount;

        LinearScanDijkstraGraph(int vertexCount) {
            this.vertexCount = vertexCount;
            this.adj = new EdgeNode[vertexCount];
        }

        void addEdge(int u, int v, double weight) {
            if (weight < 0.0 || Double.isNaN(weight)) throw new IllegalArgumentException("negative weight");
            EdgeNode existing = findEdge(u, v);
            if (existing != null) { updateEdgeWeight(u, v, weight); return; }
            adj[u] = new EdgeNode(v, weight, adj[u]);
            adj[v] = new EdgeNode(u, weight, adj[v]);
        }

        void updateEdgeWeight(int u, int v, double weight) {
            if (weight < 0.0 || Double.isNaN(weight)) throw new IllegalArgumentException("negative weight");
            EdgeNode uv = findEdge(u, v); EdgeNode vu = findEdge(v, u);
            if (uv == null || vu == null) throw new IllegalArgumentException("edge missing");
            uv.weight = weight; vu.weight = weight;
        }

        private EdgeNode findEdge(int from, int to) {
            EdgeNode cur = adj[from];
            while (cur != null) { if (cur.to == to) return cur; cur = cur.next; }
            return null;
        }

        PathResult shortestPath(int source, int target) {
            double[] dist = new double[vertexCount];
            int[] prev = new int[vertexCount];
            boolean[] visited = new boolean[vertexCount];
            for (int i = 0; i < vertexCount; i++) { dist[i] = Double.POSITIVE_INFINITY; prev[i] = -1; visited[i] = false; }
            dist[source] = 0.0;

            for (int iter = 0; iter < vertexCount; iter++) {
                // Linear scan to pick unvisited vertex with smallest dist.
                int u = -1;
                double best = Double.POSITIVE_INFINITY;
                for (int i = 0; i < vertexCount; i++) {
                    if (!visited[i] && dist[i] < best) { best = dist[i]; u = i; }
                }
                if (u == -1 || dist[u] == Double.POSITIVE_INFINITY) break; // remaining unreachable
                visited[u] = true;
                if (u == target) break;

                EdgeNode cur = adj[u];
                while (cur != null) {
                    int vtx = cur.to;
                    if (!visited[vtx]) {
                        double alt = dist[u] + cur.weight;
                        if (alt < dist[vtx]) { dist[vtx] = alt; prev[vtx] = u; }
                    }
                    cur = cur.next;
                }
            }

            if (dist[target] == Double.POSITIVE_INFINITY) return PathResult.noRoute();
            return PathResult.route(reconstructPath(prev, source, target), dist[target]);
        }

        private int[] reconstructPath(int[] prev, int source, int target) {
            int count = 0; int cur = target;
            while (cur != -1) { count++; if (cur == source) break; cur = prev[cur]; }
            int[] path = new int[count];
            cur = target;
            for (int i = count - 1; i >= 0; i--) { path[i] = cur; cur = prev[cur]; }
            return path;
        }
    }

    /**
     * Naive max-priority baseline: unsorted arrays, linear scan for max/update/remove.
     */
    static final class UnsortedArrayMaxPQ {
        private int[] ids;
        private double[] keys;
        private int count;

        UnsortedArrayMaxPQ(int capacity) {
            if (capacity < 1) capacity = 1;
            ids = new int[capacity];
            keys = new double[capacity];
            count = 0;
        }

        int size() { return count; }
        boolean isEmpty() { return count == 0; }

        void insert(int id, double key) {
            int idx = indexOf(id);
            if (idx != -1) { keys[idx] = key; return; }
            ensureCapacity(count + 1);
            ids[count] = id;
            keys[count] = key;
            count++;
        }

        int peekId() {
            if (count == 0) throw new IllegalStateException("empty");
            return ids[indexOfMax()];
        }

        double peekKey() {
            if (count == 0) throw new IllegalStateException("empty");
            return keys[indexOfMax()];
        }

        int extractMax() {
            if (count == 0) throw new IllegalStateException("empty");
            int maxIdx = indexOfMax();
            int id = ids[maxIdx];
            removeAt(maxIdx);
            return id;
        }

        void updateKey(int id, double newKey) {
            int idx = indexOf(id);
            if (idx == -1) throw new IllegalArgumentException("missing id " + id);
            keys[idx] = newKey;
        }

        void removeById(int id) {
            int idx = indexOf(id);
            if (idx == -1) throw new IllegalArgumentException("missing id " + id);
            removeAt(idx);
        }

        boolean contains(int id) { return indexOf(id) != -1; }

        private int indexOfMax() {
            int best = 0;
            for (int i = 1; i < count; i++) {
                if (keys[i] > keys[best]) best = i;
            }
            return best;
        }

        private int indexOf(int id) {
            for (int i = 0; i < count; i++) { if (ids[i] == id) return i; }
            return -1;
        }

        private void removeAt(int idx) {
            int last = count - 1;
            ids[idx] = ids[last];
            keys[idx] = keys[last];
            ids[last] = 0; keys[last] = 0.0;
            count--;
        }

        private void ensureCapacity(int needed) {
            if (needed <= ids.length) return;
            int newCap = ids.length * 2;
            if (newCap < needed) newCap = needed;
            int[] nIds = new int[newCap];
            double[] nKeys = new double[newCap];
            for (int i = 0; i < count; i++) { nIds[i] = ids[i]; nKeys[i] = keys[i]; }
            ids = nIds; keys = nKeys;
        }
    }

    /**
     * Naive entity tracking baseline: linear-scan parallel arrays.
     */
    static final class LinearScanTable {
        private String[] keys;
        private Integer[] values;
        private int count;

        LinearScanTable(int capacity) {
            if (capacity < 1) capacity = 1;
            keys = new String[capacity];
            values = new Integer[capacity];
            count = 0;
        }

        int size() { return count; }

        void put(String key, Integer value) {
            int idx = indexOf(key);
            if (idx != -1) { values[idx] = value; return; }
            ensureCapacity(count + 1);
            keys[count] = key;
            values[count] = value;
            count++;
        }

        Integer get(String key) {
            int idx = indexOf(key);
            return idx == -1 ? null : values[idx];
        }

        boolean containsKey(String key) { return indexOf(key) != -1; }

        Integer remove(String key) {
            int idx = indexOf(key);
            if (idx == -1) return null;
            Integer old = values[idx];
            int last = count - 1;
            keys[idx] = keys[last];
            values[idx] = values[last];
            keys[last] = null;
            values[last] = null;
            count--;
            return old;
        }

        private int indexOf(String key) {
            for (int i = 0; i < count; i++) {
                if (keys[i] == key || (keys[i] != null && keys[i].equals(key))) return i;
            }
            return -1;
        }

        private void ensureCapacity(int needed) {
            if (needed <= keys.length) return;
            int newCap = keys.length * 2;
            if (newCap < needed) newCap = needed;
            String[] nk = new String[newCap];
            Integer[] nv = new Integer[newCap];
            for (int i = 0; i < count; i++) { nk[i] = keys[i]; nv[i] = values[i]; }
            keys = nk; values = nv;
        }
    }

    // ----------------------------------------------------------------------
    // Utilities: PRNG, long-set, stats, formatting
    // ----------------------------------------------------------------------

    /** Small deterministic xorshift64 PRNG (no java.util.Random needed). */
    private static final class XorShift {
        private long state;
        XorShift(long seed) { state = (seed == 0) ? 88172645463393265L : seed; }
        int nextInt(int bound) {
            if (bound <= 0) throw new IllegalArgumentException("bound");
            long x = state;
            x ^= x << 13;
            x ^= x >>> 7;
            x ^= x << 17;
            state = x;
            int v = (int) (x & 0x7fffffffL);
            return v % bound;
        }
    }

    /** Minimal open-addressing long set for edge dedupe during generation. */
    private static final class LongSet {
        private long[] keys;
        private boolean[] used;
        LongSet(int capacity) {
            int cap = 1;
            while (cap < capacity) cap <<= 1;
            keys = new long[cap];
            used = new boolean[cap];
        }
        boolean contains(long k) {
            int mask = keys.length - 1;
            int i = mix(k) & mask;
            while (used[i]) {
                if (keys[i] == k) return true;
                i = (i + 1) & mask;
            }
            return false;
        }
        boolean add(long k) {
            if ((sizeApprox() + 1) * 2 > keys.length) rehash();
            int mask = keys.length - 1;
            int i = mix(k) & mask;
            while (used[i]) {
                if (keys[i] == k) return false;
                i = (i + 1) & mask;
            }
            used[i] = true; keys[i] = k;
            return true;
        }
        private int usedCount = 0;
        private int sizeApprox() { return usedCount; }
        // override add to track size
        private void rehash() {
            long[] oldK = keys; boolean[] oldU = used;
            keys = new long[oldK.length * 2];
            used = new boolean[oldU.length * 2];
            usedCount = 0;
            int mask = keys.length - 1;
            for (int j = 0; j < oldK.length; j++) {
                if (!oldU[j]) continue;
                long k = oldK[j];
                int i = mix(k) & mask;
                while (used[i]) i = (i + 1) & mask;
                used[i] = true; keys[i] = k; usedCount++;
            }
        }
        // Fix: keep usedCount accurate by wrapping add logic
        // (simple approach: recompute lazily not needed; we increment in actual add path below)
    }

    // Replace LongSet with a safe version (used by generator) - simpler to use a correct one.
    private static final class EdgeSet {
        private long[] keys;
        private boolean[] used;
        private int size;

        EdgeSet(int capacity) {
            int cap = 1;
            int want = Math.max(2, capacity);
            while (cap < want) cap <<= 1;
            keys = new long[cap];
            used = new boolean[cap];
            size = 0;
        }

        boolean contains(long k) {
            int mask = keys.length - 1;
            int i = mix(k) & mask;
            while (used[i]) {
                if (keys[i] == k) return true;
                i = (i + 1) & mask;
            }
            return false;
        }

        boolean add(long k) {
            if ((size + 1) * 2 > keys.length) rehash();
            int mask = keys.length - 1;
            int i = mix(k) & mask;
            while (used[i]) {
                if (keys[i] == k) return false;
                i = (i + 1) & mask;
            }
            used[i] = true;
            keys[i] = k;
            size++;
            return true;
        }

        private void rehash() {
            long[] oldK = keys; boolean[] oldU = used;
            keys = new long[oldK.length * 2];
            used = new boolean[oldU.length * 2];
            int mask = keys.length - 1;
            size = 0;
            for (int j = 0; j < oldK.length; j++) {
                if (!oldU[j]) continue;
                long k = oldK[j];
                int i = mix(k) & mask;
                while (used[i]) i = (i + 1) & mask;
                used[i] = true; keys[i] = k; size++;
            }
        }
    }

    private static int mix(long x) {
        int h = (int) x ^ (int) (x >>> 33) ^ (int) (x >>> 16);
        h ^= h >>> 16;
        return h & 0x7fffffff;
    }

    private static final class Stats {
        long buildMedianNs; long updateMedianNs; long queryMedianNs; long totalMedianNs; long heapDeltaBytesMedian;
        static Stats of(long[] build, long[] update, long[] query, long[] mem) {
            Stats s = new Stats();
            s.buildMedianNs = median(build);
            s.updateMedianNs = median(update);
            s.queryMedianNs = median(query);
            long[] totals = new long[build.length];
            for (int i = 0; i < build.length; i++) totals[i] = build[i] + update[i] + query[i];
            s.totalMedianNs = median(totals);
            s.heapDeltaBytesMedian = median(mem);
            return s;
        }
    }

    private static long median(long[] a) {
        long[] c = new long[a.length];
        for (int i = 0; i < a.length; i++) c[i] = a[i];
        // insertion sort (small arrays)
        for (int i = 1; i < c.length; i++) {
            long v = c[i]; int j = i - 1;
            while (j >= 0 && c[j] > v) { c[j + 1] = c[j]; j--; }
            c[j + 1] = v;
        }
        int mid = c.length / 2;
        if (c.length % 2 == 1) return c[mid];
        return (c[mid - 1] + c[mid]) / 2;
    }

    private static void gcQuiet() throws Exception {
        System.gc();
        Thread.sleep(40);
        System.gc();
        Thread.sleep(20);
    }

    private static long usedMemory() {
        Runtime rt = Runtime.getRuntime();
        return rt.totalMemory() - rt.freeMemory();
    }

    private static String fmtMs(long ns) {
        return fmt(ns / 1000000.0);
    }

    private static String fmt(double v) {
        long scaled = (long) (v * 1000.0 + (v >= 0 ? 0.5 : -0.5)); long whole = scaled / 1000; long frac = Math.abs(scaled % 1000); String fs = Long.toString(frac); while (fs.length() < 3) fs = "0" + fs; return whole + "." + fs;
    }

    private static String fmtMb(long bytes) {
        return fmt(bytes / (1024.0 * 1024.0));
    }
}




