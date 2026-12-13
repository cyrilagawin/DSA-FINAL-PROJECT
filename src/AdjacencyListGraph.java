/**
 * Weighted undirected graph implemented as an adjacency list (array of singly linked edge nodes).
 * Supports vertex-indexed storage (0..vertexCount-1), undirected edge add/update/remove,
 * and Dijkstra shortest-path routing using an indexed binary min-heap.
 *
 * Constraints enforced:
 * - Negative edge weights (weight < 0.0) are rejected with IllegalArgumentException.
 * - Zero-weight edges are allowed.
 * - Unreachable shortest-path queries return an explicit "no route" PathResult.
 */
public class AdjacencyListGraph {

    /** Adjacency list node. One node exists per direction of an undirected edge. */
    private static class EdgeNode {
        int to;
        double weight;
        EdgeNode next;

        EdgeNode(int to, double weight, EdgeNode next) {
            this.to = to;
            this.weight = weight;
            this.next = next;
        }
    }

    private final EdgeNode[] adj; // adj[v] is head of adjacency list for vertex v
    private final int vertexCount;

    public AdjacencyListGraph(int vertexCount) {
        if (vertexCount < 0) {
            throw new IllegalArgumentException("vertexCount must be >= 0");
        }
        this.vertexCount = vertexCount;
        this.adj = new EdgeNode[vertexCount];
    }

    public int vertexCount() {
        return vertexCount;
    }

    /**
     * Adds an undirected edge (u, v) with the given weight.
     * Both adjacency lists are updated.
     * If the edge already exists, its weight is updated on both sides (keeps graph consistent).
     */
    public void addEdge(int u, int v, double weight) {
        validateVertex(u);
        validateVertex(v);
        validateWeight(weight);

        // If edge exists, update both directions instead of creating duplicate parallel edges.
        EdgeNode existingU = findEdge(u, v);
        if (existingU != null) {
            updateEdgeWeight(u, v, weight);
            return;
        }

        // Prepend for O(1) insertion. Store one node per direction.
        adj[u] = new EdgeNode(v, weight, adj[u]);
        adj[v] = new EdgeNode(u, weight, adj[v]);
    }

    /**
     * Updates the weight of an existing undirected edge (u, v) on BOTH sides.
     * Rejects negative weights and does not mutate existing weights on invalid input.
     */
    public void updateEdgeWeight(int u, int v, double weight) {
        validateVertex(u);
        validateVertex(v);
        validateWeight(weight); // validate before mutating anything

        EdgeNode uv = findEdge(u, v);
        EdgeNode vu = findEdge(v, u);
        if (uv == null || vu == null) {
            throw new IllegalArgumentException("edge does not exist: " + u + " - " + v);
        }

        // Update both directions.
        uv.weight = weight;
        vu.weight = weight;
    }

    /**
     * Removes undirected edge (u, v) from BOTH adjacency lists.
     */
    public void removeEdge(int u, int v) {
        validateVertex(u);
        validateVertex(v);
        adj[u] = removeFromList(adj[u], v);
        adj[v] = removeFromList(adj[v], u);
    }

    public boolean hasEdge(int u, int v) {
        validateVertex(u);
        validateVertex(v);
        return findEdge(u, v) != null;
    }

    public double getEdgeWeight(int u, int v) {
        validateVertex(u);
        validateVertex(v);
        EdgeNode node = findEdge(u, v);
        if (node == null) {
            throw new IllegalArgumentException("edge does not exist: " + u + " - " + v);
        }
        return node.weight;
    }

    /**
     * Dijkstra shortest path from source to target.
     * Uses IndexedMinHeap keyed by tentative distance.
     * Returns explicit "no route" when target is disconnected/unreachable.
     */
    public PathResult shortestPath(int source, int target) {
        validateVertex(source);
        validateVertex(target);

        double[] dist = new double[vertexCount];
        int[] prev = new int[vertexCount];
        boolean[] visited = new boolean[vertexCount];

        for (int i = 0; i < vertexCount; i++) {
            dist[i] = Double.POSITIVE_INFINITY;
            prev[i] = -1;
            visited[i] = false;
        }

        IndexedMinHeap heap = new IndexedMinHeap(vertexCount);
        dist[source] = 0.0;
        heap.insert(source, 0.0);

        while (!heap.isEmpty()) {
            int u = heap.extractMin();
            if (visited[u]) {
                continue; // stale/defensive guard
            }
            visited[u] = true;

            // If we reached target, we can stop early (Dijkstra property for non-negative weights).
            if (u == target) {
                break;
            }

            // If the smallest remaining distance is infinity, remaining vertices are unreachable.
            if (dist[u] == Double.POSITIVE_INFINITY) {
                break;
            }

            // Relax all outgoing/undirected neighbors.
            EdgeNode cur = adj[u];
            while (cur != null) {
                int v = cur.to;
                if (!visited[v]) {
                    double alt = dist[u] + cur.weight;
                    // alt can only be finite here; zero-weight edges are allowed.
                    if (alt < dist[v]) {
                        dist[v] = alt;
                        prev[v] = u;
                        if (heap.contains(v)) {
                            heap.decreaseKey(v, alt);
                        } else {
                            heap.insert(v, alt);
                        }
                    }
                }
                cur = cur.next;
            }
        }

        if (dist[target] == Double.POSITIVE_INFINITY) {
            return PathResult.noRoute();
        }

        int[] path = reconstructPath(prev, source, target);
        return PathResult.route(path, dist[target]);
    }

    // ---------------- internal helpers ----------------

    private EdgeNode findEdge(int from, int to) {
        EdgeNode cur = adj[from];
        while (cur != null) {
            if (cur.to == to) {
                return cur;
            }
            cur = cur.next;
        }
        return null;
    }

    private EdgeNode removeFromList(EdgeNode head, int to) {
        EdgeNode cur = head;
        EdgeNode prev = null;
        while (cur != null) {
            if (cur.to == to) {
                if (prev == null) {
                    return cur.next; // removed head
                }
                prev.next = cur.next;
                return head;
            }
            prev = cur;
            cur = cur.next;
        }
        return head; // not found; list unchanged
    }

    private int[] reconstructPath(int[] prev, int source, int target) {
        // Count path length by walking backwards.
        int count = 0;
        int cur = target;
        while (cur != -1) {
            count++;
            if (cur == source) {
                break;
            }
            cur = prev[cur];
        }

        // Build path in forward order.
        int[] path = new int[count];
        cur = target;
        for (int i = count - 1; i >= 0; i--) {
            path[i] = cur;
            cur = prev[cur];
        }
        return path;
    }

    private void validateVertex(int v) {
        if (v < 0 || v >= vertexCount) {
            throw new IllegalArgumentException("vertex out of range: " + v);
        }
    }

    private void validateWeight(double weight) {
        if (weight < 0.0 || Double.isNaN(weight)) {
            throw new IllegalArgumentException("edge weight must be >= 0.0: " + weight);
        }
    }
}
