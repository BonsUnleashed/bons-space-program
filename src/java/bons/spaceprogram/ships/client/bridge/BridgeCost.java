package bons.spaceprogram.ships.client.bridge;

/** 2.8.10 (B8): what the bridge displays cost the render thread, for the log (they are drawn on it alone). */
public final class BridgeCost {
    private static long consoles;
    private static long consoleNanos;
    private static long maps;
    private static long mapNanos;
    private static long corners;
    private static long batches;
    private static long textNanos;

    private BridgeCost() {
    }

    static void console(long nanos) {
        consoles++;
        consoleNanos += nanos;
    }

    /** From every display's end: corners of light it wrote, in how many batches, and the time its text took (part of its own time). */
    static void parts(int lit, int drawn, long text) {
        corners += lit;
        batches += drawn;
        textNanos += text;
    }

    static void map(long nanos) {
        maps++;
        mapNanos += nanos;
    }

    /** Empty when no display was drawn. */
    public static String report() {
        if (consoles + maps == 0) {
            return "";
        }
        return "console displays drawn " + consoles + " times, mean " + (consoles == 0 ? 0 : consoleNanos / consoles / 1000) + " us; star maps "
                + maps + " times, mean " + (maps == 0 ? 0 : mapNanos / maps / 1000) + " us; per display " + corners / (consoles + maps) + " corners in " + batches / (consoles + maps) + " batches, text "
                + textNanos / (consoles + maps) / 1000 + " us";
    }

    public static void reset() {
        consoles = consoleNanos = maps = mapNanos = corners = batches = textNanos = 0;
    }
}
