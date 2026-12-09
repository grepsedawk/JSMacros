// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.client.util;

public final class Clamp {
    private Clamp() {
    }

    public static int clamp(int value, int min, int max) {
        return Math.min(Math.max(value, min), max);
    }

    public static double clamp(double value, double min, double max) {
        return value < min ? min : Math.min(value, max);
    }
}
