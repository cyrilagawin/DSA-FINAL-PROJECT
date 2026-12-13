/**
 * Separate-chaining hash table implemented from scratch (no java.util collections).
 *
 * K/V are stored in singly linked bucket nodes. Collisions are resolved by chaining.
 * Resize/rehash occurs when (size / capacity) > 0.75.
 * Bucket index uses sign-bit masking (hash & 0x7fffffff) so negative hashCode values,
 * including Integer.MIN_VALUE, map to a valid non-negative index.
 */
public class ChainingHashTable<K, V> {

    /** Singly linked node for one bucket chain. */
    private static class Entry<K, V> {
        K key;
        V value;
        Entry<K, V> next;

        Entry(K key, V value, Entry<K, V> next) {
            this.key = key;
            this.value = value;
            this.next = next;
        }
    }

    private Entry<K, V>[] buckets;
    private int size;
    private static final double MAX_LOAD_FACTOR = 0.75;

    @SuppressWarnings("unchecked")
    public ChainingHashTable(int initialCapacity) {
        int cap = initialCapacity;
        if (cap < 1) {
            cap = 1;
        }
        // Raw array creation is required because Java cannot create generic arrays directly.
        this.buckets = (Entry<K, V>[]) new Entry[cap];
        this.size = 0;
    }

    /**
     * Inserts a new key or updates an existing key's value.
     * Existing key => value replaced, size unchanged.
     * New key => node prepended to bucket chain, size increases.
     */
    public void put(K key, V value) {
        ensureCapacityForInsert();

        int index = bucketIndexForKey(key, buckets.length);
        Entry<K, V> current = buckets[index];

        // Scan chain for existing key.
        while (current != null) {
            if (keysEqual(current.key, key)) {
                current.value = value; // update existing key, size unchanged
                return;
            }
            current = current.next;
        }

        // New key: prepend to bucket (O(1) insertion into chain).
        buckets[index] = new Entry<K, V>(key, value, buckets[index]);
        size++;

        // Resize if load factor exceeded after insert.
        if ((double) size / (double) buckets.length > MAX_LOAD_FACTOR) {
            rehash(buckets.length * 2);
        }
    }

    /** Returns the value for key, or null if not present. */
    public V get(K key) {
        int index = bucketIndexForKey(key, buckets.length);
        Entry<K, V> current = buckets[index];
        while (current != null) {
            if (keysEqual(current.key, key)) {
                return current.value;
            }
            current = current.next;
        }
        return null;
    }

    /** Returns true if key exists in the table. */
    public boolean containsKey(K key) {
        int index = bucketIndexForKey(key, buckets.length);
        Entry<K, V> current = buckets[index];
        while (current != null) {
            if (keysEqual(current.key, key)) {
                return true;
            }
            current = current.next;
        }
        return false;
    }

    /**
     * Removes key if present. Returns removed value, or null if missing.
     * Uses a prev pointer to unlink the node from the singly linked chain.
     */
    public V remove(K key) {
        int index = bucketIndexForKey(key, buckets.length);
        Entry<K, V> current = buckets[index];
        Entry<K, V> prev = null;

        while (current != null) {
            if (keysEqual(current.key, key)) {
                if (prev == null) {
                    // Removing head of bucket chain.
                    buckets[index] = current.next;
                } else {
                    // Bypass current node.
                    prev.next = current.next;
                }
                size--;
                return current.value;
            }
            prev = current;
            current = current.next;
        }
        return null;
    }

    public int size() {
        return size;
    }

    /** Current bucket array length (test/diagnostic hook). */
    public int capacity() {
        return buckets.length;
    }

    /** Returns bucket index for a key (test hook). */
    public int bucketIndexForTest(K key) {
        return bucketIndexForKey(key, buckets.length);
    }

    /** Returns number of nodes chained in a bucket (test hook). */
    public int bucketSizeForTest(int bucketIndex) {
        if (bucketIndex < 0 || bucketIndex >= buckets.length) {
            throw new IllegalArgumentException("bucket index out of range: " + bucketIndex);
        }
        int count = 0;
        Entry<K, V> current = buckets[bucketIndex];
        while (current != null) {
            count++;
            current = current.next;
        }
        return count;
    }

    // ---------------- internal helpers ----------------

    private void ensureCapacityForInsert() {
        if ((double) (size + 1) / (double) buckets.length > MAX_LOAD_FACTOR) {
            rehash(buckets.length * 2);
        }
    }

    @SuppressWarnings("unchecked")
    private void rehash(int newCapacity) {
        if (newCapacity < 1) {
            newCapacity = 1;
        }
        Entry<K, V>[] oldBuckets = this.buckets;
        Entry<K, V>[] newBuckets = (Entry<K, V>[]) new Entry[newCapacity];

        // Reinsert every node into the new bucket array.
        // We reuse existing nodes (safe because we only move next pointers into new chains).
        for (int i = 0; i < oldBuckets.length; i++) {
            Entry<K, V> current = oldBuckets[i];
            while (current != null) {
                Entry<K, V> next = current.next; // save next before rewiring
                int newIndex = bucketIndexForKey(current.key, newCapacity);
                current.next = newBuckets[newIndex];
                newBuckets[newIndex] = current;
                current = next;
            }
            oldBuckets[i] = null; // help GC / clarity
        }

        this.buckets = newBuckets;
    }

    private int bucketIndexForKey(K key, int capacity) {
        int hash = (key == null) ? 0 : key.hashCode();
        // Sign-bit mask avoids negative indices (including Integer.MIN_VALUE case).
        int masked = hash & 0x7fffffff;
        return masked % capacity;
    }

    private boolean keysEqual(K a, K b) {
        if (a == b) return true;
        if (a == null || b == null) return false;
        return a.equals(b);
    }
}
