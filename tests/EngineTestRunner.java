/**
 * Standalone Java 17 test suite for the Emergency Dispatch Engine (Phase 2: tests first).
 *
 * Run (after src/ is implemented):
 *   javac -d out $(find src tests -name "*.java")   # or equivalent on Windows
 *   java -ea -cp out tests.EngineTestRunner
 *
 * This suite uses plain Java assertions (no JUnit). Assertions must be enabled with -ea.
 */
public class EngineTestRunner {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("=== Emergency Dispatch Engine Test Suite ===");
        System.out.println("NOTE: Run with -ea to enable assertions.");
        System.out.println();

        run("testGraphUndirectedInsertionAndTraversal", EngineTestRunner::testGraphUndirectedInsertionAndTraversal);
        run("testGraphWeightUpdateBothDirections", EngineTestRunner::testGraphWeightUpdateBothDirections);
        run("testGraphEdgeRemovalBothDirections", EngineTestRunner::testGraphEdgeRemovalBothDirections);
        run("testGraphZeroWeightEdgeAllowed", EngineTestRunner::testGraphZeroWeightEdgeAllowed);
        run("testGraphNegativeWeightRejected", EngineTestRunner::testGraphNegativeWeightRejected);
        run("testGraphDisconnectedReturnsNoRoute", EngineTestRunner::testGraphDisconnectedReturnsNoRoute);
        run("testDijkstraExactPathAndDistance", EngineTestRunner::testDijkstraExactPathAndDistance);
        run("testDijkstraNoRouteWhenNoAvailableUnitCanReachIncident", EngineTestRunner::testDijkstraNoRouteWhenNoAvailableUnitCanReachIncident);

        run("testMinHeapInsertExtractAndPercolation", EngineTestRunner::testMinHeapInsertExtractAndPercolation);
        run("testMinHeapDecreaseKeyAndPositionMapConsistency", EngineTestRunner::testMinHeapDecreaseKeyAndPositionMapConsistency);
        run("testMaxHeapInsertExtractAndPercolation", EngineTestRunner::testMaxHeapInsertExtractAndPercolation);
        run("testMaxHeapIncreaseDecreaseKeyAndRemoveById", EngineTestRunner::testMaxHeapIncreaseDecreaseKeyAndRemoveById);

        run("testHashTableCollisionsChainingAndLookup", EngineTestRunner::testHashTableCollisionsChainingAndLookup);
        run("testHashTableUpdateExistingKeyAndRemoveContains", EngineTestRunner::testHashTableUpdateExistingKeyAndRemoveContains);
        run("testHashTableResizeRehashAndNegativeHashCodes", EngineTestRunner::testHashTableResizeRehashAndNegativeHashCodes);

        run("testEndToEndDispatchNearestAvailableToHighestPriority", EngineTestRunner::testEndToEndDispatchNearestAvailableToHighestPriority);

        System.out.println();
        System.out.println("=== Results: " + passed + " passed, " + failed + " failed ===");
        if (failed > 0) {
            System.exit(1);
        }
    }

    // ---------------------------------------------------------------------
    // 1) AdjacencyListGraph tests
    // ---------------------------------------------------------------------

    /**
     * Undirected edge insertion: an edge added once must be visible from both endpoints.
     */
    private static void testGraphUndirectedInsertionAndTraversal() {
        AdjacencyListGraph graph = new AdjacencyListGraph(4);
        graph.addEdge(0, 1, 5.0);
        graph.addEdge(1, 2, 2.0);

        assert graph.hasEdge(0, 1) : "edge 0-1 should exist";
        assert graph.hasEdge(1, 0) : "edge 1-0 should exist (undirected)";
        assert graph.hasEdge(1, 2) : "edge 1-2 should exist";
        assert graph.hasEdge(2, 1) : "edge 2-1 should exist (undirected)";
        assert !graph.hasEdge(0, 2) : "edge 0-2 was never added";

        assert approx(graph.getEdgeWeight(0, 1), 5.0) : "weight 0-1 should be 5.0";
        assert approx(graph.getEdgeWeight(1, 0), 5.0) : "weight 1-0 should mirror 0-1";

        // Traversal/routing uses the undirected edge in either direction.
        PathResult forward = graph.shortestPath(0, 2);
        assert forward.hasRoute() : "path 0->2 should exist";
        assert approx(forward.distance(), 7.0) : "distance 0->2 should be 7.0";
        assertArrayEquals(new int[]{0, 1, 2}, forward.path(), "path 0->2");

        PathResult backward = graph.shortestPath(2, 0);
        assert backward.hasRoute() : "path 2->0 should exist (undirected traversal)";
        assert approx(backward.distance(), 7.0) : "distance 2->0 should be 7.0";
        assertArrayEquals(new int[]{2, 1, 0}, backward.path(), "path 2->0");
    }

    /**
     * Weight updates must update BOTH stored directions of the undirected edge.
     */
    private static void testGraphWeightUpdateBothDirections() {
        AdjacencyListGraph graph = new AdjacencyListGraph(3);
        graph.addEdge(0, 1, 10.0);
        graph.addEdge(1, 2, 1.0);

        // Initial shortest route 0->2 goes through 1 (cost 11).
        PathResult before = graph.shortestPath(0, 2);
        assert before.hasRoute() : "initial path should exist";
        assert approx(before.distance(), 11.0) : "initial distance should be 11.0";

        // Update edge 0-1 to a smaller weight; both directions must reflect it.
        graph.updateEdgeWeight(0, 1, 2.0);
        assert approx(graph.getEdgeWeight(0, 1), 2.0) : "updated weight 0-1 should be 2.0";
        assert approx(graph.getEdgeWeight(1, 0), 2.0) : "updated weight 1-0 must also be 2.0";

        PathResult after = graph.shortestPath(0, 2);
        assert after.hasRoute() : "path after update should exist";
        assert approx(after.distance(), 3.0) : "distance after update should be 3.0";
        assertArrayEquals(new int[]{0, 1, 2}, after.path(), "path after update");

        // Update using reversed endpoint order to confirm both-direction update is symmetric.
        graph.updateEdgeWeight(2, 1, 4.0);
        assert approx(graph.getEdgeWeight(1, 2), 4.0) : "weight 1-2 should be updated";
        assert approx(graph.getEdgeWeight(2, 1), 4.0) : "weight 2-1 should be updated";
        PathResult afterSecond = graph.shortestPath(0, 2);
        assert approx(afterSecond.distance(), 6.0) : "distance after second update should be 6.0";
    }

    /**
     * Edge removal must remove BOTH directions so neither endpoint can traverse the old edge.
     */
    private static void testGraphEdgeRemovalBothDirections() {
        AdjacencyListGraph graph = new AdjacencyListGraph(3);
        graph.addEdge(0, 1, 1.0);
        graph.addEdge(1, 2, 1.0);
        assert graph.hasEdge(0, 1) : "precondition: 0-1 exists";

        graph.removeEdge(0, 1);

        assert !graph.hasEdge(0, 1) : "edge 0-1 should be removed";
        assert !graph.hasEdge(1, 0) : "edge 1-0 must also be removed (undirected)";
        assert graph.hasEdge(1, 2) : "unrelated edge 1-2 must remain";
        assert graph.hasEdge(2, 1) : "unrelated edge 2-1 must remain";

        PathResult result = graph.shortestPath(0, 2);
        assert !result.hasRoute() : "0->2 should be disconnected after removing 0-1";
        assert "no route".equalsIgnoreCase(result.routeDescription()) : "disconnected removal case must report no route";
    }

    /**
     * BRIEF CASE: zero-weight edges are allowed and traversed properly.
     */
    private static void testGraphZeroWeightEdgeAllowed() {
        AdjacencyListGraph graph = new AdjacencyListGraph(3);
        graph.addEdge(0, 1, 0.0); // zero-weight edge is valid
        graph.addEdge(1, 2, 4.0);

        assert graph.hasEdge(0, 1) : "zero-weight edge should exist";
        assert approx(graph.getEdgeWeight(0, 1), 0.0) : "zero-weight edge weight should be 0.0";
        assert approx(graph.getEdgeWeight(1, 0), 0.0) : "zero-weight edge weight should be 0.0 in both directions";

        PathResult result = graph.shortestPath(0, 2);
        assert result.hasRoute() : "path across zero-weight edge should exist";
        assert approx(result.distance(), 4.0) : "distance should include zero-weight edge correctly";
        assertArrayEquals(new int[]{0, 1, 2}, result.path(), "path across zero-weight edge");
    }

    /**
     * BRIEF CASE: negative edge weights are rejected by throwing IllegalArgumentException.
     */
    private static void testGraphNegativeWeightRejected() {
        AdjacencyListGraph graph = new AdjacencyListGraph(3);

        assertThrows(IllegalArgumentException.class, () -> graph.addEdge(0, 1, -1.0),
                "addEdge must reject negative weight");
        assert !graph.hasEdge(0, 1) : "rejected negative edge must not be added";

        graph.addEdge(0, 1, 5.0);
        assertThrows(IllegalArgumentException.class, () -> graph.updateEdgeWeight(0, 1, -0.001),
                "updateEdgeWeight must reject negative weight");
        assert approx(graph.getEdgeWeight(0, 1), 5.0) : "failed negative update must not mutate existing weight";
        assert approx(graph.getEdgeWeight(1, 0), 5.0) : "failed negative update must not mutate reverse weight";
    }

    /**
     * BRIEF CASE: disconnected destinations return an explicit "no route" result.
     */
    private static void testGraphDisconnectedReturnsNoRoute() {
        AdjacencyListGraph graph = new AdjacencyListGraph(4);
        graph.addEdge(0, 1, 1.0);
        graph.addEdge(2, 3, 1.0);
        // components: {0,1} and {2,3}

        PathResult result = graph.shortestPath(0, 3);

        assert !result.hasRoute() : "disconnected destination must not have a route";
        assert Double.isInfinite(result.distance()) : "no-route distance must be infinite (never a sentinel valid distance)";
        assert result.path() == null || result.path().length == 0 : "no-route path should be empty/null";
        assert "no route".equalsIgnoreCase(result.routeDescription()) : "no-route result must be explicit";
    }

    /**
     * Dijkstra returns exact shortest path and distance (not just any path).
     */
    private static void testDijkstraExactPathAndDistance() {
        AdjacencyListGraph graph = new AdjacencyListGraph(6);
        // Graph:
        // 0-1 (7), 0-2 (9), 0-5 (14)
        // 1-2 (10), 1-3 (15)
        // 2-3 (11), 2-5 (2)
        // 3-4 (6)
        // 4-5 (9)
        // Shortest 0->4 is 0-2-5-4 with distance 20.
        graph.addEdge(0, 1, 7.0);
        graph.addEdge(0, 2, 9.0);
        graph.addEdge(0, 5, 14.0);
        graph.addEdge(1, 2, 10.0);
        graph.addEdge(1, 3, 15.0);
        graph.addEdge(2, 3, 11.0);
        graph.addEdge(2, 5, 2.0);
        graph.addEdge(3, 4, 6.0);
        graph.addEdge(4, 5, 9.0);

        PathResult result = graph.shortestPath(0, 4);
        assert result.hasRoute() : "path 0->4 should exist";
        assert approx(result.distance(), 20.0) : "shortest distance 0->4 should be 20.0";
        assertArrayEquals(new int[]{0, 2, 5, 4}, result.path(), "exact shortest path 0->4");

        // Source-to-source route.
        PathResult self = graph.shortestPath(0, 0);
        assert self.hasRoute() : "source-to-source should be reachable";
        assert approx(self.distance(), 0.0) : "source-to-source distance should be 0.0";
        assertArrayEquals(new int[]{0}, self.path(), "source-to-source path");
    }

    /**
     * BRIEF CASE (dispatch variant): when no available unit can reach the incident, result is "no route".
     * This models the real dispatch situation as disconnected/unreachable routing.
     */
    private static void testDijkstraNoRouteWhenNoAvailableUnitCanReachIncident() {
        AdjacencyListGraph graph = new AdjacencyListGraph(6);
        // Incident component: {0,1}
        graph.addEdge(0, 1, 2.0);
        // Available units component: {3,4,5} disconnected from incident.
        graph.addEdge(3, 4, 1.0);
        graph.addEdge(4, 5, 1.0);

        int incidentLocation = 0;
        int[] availableUnitLocations = new int[]{3, 5};
        PathResult chosen = null;

        for (int i = 0; i < availableUnitLocations.length; i++) {
            PathResult candidate = graph.shortestPath(incidentLocation, availableUnitLocations[i]);
            if (candidate.hasRoute()) {
                if (chosen == null || candidate.distance() < chosen.distance()) {
                    chosen = candidate;
                }
            }
        }

        // No available unit can reach the incident => explicit no route.
        assert chosen == null : "no reachable available unit should be found";
        PathResult directCheck = graph.shortestPath(incidentLocation, 3);
        assert !directCheck.hasRoute() : "disconnected unit must be unreachable";
        assert "no route".equalsIgnoreCase(directCheck.routeDescription()) : "unreachable unit must return explicit no route";
    }

    // ---------------------------------------------------------------------
    // 2) IndexedBinaryHeap tests (min-heap for Dijkstra, max-heap for triage)
    // ---------------------------------------------------------------------

    /**
     * BRIEF CASE: heap percolation (sift-up on insert, sift-down on extract) for min-heap.
     */
    private static void testMinHeapInsertExtractAndPercolation() {
        IndexedMinHeap heap = new IndexedMinHeap(16);
        assert heap.isEmpty() : "new heap should be empty";

        // Inserts in non-sorted order force sift-up to maintain min-heap property.
        heap.insert(10, 50.0);
        heap.insert(11, 10.0); // should sift up to root
        heap.insert(12, 30.0);
        heap.insert(13, 5.0);  // should sift up to root
        heap.insert(14, 40.0);

        assert heap.size() == 5 : "size should be 5 after inserts";
        assert heap.peekId() == 13 : "min id should be 13 (key 5.0)";
        assert approx(heap.peekKey(), 5.0) : "min key should be 5.0";
        assert heap.contains(13) : "heap should contain id 13";
        assert heap.indexOf(13) == 0 : "min element should be at root index 0";

        // Extracts must return ascending keys and force sift-down re-heapification.
        assert heap.extractMin() == 13 : "first extract should be 13";
        assert heap.extractMin() == 11 : "second extract should be 11";
        assert heap.extractMin() == 12 : "third extract should be 12";
        assert heap.extractMin() == 14 : "fourth extract should be 14";
        assert heap.extractMin() == 10 : "fifth extract should be 10";
        assert heap.isEmpty() : "heap should be empty after extracting all";
        assert heap.size() == 0 : "size should be 0 after extracting all";
        assert !heap.contains(10) : "extracted id should not be contained";
        assert heap.indexOf(10) == -1 : "extracted id should have no index";
    }

    /**
     * BRIEF CASE: min-heap O(log n) updateKey/decreaseKey and position-map consistency.
     */
    private static void testMinHeapDecreaseKeyAndPositionMapConsistency() {
        IndexedMinHeap heap = new IndexedMinHeap(16);
        heap.insert(1, 100.0);
        heap.insert(2, 80.0);
        heap.insert(3, 60.0);
        heap.insert(4, 40.0);
        heap.insert(5, 20.0);

        assert heap.indexOf(1) >= 0 : "id 1 should be present";
        assert heap.indexOf(5) >= 0 : "id 5 should be present";

        // Decrease key of id 1 from 100 -> 1; it should move to root (sift-up).
        heap.decreaseKey(1, 1.0);
        assert heap.peekId() == 1 : "id 1 should become min after decreaseKey";
        assert approx(heap.peekKey(), 1.0) : "id 1 key should be updated to 1.0";
        assert heap.indexOf(1) == 0 : "position map must point id 1 to root";
        assert heap.indexOf(5) >= 0 : "other ids must still be tracked";

        // Increase key of id 1 from 1 -> 200 via updateKey; it should move away from root (sift-down).
        heap.updateKey(1, 200.0);
        assert heap.peekId() != 1 : "id 1 should no longer be root after key increase";
        assert heap.contains(1) : "id 1 must still be present after updateKey";
        assert heap.indexOf(1) > 0 : "id 1 should not be at root after increase";
        assert heap.indexOf(1) < heap.size() : "position map index must be in bounds";

        // removeById should remove an arbitrary node and keep heap valid.
        heap.removeById(3);
        assert !heap.contains(3) : "removed id 3 must not be contained";
        assert heap.indexOf(3) == -1 : "removed id 3 must not have a position";
        assert heap.size() == 4 : "size should decrease after removeById";

        // Remaining extracts should still be in ascending key order (heap property intact).
        double prev = Double.NEGATIVE_INFINITY;
        while (!heap.isEmpty()) {
            double k = heap.peekKey();
            int id = heap.extractMin();
            assert k >= prev : "min-heap order violated after updates/removals; got " + k + " after " + prev;
            assert !heap.contains(id) : "extracted id must be removed from position map";
            prev = k;
        }
    }

    /**
     * BRIEF CASE: heap percolation (sift-up on insert, sift-down on extract) for max-heap.
     */
    private static void testMaxHeapInsertExtractAndPercolation() {
        IndexedMaxHeap heap = new IndexedMaxHeap(16);

        heap.insert(21, 10.0);
        heap.insert(22, 50.0); // sift-up
        heap.insert(23, 30.0);
        heap.insert(24, 90.0); // sift-up to root
        heap.insert(25, 70.0);

        assert heap.size() == 5 : "max-heap size should be 5";
        assert heap.peekId() == 24 : "max id should be 24 (priority 90)";
        assert approx(heap.peekKey(), 90.0) : "max key should be 90.0";
        assert heap.indexOf(24) == 0 : "max element should be at root";

        assert heap.extractMax() == 24 : "first extractMax should be 24";
        assert heap.extractMax() == 25 : "second extractMax should be 25";
        assert heap.extractMax() == 22 : "third extractMax should be 22";
        assert heap.extractMax() == 23 : "fourth extractMax should be 23";
        assert heap.extractMax() == 21 : "fifth extractMax should be 21";
        assert heap.isEmpty() : "max-heap should be empty after extracts";
    }

    /**
     * BRIEF CASE: max-heap O(log n) increase/decrease key and removeById with position-map consistency.
     */
    private static void testMaxHeapIncreaseDecreaseKeyAndRemoveById() {
        IndexedMaxHeap heap = new IndexedMaxHeap(16);
        heap.insert(101, 5.0);
        heap.insert(102, 15.0);
        heap.insert(103, 25.0);
        heap.insert(104, 35.0);

        // Increase key (higher urgency) should sift up.
        heap.increaseKey(101, 100.0);
        assert heap.peekId() == 101 : "id 101 should become max after increaseKey";
        assert approx(heap.peekKey(), 100.0) : "id 101 key should be 100.0";
        assert heap.indexOf(101) == 0 : "position map must track id 101 at root";

        // Decrease key should sift down.
        heap.decreaseKey(101, 1.0);
        assert heap.peekId() != 101 : "id 101 should no longer be max after decreaseKey";
        assert heap.contains(101) : "id 101 must remain present";
        assert heap.indexOf(101) > 0 : "id 101 must move away from root";

        // updateKey should also work (direction inferred).
        heap.updateKey(102, 200.0);
        assert heap.peekId() == 102 : "id 102 should become max after updateKey increase";
        heap.updateKey(102, 2.0);
        assert heap.peekId() != 102 : "id 102 should move down after updateKey decrease";

        // removeById on a middle element.
        assert heap.contains(103) : "precondition: id 103 present";
        heap.removeById(103);
        assert !heap.contains(103) : "id 103 must be removed";
        assert heap.indexOf(103) == -1 : "removed id 103 must have index -1";

        // Heap property must remain valid after mixed operations.
        double prev = Double.POSITIVE_INFINITY;
        while (!heap.isEmpty()) {
            double k = heap.peekKey();
            int id = heap.extractMax();
            assert k <= prev : "max-heap order violated after updates/removals; got " + k + " after " + prev;
            assert heap.indexOf(id) == -1 : "extracted id must not remain in position map";
            prev = k;
        }
    }

    // ---------------------------------------------------------------------
    // 3) ChainingHashTable tests
    // ---------------------------------------------------------------------

    /**
     * BRIEF CASE: hash collisions are resolved via separate chaining.
     * We use a collider key class whose hashCode is forced to the same bucket.
     */
    private static void testHashTableCollisionsChainingAndLookup() {
        ChainingHashTable<ColliderKey, String> table = new ChainingHashTable<ColliderKey, String>(8);

        ColliderKey a = new ColliderKey("A", 42);
        ColliderKey b = new ColliderKey("B", 42); // same hash, different key
        ColliderKey c = new ColliderKey("C", 42); // same hash, different key
        ColliderKey d = new ColliderKey("D", 7);  // different hash/bucket

        table.put(a, "alpha");
        table.put(b, "bravo");
        table.put(c, "charlie");
        table.put(d, "delta");

        assert table.size() == 4 : "size should count all colliding entries";
        assert "alpha".equals(table.get(a)) : "lookup A after collisions failed";
        assert "bravo".equals(table.get(b)) : "lookup B after collisions failed";
        assert "charlie".equals(table.get(c)) : "lookup C after collisions failed";
        assert "delta".equals(table.get(d)) : "lookup D (different bucket) failed";

        assert table.containsKey(a) : "containsKey A should be true";
        assert table.containsKey(b) : "containsKey B should be true";
        assert table.containsKey(c) : "containsKey C should be true";
        assert table.containsKey(new ColliderKey("Z", 42)) == false : "missing key in same collision bucket should be false";

        // Collision bucket should keep all three entries (separate chaining, no overwrite).
        int bucket = table.bucketIndexForTest(a);
        assert table.bucketSizeForTest(bucket) == 3 : "all colliding keys should be chained in the same bucket";
    }

    /**
     * Updating existing keys vs inserting new keys, plus remove and containsKey.
     */
    private static void testHashTableUpdateExistingKeyAndRemoveContains() {
        ChainingHashTable<Integer, String> table = new ChainingHashTable<Integer, String>(8);

        table.put(1, "one");
        table.put(2, "two");
        table.put(3, "three");
        assert table.size() == 3 : "size should be 3 after inserts";

        // Update existing key: size must not grow; value must change.
        table.put(2, "TWO-updated");
        assert table.size() == 3 : "updating existing key must not increase size";
        assert "TWO-updated".equals(table.get(2)) : "updated value should be returned";
        assert "one".equals(table.get(1)) : "other keys must remain intact";
        assert "three".equals(table.get(3)) : "other keys must remain intact";

        // Remove existing key.
        String removed = table.remove(2);
        assert "TWO-updated".equals(removed) : "remove should return removed value";
        assert table.size() == 2 : "size should decrease after remove";
        assert !table.containsKey(2) : "removed key should not be contained";
        assert table.get(2) == null : "removed key should return null";

        // Remove missing key.
        String missing = table.remove(999);
        assert missing == null : "removing missing key should return null";
        assert table.size() == 2 : "size should not change when removing missing key";

        // Re-insert after remove.
        table.put(2, "two-again");
        assert table.size() == 3 : "re-insert after remove should increase size";
        assert "two-again".equals(table.get(2)) : "re-inserted key should be found";
        assert table.containsKey(2) : "containsKey should be true after re-insert";
    }

    /**
     * BRIEF CASE: automatic resize/rehash when load factor exceeds 0.75, plus sign-bit masking
     * for negative hashCode() values (including Integer.MIN_VALUE).
     */
    private static void testHashTableResizeRehashAndNegativeHashCodes() {
        ChainingHashTable<ColliderKey, Integer> table = new ChainingHashTable<ColliderKey, Integer>(4);
        int initialCapacity = table.capacity();
        assert initialCapacity == 4 : "initial capacity should be 4";

        // Insert enough entries to exceed load factor 0.75 (4 * 0.75 = 3, so 4th insert triggers resize).
        // Use mixed hash codes, including negative and Integer.MIN_VALUE.
        ColliderKey kMin = new ColliderKey("MIN", Integer.MIN_VALUE);
        ColliderKey kNeg = new ColliderKey("NEG", -123456789);
        ColliderKey kNeg2 = new ColliderKey("NEG2", -1);
        ColliderKey kPos = new ColliderKey("POS", 987654321);
        ColliderKey kZero = new ColliderKey("ZERO", 0);
        ColliderKey kColA = new ColliderKey("COLA", 42);
        ColliderKey kColB = new ColliderKey("COLB", 42); // collision with COLA

        table.put(kMin, 1);
        table.put(kNeg, 2);
        table.put(kNeg2, 3);
        table.put(kPos, 4); // should trigger resize (size becomes 4, load factor now > 0.75)
        table.put(kZero, 5);
        table.put(kColA, 6);
        table.put(kColB, 7);

        assert table.size() == 7 : "size should be 7 after inserts";
        assert table.capacity() > initialCapacity : "capacity should grow after load factor exceeded";
        assert table.capacity() >= 8 : "capacity should be at least doubled from 4 to 8";

        // All keys must still be reachable after rehash (including negative hashCode keys).
        assert Integer.valueOf(1).equals(table.get(kMin)) : "Integer.MIN_VALUE hashCode key must be retrievable after resize";
        assert Integer.valueOf(2).equals(table.get(kNeg)) : "negative hashCode key must be retrievable after resize";
        assert Integer.valueOf(3).equals(table.get(kNeg2)) : "-1 hashCode key must be retrievable after resize";
        assert Integer.valueOf(4).equals(table.get(kPos)) : "positive hashCode key must be retrievable after resize";
        assert Integer.valueOf(5).equals(table.get(kZero)) : "zero hashCode key must be retrievable after resize";
        assert Integer.valueOf(6).equals(table.get(kColA)) : "colliding key A must be retrievable after resize";
        assert Integer.valueOf(7).equals(table.get(kColB)) : "colliding key B must be retrievable after resize";

        // Sanity: bucket index calculation must not throw for negative hash codes.
        int idxMin = table.bucketIndexForTest(kMin);
        int idxNeg = table.bucketIndexForTest(kNeg);
        assert idxMin >= 0 && idxMin < table.capacity() : "bucket index for Integer.MIN_VALUE must be non-negative and in range";
        assert idxNeg >= 0 && idxNeg < table.capacity() : "bucket index for negative hash must be non-negative and in range";

        // containsKey should also work for negative-hash keys post-rehash.
        assert table.containsKey(new ColliderKey("MIN", Integer.MIN_VALUE)) : "containsKey must work for Integer.MIN_VALUE hashCode key";
    }

    // ---------------------------------------------------------------------
    // 4) End-to-end dispatch integration
    // ---------------------------------------------------------------------

    /**
     * End-to-end scenario:
     * - Register multiple units and incidents.
     * - Use max-heap to pick highest-priority incident.
     * - Use Dijkstra to find nearest available unit.
     * - Update road weight to block/slow down the previously nearest unit.
     * - Verify engine dispatches the nearest AVAILABLE unit to the highest-priority incident.
     */
    private static void testEndToEndDispatchNearestAvailableToHighestPriority() {
        // Map (locations 0..5)
        // 0 --1-- 1 --1-- 2 --1-- 5
        //  \               \
        //   5               1
        //    \               \
        //     3 -------4------ 4
        //
        // Incident is at node 0. Unit U1 is at node 2, U2 is at node 4, U3 at node 5.
        // Initially nearest to 0 is U1 via 0-1-2 (distance 2).
        AdjacencyListGraph graph = new AdjacencyListGraph(6);
        graph.addEdge(0, 1, 1.0);
        graph.addEdge(1, 2, 1.0);
        graph.addEdge(2, 5, 1.0);
        graph.addEdge(0, 3, 5.0);
        graph.addEdge(3, 4, 4.0);
        graph.addEdge(2, 4, 1.0);

        // Entity tracking tables (hash tables) for units and incidents.
        ChainingHashTable<String, Unit> units = new ChainingHashTable<String, Unit>(16);
        ChainingHashTable<String, Incident> incidents = new ChainingHashTable<String, Incident>(16);

        Unit u1 = new Unit("U1", 2, "IDLE");
        Unit u2 = new Unit("U2", 4, "IDLE");
        Unit u3 = new Unit("U3", 5, "EN_ROUTE"); // not available
        units.put(u1.id(), u1);
        units.put(u2.id(), u2);
        units.put(u3.id(), u3);

        Incident iHigh = new Incident("I100", 0, 90.0, "OPEN"); // highest priority
        Incident iLow = new Incident("I200", 5, 10.0, "OPEN");
        incidents.put(iHigh.id(), iHigh);
        incidents.put(iLow.id(), iLow);

        // Incident triage max-heap.
        IndexedMaxHeap incidentQueue = new IndexedMaxHeap(16);
        incidentQueue.insert(idNum(iHigh.id()), iHigh.priority());
        incidentQueue.insert(idNum(iLow.id()), iLow.priority());

        // Pick highest-priority incident.
        int nextIncidentNum = incidentQueue.extractMax();
        String nextIncidentId = "I" + nextIncidentNum;
        Incident nextIncident = incidents.get(nextIncidentId);
        assert nextIncident != null : "highest-priority incident must exist in hash table";
        assert "I100".equals(nextIncident.id()) : "highest-priority incident should be I100";
        assert approx(nextIncident.priority(), 90.0) : "I100 priority should be 90.0";

        // Find nearest AVAILABLE unit to incident location (node 0).
        DispatchChoice firstChoice = selectNearestAvailableUnit(graph, units, new String[]{"U1", "U2", "U3"}, nextIncident.location());
        assert firstChoice != null : "a reachable available unit should exist initially";
        assert "U1".equals(firstChoice.unit.id()) : "initial nearest available unit should be U1";
        assert approx(firstChoice.route.distance(), 2.0) : "U1 initial distance should be 2.0";
        assertArrayEquals(new int[]{0, 1, 2}, firstChoice.route.path(), "initial route to U1");

        // Simulate road blockage / severe slowdown on 1-2 (makes U1 route expensive).
        graph.updateEdgeWeight(1, 2, 100.0);
        assert approx(graph.getEdgeWeight(1, 2), 100.0) : "updated blocked edge weight must be reflected";
        assert approx(graph.getEdgeWeight(2, 1), 100.0) : "updated blocked edge weight must be reflected both directions";

        // Recompute nearest available unit after road change.
        DispatchChoice secondChoice = selectNearestAvailableUnit(graph, units, new String[]{"U1", "U2", "U3"}, nextIncident.location());
        assert secondChoice != null : "a reachable available unit should still exist after road update";
        assert "U2".equals(secondChoice.unit.id()) : "after road slowdown, nearest available unit should be U2";
        assert approx(secondChoice.route.distance(), 9.0) : "U2 distance should be 9.0 via 0-3-4";
        assertArrayEquals(new int[]{0, 3, 4}, secondChoice.route.path(), "route to U2 after road update");

        // Ensure unavailable unit (U3) is not dispatched even if geographically close after changes.
        assert "EN_ROUTE".equals(units.get("U3").status()) : "U3 must remain unavailable in state table";
        assert !"U3".equals(secondChoice.unit.id()) : "unavailable unit must not be dispatched";

        // Apply dispatch assignment state mutation (tracked in hash table).
        secondChoice.unit.setStatus("EN_ROUTE");
        nextIncident.setStatus("ASSIGNED");
        nextIncident.setAssignedUnitId(secondChoice.unit.id());
        units.put(secondChoice.unit.id(), secondChoice.unit); // update record in table
        incidents.put(nextIncident.id(), nextIncident);      // update record in table

        assert "EN_ROUTE".equals(units.get("U2").status()) : "dispatched unit status should be updated in hash table";
        assert "ASSIGNED".equals(incidents.get("I100").status()) : "incident status should be updated in hash table";
        assert "U2".equals(incidents.get("I100").assignedUnitId()) : "incident should record assigned unit";
    }

    private static DispatchChoice selectNearestAvailableUnit(
            AdjacencyListGraph graph,
            ChainingHashTable<String, Unit> units,
            String[] unitIds,
            int incidentLocation) {
        DispatchChoice best = null;
        for (int i = 0; i < unitIds.length; i++) {
            Unit unit = units.get(unitIds[i]);
            if (unit == null) continue;
            if (!"IDLE".equals(unit.status())) continue; // only available units

            PathResult route = graph.shortestPath(incidentLocation, unit.location());
            if (!route.hasRoute()) continue;

            if (best == null || route.distance() < best.route.distance()) {
                best = new DispatchChoice(unit, route);
            }
        }
        return best;
    }

    private static int idNum(String incidentId) {
        // Simple deterministic numeric ID extraction for heap tests (e.g., "I100" -> 100).
        // The real implementation may use a different key strategy; this keeps the test explicit.
        assert incidentId != null && incidentId.startsWith("I") : "test expects incident IDs like I100";
        return Integer.parseInt(incidentId.substring(1));
    }

    private static final class DispatchChoice {
        final Unit unit;
        final PathResult route;

        DispatchChoice(Unit unit, PathResult route) {
            this.unit = unit;
            this.route = route;
        }
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private static void run(String name, ThrowingTest test) {
        try {
            test.run();
            passed++;
            System.out.println("[PASS] " + name);
        } catch (Throwable t) {
            failed++;
            System.out.println("[FAIL] " + name);
            System.out.println("       " + t.getClass().getSimpleName() + ": " + t.getMessage());
            t.printStackTrace(System.out);
        }
    }

    @FunctionalInterface
    private interface ThrowingTest {
        void run() throws Exception;
    }

    private static boolean approx(double a, double b) {
        return Math.abs(a - b) < 1e-9;
    }

    private static void assertArrayEquals(int[] expected, int[] actual, String label) {
        assert actual != null : label + ": actual path is null";
        assert expected.length == actual.length : label + ": length mismatch expected=" + expected.length + " actual=" + actual.length;
        for (int i = 0; i < expected.length; i++) {
            assert expected[i] == actual[i] : label + ": mismatch at index " + i + " expected=" + expected[i] + " actual=" + actual[i];
        }
    }

    private static void assertThrows(Class<? extends Throwable> expectedType, ThrowingTest action, String message) {
        boolean thrown = false;
        try {
            action.run();
        } catch (Throwable t) {
            thrown = true;
            assert expectedType.isInstance(t) : message + " (expected " + expectedType.getName() + " but got " + t.getClass().getName() + ")";
            return;
        }
        assert thrown : message + " (no exception thrown)";
    }

    /**
     * Test-only key with controllable hashCode to force collisions.
     * equals() distinguishes keys so chaining must store all of them.
     */
    private static final class ColliderKey {
        private final String label;
        private final int forcedHash;

        ColliderKey(String label, int forcedHash) {
            this.label = label;
            this.forcedHash = forcedHash;
        }

        @Override
        public int hashCode() {
            return forcedHash;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) return true;
            if (!(other instanceof ColliderKey)) return false;
            ColliderKey that = (ColliderKey) other;
            if (this.forcedHash != that.forcedHash) return false;
            if (this.label == null) return that.label == null;
            return this.label.equals(that.label);
        }

        @Override
        public String toString() {
            return "ColliderKey(" + label + ", hash=" + forcedHash + ")";
        }
    }
}


