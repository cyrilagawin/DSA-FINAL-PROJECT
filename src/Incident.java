/**
 * Minimal incident record for dispatch tracking.
 * Stores priority and mutable assignment/status state.
 */
public class Incident {
    private final String id;
    private final int location;
    private final double priority;
    private String status;
    private String assignedUnitId;

    public Incident(String id, int location, double priority, String status) {
        this.id = id;
        this.location = location;
        this.priority = priority;
        this.status = status;
        this.assignedUnitId = null;
    }

    public String id() {
        return id;
    }

    public int location() {
        return location;
    }

    public double priority() {
        return priority;
    }

    public String status() {
        return status;
    }

    public String assignedUnitId() {
        return assignedUnitId;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public void setAssignedUnitId(String assignedUnitId) {
        this.assignedUnitId = assignedUnitId;
    }
}
