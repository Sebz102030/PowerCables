package com.power.powercables.conduit;

/** When an item conduit side is allowed to extract, depending on the redstone signal at the bundle. */
public enum RedstoneControl {
    IGNORED("ignored"),
    ON_SIGNAL("on_signal"),
    ON_NO_SIGNAL("on_no_signal"),
    NEVER("never");

    private static final RedstoneControl[] VALUES = values();
    private final String id;

    RedstoneControl(String id) {
        this.id = id;
    }

    public boolean allows(boolean powered) {
        return switch (this) {
            case IGNORED -> true;
            case ON_SIGNAL -> powered;
            case ON_NO_SIGNAL -> !powered;
            case NEVER -> false;
        };
    }

    public RedstoneControl next() {
        return VALUES[(ordinal() + 1) % VALUES.length];
    }

    public String translationKey() {
        return "redstone_control.powercables." + id;
    }

    public static RedstoneControl byOrdinal(int i) {
        return i >= 0 && i < VALUES.length ? VALUES[i] : IGNORED;
    }
}
