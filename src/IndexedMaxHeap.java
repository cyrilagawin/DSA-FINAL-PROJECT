/**
 * Indexed binary max-heap (array-based) for (id, key) entries.
 *
 * Supports O(log n) insert, extractMax, increaseKey/decreaseKey/updateKey, and removeById.
 * A position map (id -> heap index) gives O(1) location of an id for updates/removals.
 *
 * Used for incident triage (highest priority first).
 */
public class IndexedMaxHeap {

    private int[] heapIds;
    private double[] heapKeys;
    private int[] pos; // pos[id] = heap index or -1
    private int size;

    public IndexedMaxHeap(int initialCapacity) {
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

    /** Inserts a new id with key. If id exists, updates its key. */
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

        int i = size;
        heapIds[i] = id;
        heapKeys[i] = key;
        pos[id] = i;
        size++;
        siftUp(i);
    }

    /** Removes and returns the id with maximum key. */
    public int extractMax() {
        if (size == 0) {
            throw new IllegalStateException("heap is empty");
        }
        int maxId = heapIds[0];
        removeAtIndex(0);
        return maxId;
    }

    /** Increases key for an existing id (sift up in max-heap). */
    public void increaseKey(int id, double newKey) {
        int i = indexOf(id);
        if (i == -1) {
            throw new IllegalArgumentException("id not in heap: " + id);
        }
        if (newKey < heapKeys[i]) {
            updateKey(id, newKey);
            return;
        }
        heapKeys[i] = newKey;
        siftUp(i);
    }

    /** Decreases key for an existing id (sift down in max-heap). */
    public void decreaseKey(int id, double newKey) {
        int i = indexOf(id);
        if (i == -1) {
            throw new IllegalArgumentException("id not in heap: " + id);
        }
        if (newKey > heapKeys[i]) {
            updateKey(id, newKey);
            return;
        }
        heapKeys[i] = newKey;
        siftDown(i);
    }

    /** Updates key in either direction and restores heap property. */
    public void updateKey(int id, double newKey) {
        int i = indexOf(id);
        if (i == -1) {
            throw new IllegalArgumentException("id not in heap: " + id);
        }
        double oldKey = heapKeys[i];
        heapKeys[i] = newKey;
        if (newKey > oldKey) {
            siftUp(i);
        } else if (newKey < oldKey) {
            siftDown(i);
        }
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
            pos[removedId] = -1;
            heapIds[lastIndex] = 0;
            heapKeys[lastIndex] = 0.0;
            size--;
            return;
        }

        heapIds[i] = heapIds[lastIndex];
        heapKeys[i] = heapKeys[lastIndex];
        pos[heapIds[i]] = i;

        pos[removedId] = -1;
        heapIds[lastIndex] = 0;
        heapKeys[lastIndex] = 0.0;
        size--;

        if (i < size) {
            siftUp(i);
            siftDown(i);
        }
    }

    private void siftUp(int i) {
        while (i > 0) {
            int parent = (i - 1) / 2;
            if (heapKeys[i] > heapKeys[parent]) {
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
            int largest = i;

            if (left < size && heapKeys[left] > heapKeys[largest]) {
                largest = left;
            }
            if (right < size && heapKeys[right] > heapKeys[largest]) {
                largest = right;
            }
            if (largest != i) {
                swap(i, largest);
                i = largest;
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
        for (int i = 0; i < pos.length; i++) {
            newPos[i] = pos[i];
        }
        pos = newPos;
    }
}
