package com.example.zombiepursuit;

import java.util.HashSet;
import java.util.Set;

/**
 * A named, typed slot on an entity's synced data tag.
 *
 * <p>Play the role of 1.20.1's {@code SynchedEntityData#defineId} + {@code EntityDataAccessor} pair without
 * touching vanilla's synched-data registry: vanilla zombies cannot grow new data items, and the original mod
 * only got away with it by calling the private {@code define()} reflectively through a mapping hole.</p>
 *
 * <p>Values live in {@link ZombiePursuitData#SYNCED}, which is serialized with the entity and mirrored to
 * tracking clients, so both sides see the same value.</p>
 *
 * <p>The 1.20.1 original handed out a fresh numeric id per {@code defineId} call, so two channels could carry
 * the same <em>field name</em> and still be independent. Here the key <em>is</em> the identity, so keys must be
 * unique across the whole mod — a duplicate silently merges two systems into one slot. {@link #USED_KEYS} turns
 * that into a loud log line instead of a mystery (this is exactly how the sick-zombie poses got clobbered by the
 * climb animation state).</p>
 */
public final class ZombieChannel<T> {
    private static final Set<String> USED_KEYS = new HashSet<>();
    final String key;
    final T defaultValue;

    private ZombieChannel(String key, T defaultValue) {
        if (!USED_KEYS.add(key)) {
            ZombiePursuitMod.LOG.error(
                    "Duplicate synced channel key '{}': two systems share one slot and will overwrite each other. "
                            + "Give one of them a unique key.", key);
        }
        this.key = key;
        this.defaultValue = defaultValue;
    }

    public static ZombieChannel<Boolean> flag(String key) {
        return new ZombieChannel<>(key, Boolean.FALSE);
    }

    public static ZombieChannel<Integer> counter(String key) {
        return new ZombieChannel<>(key, 0);
    }

    /** Convenience for the common {@code defineId(...)} call shape. */
    public static ZombieChannel<Boolean> of(String key, boolean defaultValue) {
        return new ZombieChannel<>(key, defaultValue);
    }
}
