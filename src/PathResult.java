/**
 * Result object returned by Dijkstra shortest-path routing.
 * Stores whether a route exists, total distance, the vertex path, and a human-readable description.
 *
 * For disconnected/unreachable destinations this object explicitly represents "no route"
 * (distance is +Infinity, path is empty).
 */
public class PathResult {
    private final boolean hasRoute;
    private final double distance;
    private final int[] path;
    private final String routeDescription;

    private PathResult(boolean hasRoute, double distance, int[] path, String routeDescription) {
        this.hasRoute = hasRoute;
        this.distance = distance;
        this.path = path;
        this.routeDescription = routeDescription;
    }

    /** Factory for a reachable route. */
    public static PathResult route(int[] path, double distance) {
        return new PathResult(true, distance, path, "route found");
    }

    /** Factory for an unreachable destination. Explicit "no route" result. */
    public static PathResult noRoute() {
        return new PathResult(false, Double.POSITIVE_INFINITY, new int[0], "no route");
    }

    public boolean hasRoute() {
        return hasRoute;
    }

    public double distance() {
        return distance;
    }

    public int[] path() {
        return path;
    }

    public String routeDescription() {
        return routeDescription;
    }
}
