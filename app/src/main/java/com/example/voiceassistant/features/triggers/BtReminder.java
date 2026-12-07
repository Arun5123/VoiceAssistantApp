package com.example.voiceassistant.features.triggers;

/**
 * "Buy milk when I connect to the car": one task tied to a Bluetooth device connecting or
 * disconnecting. The target is a kind ("CAR", "EARBUDS"...) or one device ("name:JBL Flip 5"). Pure Java.
 */
final class BtReminder {
    static final String NAME_PREFIX = "name:";

    final String id;
    final String task;
    /** A {@link DeviceKind} name, or {@link #NAME_PREFIX} + the device's Bluetooth name. */
    final String target;
    /** True for "when I connect", false for "when I disconnect". */
    final boolean connect;
    final long created;
    /** Last time it went off (0 = never); Bluetooth links flap, so a repeat within minutes is ignored. */
    final long lastFired;

    BtReminder(String id, String task, String target, boolean connect, long created, long lastFired) {
        this.id = id;
        this.task = task;
        this.target = target;
        this.connect = connect;
        this.created = created;
        this.lastFired = lastFired;
    }

    BtReminder fired(long when) {
        return new BtReminder(id, task, target, connect, created, when);
    }

    /** The device's name for a one-device reminder, else null. */
    String deviceName() {
        return target.startsWith(NAME_PREFIX) ? target.substring(NAME_PREFIX.length()) : null;
    }

    DeviceKind kind() {
        if (deviceName() != null) return null;
        try {
            return DeviceKind.valueOf(target);
        } catch (IllegalArgumentException e) {
            return DeviceKind.OTHER;
        }
    }

    /** "the car", "your earbuds", "JBL Flip 5". */
    String label(boolean tamil) {
        String n = deviceName();
        return n != null ? n : kind().label(tamil);
    }
}
