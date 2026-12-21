package bons.spaceprogram.compat;

/**
 * 2.6.18 (space sweep 7, lane air): what the server's packets tell the client's air effects, in plain fields (common
 * code: no client class is referenced here, so CompatNetwork stays loadable on a dedicated server). The client reads them
 * in its tick (client/SheetLightning; lane air_big: client/SkyClient for CompatNetwork.Sky and SkyEvent).
 */
public final class AirSignals {
    private static volatile double flashX;
    private static volatile double flashY;
    private static volatile double flashZ;
    private static volatile int flashes;
    // 2.6.18 (lane air_big): the latest sky state, and the last few sky events (a ring of 8, read by a counter)
    private static volatile CompatNetwork.Sky sky;
    private static volatile int skies;
    private static final CompatNetwork.SkyEvent[] EVENTS = new CompatNetwork.SkyEvent[8];
    private static volatile int events;

    private AirSignals() {
    }

    /** CompatNetwork.Flash (main thread): the latest sheet flash; the counter tells the client a new one arrived. */
    static void flash(double x, double y, double z) {
        flashX = x;
        flashY = y;
        flashZ = z;
        flashes++;
    }

    public static int flashCount() {
        return flashes;
    }

    public static double flashX() {
        return flashX;
    }

    public static double flashY() {
        return flashY;
    }

    public static double flashZ() {
        return flashZ;
    }

    /** CompatNetwork.Sky (main thread). */
    static void sky(CompatNetwork.Sky state) {
        sky = state;
        skies++;
    }

    public static int skyCount() {
        return skies;
    }

    public static CompatNetwork.Sky sky() {
        return sky;
    }

    /** CompatNetwork.SkyEvent (main thread). */
    static void event(CompatNetwork.SkyEvent event) {
        EVENTS[events & 7] = event;
        events++;
    }

    public static int eventCount() {
        return events;
    }

    /** Event number n (0-based, as counted by eventCount); null once it has been overwritten (more than 8 behind). */
    public static CompatNetwork.SkyEvent event(int n) {
        return n < 0 || events - n > 8 || n >= events ? null : EVENTS[n & 7];
    }

    /** Logout: nothing of the last server stays. */
    public static void reset() {
        sky = null;
    }
}
