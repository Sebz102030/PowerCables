package com.power.powercables.util;

import java.util.function.BooleanSupplier;

/** Lets common code (item tooltips) ask for the Shift key without loading client classes on a server. */
public final class ClientKeys {
    /** Replaced by the client during client setup. Always false on a dedicated server. */
    public static volatile BooleanSupplier shiftDown = () -> false;

    private ClientKeys() {}

    public static boolean isShiftDown() {
        return shiftDown.getAsBoolean();
    }
}
