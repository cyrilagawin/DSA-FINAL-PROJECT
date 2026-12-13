/**
 * Minimal unit record for dispatch tracking.
 * Mutable status/location so the dispatch engine can update state in place.
 */
public class Unit {
    private final String id;
    private int location;
    private String status;

    public Unit(String id, int location, String status) {
        this.id = id;
        this.location = location;
        this.status = status;
    }

    public String id() {
        return id;
    }

    public int location() {
        return location;
    }

    public String status() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public void setLocation(int location) {
        this.location = location;
    }
}
