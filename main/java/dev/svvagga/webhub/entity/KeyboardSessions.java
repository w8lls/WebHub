package dev.svvagga.webhub.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import dev.svvagga.webhub.utilities.Log;
import dev.svvagga.webhub.utilities.data.BlockSide;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Server-side exclusive keyboard sessions.
 * <p>
 * Several players may use a laser pointer on one screen at the same time, but
 * the keyboard is an exclusive resource: exactly ONE player per screen side
 * can type at any moment. A session is acquired when the keyboard block is
 * right-clicked, kept alive by heartbeats from the open keyboard GUI, and
 * released when the GUI closes, the player disconnects or the holder goes
 * stale (crashed GUI - the next contender steals the dead session).
 */
public final class KeyboardSessions {

    /** After this many ms without a heartbeat (and with the holder gone) the session can be stolen. */
    private static final long STALE_MS = 15000L;

    public static final class Session {
        public UUID player;
        public String name;
        long lastHeartbeat;

        Session(UUID player, String name) {
            this.player = player;
            this.name = name;
            this.lastHeartbeat = System.currentTimeMillis();
        }

        boolean isStale() {
            return System.currentTimeMillis() - lastHeartbeat > STALE_MS;
        }
    }

    private static final Map<String, Session> SESSIONS = new HashMap<>();

    private static String keyOf(BlockPos pos, BlockSide side) {
        return pos.getX() + "," + pos.getY() + "," + pos.getZ() + "|" + side.ordinal();
    }

    /**
     * Acquires (or heartbeats) the session for a player.
     *
     * @return null when the lock was granted to {@code player},
     *         otherwise the session currently holding the lock.
     */
    public static synchronized Session acquire(BlockPos pos, BlockSide side, ServerPlayer player) {
        String key = keyOf(pos, side);
        Session s = SESSIONS.get(key);

        if (s != null) {
            boolean samePlayer = s.player.equals(player.getGameProfile().id());

            if (!samePlayer) {
                ServerPlayer holder = player.level().getServer().getPlayerList().getPlayer(s.player);
                boolean holderGone = holder == null || holder.isRemoved() || holder.hasDisconnected();

                if (!holderGone && !s.isStale())
                    return s; // somebody else is actively typing

                Log.info("Keyboard session at %s (%s) was held by %s but is stale; taking over",
                        key, s.name, s.name);
            }
        }

        SESSIONS.put(key, new Session(player.getGameProfile().id(), player.getGameProfile().name()));
        return null;
    }

    /** Heartbeat from an open keyboard GUI: keeps the session alive. */
    public static synchronized void heartbeat(BlockPos pos, BlockSide side, UUID player) {
        Session s = SESSIONS.get(keyOf(pos, side));
        if (s != null && s.player.equals(player))
            s.lastHeartbeat = System.currentTimeMillis();
    }

    public static synchronized void release(BlockPos pos, BlockSide side, UUID player) {
        String key = keyOf(pos, side);
        Session s = SESSIONS.get(key);
        if (s != null && s.player.equals(player))
            SESSIONS.remove(key);
    }

    /** Called when a player disconnects: drops every session they held. */
    public static synchronized void releaseAll(UUID player) {
        Iterator<Map.Entry<String, Session>> it = SESSIONS.entrySet().iterator();
        while (it.hasNext()) {
            if (it.next().getValue().player.equals(player))
                it.remove();
        }
    }

    private KeyboardSessions() {
    }
}
