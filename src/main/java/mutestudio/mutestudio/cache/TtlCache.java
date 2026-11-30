package mutestudio.mutestudio.cache;

import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.LongSupplier;

public final class TtlCache<K, V> {

    private record Entry<V>(V value, long expiresAt) {
    }

    private final Map<K, Entry<V>> entries = new ConcurrentHashMap<>();
    private final LongSupplier clock;
    private volatile long ttlMillis;
    private volatile int maxSize;

    public TtlCache(long ttlMillis, int maxSize) {
        this(ttlMillis, maxSize, System::currentTimeMillis);
    }

    public TtlCache(long ttlMillis, int maxSize, LongSupplier clock) {
        this.clock = clock;
        configure(ttlMillis, maxSize);
    }

    public void configure(long ttlMillis, int maxSize) {
        if (ttlMillis <= 0) throw new IllegalArgumentException("TTL должен быть больше нуля");
        if (maxSize <= 0) throw new IllegalArgumentException("Размер кэша должен быть больше нуля");
        this.ttlMillis = ttlMillis;
        this.maxSize = maxSize;
        trim();
    }

    public Optional<V> get(K key) {
        Entry<V> entry = entries.get(key);
        if (entry == null) return Optional.empty();
        if (entry.expiresAt <= clock.getAsLong()) {
            entries.remove(key, entry);
            return Optional.empty();
        }
        return Optional.of(entry.value);
    }

    public V get(K key, Function<K, V> loader) {
        Optional<V> cached = get(key);
        if (cached.isPresent()) return cached.get();
        V value = loader.apply(key);
        put(key, value);
        return value;
    }

    public void put(K key, V value) {
        entries.put(key, new Entry<>(value, clock.getAsLong() + ttlMillis));
        if (entries.size() > maxSize) trim();
    }

    public long remainingMillis(K key) {
        Entry<V> entry = entries.get(key);
        return entry == null ? 0 : Math.max(0, entry.expiresAt - clock.getAsLong());
    }

    public void invalidate(K key) {
        entries.remove(key);
    }

    public void invalidateAll() {
        entries.clear();
    }

    public int size() {
        return entries.size();
    }

    public void cleanup() {
        long now = clock.getAsLong();
        entries.entrySet().removeIf(e -> e.getValue().expiresAt <= now);
    }

    private void trim() {
        cleanup();
        int overflow = entries.size() - maxSize;
        if (overflow <= 0) return;
        entries.entrySet().stream()
                .sorted(Comparator.comparingLong(e -> e.getValue().expiresAt))
                .limit(overflow)
                .map(Map.Entry::getKey)
                .toList()
                .forEach(entries::remove);
    }
}
