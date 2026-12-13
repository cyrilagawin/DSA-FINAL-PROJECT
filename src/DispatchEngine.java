/**
 * Small dispatch coordinator used by the end-to-end test and for clean separation of concerns.
 *
 * This class does NOT use Java collections. It relies on the project's from-scratch data structures:
 * - AdjacencyListGraph for routing
 * - IndexedMaxHeap for incident prioritization
 * - ChainingHashTable for unit/incident state lookup
 */
public class DispatchEngine {
    private final AdjacencyListGraph graph;
    private final ChainingHashTable<String, Unit> units;
    private final ChainingHashTable<String, Incident> incidents;
    private final IndexedMaxHeap incidentQueue;

    public DispatchEngine(AdjacencyListGraph graph,
                          ChainingHashTable<String, Unit> units,
                          ChainingHashTable<String, Incident> incidents,
                          IndexedMaxHeap incidentQueue) {
        this.graph = graph;
        this.units = units;
        this.incidents = incidents;
        this.incidentQueue = incidentQueue;
    }

    public AdjacencyListGraph graph() {
        return graph;
    }

    public ChainingHashTable<String, Unit> units() {
        return units;
    }

    public ChainingHashTable<String, Incident> incidents() {
        return incidents;
    }

    public IndexedMaxHeap incidentQueue() {
        return incidentQueue;
    }

    /**
     * Selects the nearest available (status == "IDLE") unit to the incident location.
     * Returns a DispatchDecision with an explicit no-route result when no available unit is reachable.
     */
    public DispatchDecision selectNearestAvailableUnit(String[] unitIds, int incidentLocation) {
        DispatchDecision best = null;

        for (int i = 0; i < unitIds.length; i++) {
            Unit unit = units.get(unitIds[i]);
            if (unit == null) continue;
            if (!"IDLE".equals(unit.status())) continue;

            PathResult route = graph.shortestPath(incidentLocation, unit.location());
            if (!route.hasRoute()) continue;

            if (best == null || route.distance() < best.route().distance()) {
                best = new DispatchDecision(unit, route);
            }
        }

        if (best == null) {
            return new DispatchDecision(null, PathResult.noRoute());
        }
        return best;
    }

    /** Simple holder for the selected unit and the route used to reach it. */
    public static class DispatchDecision {
        private final Unit unit;
        private final PathResult route;

        public DispatchDecision(Unit unit, PathResult route) {
            this.unit = unit;
            this.route = route;
        }

        public Unit unit() {
            return unit;
        }

        public PathResult route() {
            return route;
        }

        public boolean hasAssignment() {
            return unit != null && route != null && route.hasRoute();
        }
    }
}
