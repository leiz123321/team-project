package view.stage;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Keeps the things that were asked for most recently and lets the rest go.
 * What was let go is made again when it is asked for again, so the cache
 * only ever costs time, and how much memory it holds does not depend on how
 * much memory the program was given.
 *
 * <p>Any number of threads may ask at once. A thing the cache holds is made
 * by one thread; another thread asking for it meanwhile waits and gets the
 * same one.
 *
 * @param <V> what is kept
 */
final class RecentCache<V> {
    private final Map<String, Holder<V>> holders = new HashMap<>();
    private final int limit;
    private final int kept;
    private long uses;

    /**
     * Creates a cache.
     *
     * @param limit how many things the cache may hold before it lets some go
     * @param kept how many of them, the most recently asked for, it then keeps
     */
    RecentCache(int limit, int kept) {
        if (kept < 1 || kept > limit) {
            throw new IllegalArgumentException("a cache keeps at least one thing and at most its limit");
        }
        this.limit = limit;
        this.kept = kept;
    }

    /**
     * Returns the thing with a key, making it if the cache does not hold it.
     *
     * @param key the key
     * @param maker makes the thing
     * @return the thing
     */
    V get(String key, Supplier<V> maker) {
        Holder<V> holder;
        synchronized (this) {
            holder = this.holders.get(key);
            if (holder == null) {
                trim();
                holder = new Holder<>();
                this.holders.put(key, holder);
            }
            this.uses++;
            holder.lastUse = this.uses;
        }
        // Made outside the lock of the cache, so that other things can be asked for meanwhile.
        synchronized (holder) {
            if (holder.value == null) {
                holder.value = maker.get();
            }
            return holder.value;
        }
    }

    /**
     * How many things the cache holds.
     *
     * @return the number
     */
    synchronized int size() {
        return this.holders.size();
    }

    /** Lets the things go that were asked for longest ago, once the cache is at its limit. */
    private void trim() {
        if (this.holders.size() >= this.limit) {
            long[] lastUses = this.holders.values().stream().mapToLong(holder -> holder.lastUse).sorted().toArray();
            long oldestKept = lastUses[lastUses.length - this.kept];
            this.holders.values().removeIf(holder -> holder.lastUse < oldestKept);
        }
    }

    /** One thing of the cache; the holder is the lock for making it. */
    private static final class Holder<V> {
        private V value;
        private long lastUse;
    }
}
