package com.power.powercables.compat.ae2;

import appeng.api.networking.GridHelper;
import appeng.api.networking.IGridConnection;
import appeng.api.networking.IGridNode;
import javax.annotation.Nullable;

/** Small helpers for virtual (not in-world) AE2 grid connections between our nodes. */
final class GridLinks {
    private GridLinks() {}

    static boolean alive(@Nullable IGridConnection connection, IGridNode node) {
        return connection != null && node.getConnections().contains(connection);
    }

    static boolean connected(IGridNode a, IGridNode b) {
        for (IGridConnection connection : a.getConnections()) {
            if (connection.getOtherSide(a) == b) {
                return true;
            }
        }
        return false;
    }

    static void destroy(@Nullable IGridConnection connection) {
        if (connection == null) {
            return;
        }
        try {
            connection.destroy();
        } catch (RuntimeException ignored) {
            // already gone together with one of its nodes
        }
    }

    /**
     * Makes sure 'current' links 'self' to 'target' (or nothing when target is null).
     * @return the connection to keep in the caller's field
     */
    @Nullable
    static IGridConnection ensure(@Nullable IGridConnection current, @Nullable IGridNode self, @Nullable IGridNode target) {
        if (self == null) {
            return null;
        }
        if (current != null && (!alive(current, self) || target == null || current.getOtherSide(self) != target)) {
            destroy(current);
            current = null;
        }
        if (current == null && target != null && target != self && !connected(self, target)) {
            try {
                current = GridHelper.createConnection(self, target);
            } catch (RuntimeException alreadyConnectedOrInvalid) {
                current = null;
            }
        }
        return current;
    }
}
