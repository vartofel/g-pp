package com.teamping.client;

import net.minecraft.util.math.Vec3d;

import java.util.ArrayDeque;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Client-side marker list. Positions are only used for players the client cannot see as entities. */
final class Markers {
    /** Remote positions are drawn this far in the past, to smooth out uneven network delivery. */
    private static final long DELAY_MS = 150;
    private static final long TIMEOUT_MS = 2000;

    private static final Map<UUID, Tracked> MARKERS = new HashMap<>();

    private Markers() {}

    private record Sample(long time, Vec3d pos) {}

    static final class Tracked {
        Relay.Update data;
        private final ArrayDeque<Sample> samples = new ArrayDeque<>();
        /** Difference between our clock and the sender's, taken from the fastest packet seen. */
        private long offset = Long.MAX_VALUE;
        private long received;

        /** Smooth position for this frame. */
        Vec3d position() {
            long time = now() - offset - DELAY_MS;
            Sample before = null;
            for (Sample after : samples) {
                if (after.time >= time) {
                    if (before == null) return after.pos;
                    // Teleport (e.g. ender pearl over 32 blocks): jump instead of sliding.
                    if (before.pos.squaredDistanceTo(after.pos) > 1024) return after.pos;
                    return before.pos.lerp(after.pos, (double) (time - before.time) / (after.time - before.time));
                }
                before = after;
            }
            return before.pos;
        }
    }

    private static long now() {
        return System.nanoTime() / 1_000_000;
    }

    static void update(Relay.Update data) {
        Tracked tracked = MARKERS.get(data.id());
        if (tracked == null || !tracked.data.dim().equals(data.dim())) {
            tracked = new Tracked();
            MARKERS.put(data.id(), tracked);
        }
        tracked.data = data;
        tracked.received = now();
        // The slow upward creep lets the estimate recover if the connection gets slower for good.
        long measured = tracked.received - data.time();
        tracked.offset = tracked.offset == Long.MAX_VALUE ? measured : Math.min(tracked.offset + 1, measured);
        tracked.samples.addLast(new Sample(data.time(), new Vec3d(data.x(), data.y(), data.z())));
        while (tracked.samples.size() > 20) tracked.samples.removeFirst();
    }

    static void tick() {
        long now = now();
        MARKERS.values().removeIf(t -> now - t.received > TIMEOUT_MS);
    }

    static void remove(UUID owner) {
        MARKERS.remove(owner);
    }

    static void clear() {
        MARKERS.clear();
    }

    static Collection<Tracked> all() {
        return MARKERS.values();
    }
}
