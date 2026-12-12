package com.power.powercables.storage;

public enum IoMode {
    BOTH("both"),
    INPUT("input"),
    OUTPUT("output"),
    DISABLED("disabled");

    private static final IoMode[] VALUES = values();
    private final String id;

    IoMode(String id) {
        this.id = id;
    }

    public boolean canInput() {
        return this == BOTH || this == INPUT;
    }

    public boolean canOutput() {
        return this == BOTH || this == OUTPUT;
    }

    public IoMode next() {
        return VALUES[(ordinal() + 1) % VALUES.length];
    }

    public IoMode previous() {
        return VALUES[(ordinal() + VALUES.length - 1) % VALUES.length];
    }

    public String translationKey() {
        return "io_mode.powercables." + id;
    }

    /** Short label for the GUI buttons ("IO", "In", "Out", "Off"). */
    public String shortKey() {
        return "io_mode.powercables.short." + id;
    }

    public static IoMode byOrdinal(int i) {
        return i >= 0 && i < VALUES.length ? VALUES[i] : BOTH;
    }
}
