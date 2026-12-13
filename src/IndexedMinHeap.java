/**
 * Indexed binary min-heap (array-based) for (id, key) entries.
 *
 * Supports O(log n) insert, extractMin, decreaseKey/updateKey, and removeById.
 * A position map (id -> heap index) gives O(1) location of an id for updates/removals.
 *
 * Position map is a dense int array resized as needed (id is used as direct index).
 * This is ideal for Dijkstra vertex IDs (0..V-1) and also works for arbitrary non-negative int IDs.
 */
public class IndexedMinHeap {

    private int[] heapIds;      // heapIds[i] = id stored at heap position i
    private double[] heapKeys;  // heapKeys[i] = key/priority for heapIds[i]
    private int[] pos;          // pos[id] = index in heap arrays, or -1 if not present
    private int size;

    public IndexedMinHeap(int initialCapacity) {
        int cap = initialCapacity;
        if (cap < 1) {
            cap = 1;
        }
        heapIds = new int[cap];
        heapKeys = new double[cap];
        pos = new int[cap];
        for (int i = 0; i < pos.length; i++) {
            pos[i] = -1;
        }
        size = 0;
    }

    public int size() {
        return size;
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public boolean contains(int id) {
        return id >= 0 && id < pos.length && pos[id] != -1;
    }

    /** Returns heap index for id, or -1 if absent. */
    public int indexOf(int id) {
        if (id < 0 || id >= pos.length) {
            return -1;
        }
        return pos[id];
    }

    public int peekId() {
        if (size == 0) {
            throw new IllegalStateException("heap is empty");
        }
        return heapIds[0];
    }

    public double peekKey() {
        if (size == 0) {
            throw new IllegalStateException("heap is empty");
        }
        return heapKeys[0];
    }

    /** Inserts a new id with key. If id already exists, updates its key. */
    public void insert(int id, double key) {
        if (id < 0) {
            throw new IllegalArgumentException("id must be >= 0: " + id);
        }
        if (contains(id)) {
            updateKey(id, key);
            return;
        }
        ensureHeapCapacity(size + 1);
        ensurePosCapacity(id);

        // Place at end then sift up (percolate up).
        int i = size;
        heapIds[i] = id;
        heapKeys[i] = key;
        pos[id] = i;
        size++;
        siftUp(i);
    }

    /** Removes and returns the id with minimum key. */
    public int extractMin() {
        if (size == 0) {
            throw new IllegalStateException("heap is empty");
        }
        int minId = heapIds[0];
        removeAtIndex(0);
        return minId;
    }

    /** Decreases key for an existing id (sift up). */
    public void decreaseKey(int id, double newKey) {
        int i = indexOf(id);
        if (i == -1) {
            throw new IllegalArgumentException("id not in heap: " + id);
        }
        if (newKey > heapKeys[i]) {
            // Not a decrease; delegate to general update to keep heap valid.
            updateKey(id, newKey);
            return;
        }
        heapKeys[i] = newKey;
        siftUp(i);
    }

    /** Increases key (or general change) for an existing id. */
    public void increaseKey(int id, double newKey) {
        updateKey(id, newKey);
    }

    /** Updates key in either direction and restores heap property. */
    public void updateKey(int id, double newKey) {
        int i = indexOf(id);
        if (i == -1) {
            throw new IllegalArgumentException("id not in heap: " + id);
        }
        double oldKey = heapKeys[i];
        heapKeys[i] = newKey;
        if (newKey < oldKey) {
            siftUp(i);
        } else if (newKey > oldKey) {
            siftDown(i);
        }
        // equal: no movement needed
    }

    /** Removes an arbitrary id from the heap in O(log n). */
    public void removeById(int id) {
        int i = indexOf(id);
        if (i == -1) {
            throw new IllegalArgumentException("id not in heap: " + id);
        }
        removeAtIndex(i);
    }

    // ---------------- internal helpers ----------------

    private void removeAtIndex(int i) {
        int removedId = heapIds[i];
        int lastIndex = size - 1;

        if (i == lastIndex) {
            // Removing last element: just clear it.
            pos[removedId] = -1;
            heapIds[lastIndex] = 0;
            heapKeys[lastIndex] = 0.0;
            size--;
            return;
        }

        // Move last element into hole i.
        heapIds[i] = heapIds[lastIndex];
        heapKeys[i] = heapKeys[lastIndex];
        pos[heapIds[i]] = i;

        // Clear last slot and remove old id from position map.
        pos[removedId] = -1;
        heapIds[lastIndex] = 0;
        heapKeys[lastIndex] = 0.0;
        size--;

        // Restore heap property: try both directions (only one will move).
        if (i < size) {
            siftUp(i);
            siftDown(i);
        }
    }

    private void siftUp(int i) {
        while (i > 0) {
            int parent = (i - 1) / 2;
            if (heapKeys[i] < heapKeys[parent]) {
                swap(i, parent);
                i = parent;
            } else {
                break;
            }
        }
    }

    private void siftDown(int i) {
        while (true) {
            int left = 2 * i + 1;
            int right = 2 * i + 2;
            int smallest = i;

            if (left < size && heapKeys[left] < heapKeys[smallest]) {
                smallest = left;
            }
            if (right < size && heapKeys[right] < heapKeys[smallest]) {
                smallest = right;
            }
            if (smallest != i) {
                swap(i, smallest);
                i = smallest;
            } else {
                break;
            }
        }
    }

    private void swap(int i, int j) {
        if (i == j) return;

        int idI = heapIds[i];
        int idJ = heapIds[j];
        double keyI = heapKeys[i];
        double keyJ = heapKeys[j];

        heapIds[i] = idJ;
        heapKeys[i] = keyJ;
        heapIds[j] = idI;
        heapKeys[j] = keyI;

        // Update position map for both moved ids.
        pos[idJ] = i;
        pos[idI] = j;
    }

    private void ensureHeapCapacity(int needed) {
        if (needed <= heapIds.length) {
            return;
        }
        int newCap = heapIds.length * 2;
        if (newCap < needed) {
            newCap = needed;
        }

        int[] newIds = new int[newCap];
        double[] newKeys = new double[newCap];
        for (int i = 0; i < size; i++) {
            newIds[i] = heapIds[i];
            newKeys[i] = heapKeys[i];
        }
        heapIds = newIds;
        heapKeys = newKeys;
    }

    private void ensurePosCapacity(int id) {
        if (id < pos.length) {
            return;
        }
        int newCap = pos.length * 2;
        if (newCap <= id) {
            newCap = id + 1;
        }
        int[] newPos = new int[newCap];
        for (int i = 0; i < newPos.length; i++) {
            newPos[i] = -1;
        }
        // Copy existing mappings.
        for (int i = 0; i < pos.length; i++) {
            newPos[i] = pos[i];
        }
        pos = newPos;
    }
}
