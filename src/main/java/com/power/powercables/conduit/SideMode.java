package com.power.powercables.conduit;

/** Per-side behaviour of one conduit. */
public enum SideMode {
    BOTH("both"),
    EXTRACT("extract"),
    INSERT("insert"),
    DISCONNECTED("disconnected");

    private static final SideMode[] VALUES = values();
    private final String id;

    SideMode(String id) {
        this.id = id;
    }

    /** The network may pull from the neighbouring block. */
    public boolean canExtract() {
        return this == BOTH || this == EXTRACT;
    }

    /** The network may push into the neighbouring block. */
    public boolean canInsert() {
        return this == BOTH || this == INSERT;
    }

    public String translationKey() {
        return "side_mode.powercables." + id;
    }

    public static SideMode byOrdinal(int i) {
        return i >= 0 && i < VALUES.length ? VALUES[i] : BOTH;
    }
}
