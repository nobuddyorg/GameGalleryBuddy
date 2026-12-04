package me.games.collection

/** Least-recently-used map that forgets the oldest entry once it holds more than maxSize. */
class LruCache<K, V> extends LinkedHashMap<K, V> {
    final int maxSize

    LruCache(int maxSize) {
        super(1024, 0.75f, true)
        this.maxSize = maxSize
    }

    /** A thread-safe LRU map. */
    static <K, V> Map<K, V> synchronizedOf(int maxSize) {
        Collections.synchronizedMap(new LruCache<K, V>(maxSize))
    }

    @Override
    protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
        this.size() > maxSize
    }
}
