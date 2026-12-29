package bons.spaceprogram.compat.client;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.14.1 (bug sweep T38): what config/bons_space_program-shader-warmup.txt says about the title-screen shader build
 * ({@link ShaderWarmup}), and what a start has left to do. It was written only after the last world, so a build that was cut
 * off (the owner 2026-12-29: 60-80 s a world, the window closed as "not responding" in the sixth of eight) began again at the
 * first world at every start. Written after every world now; "left=" names the worlds that this round has not built yet.
 *
 * <p>A round goes once through the list. The worlds that failed in it are tried again in the next one, {@link #MAX_ATTEMPTS}
 * rounds in all (2.6.17 D3); a round that was cut off goes on where it stopped and stays the same round. No Minecraft classes
 * here: tools/warmuptest checks it without the game.
 */
final class WarmupStamp {
    static final int MAX_ATTEMPTS = 2;

    enum Kind { FRESH, RESUME, RETRY, DONE, GIVEN_UP }

    /** todo = the worlds to build now; failed = the ones that failed in the round so far; rounds = finished rounds with failures. */
    record Plan(Kind kind, List<String> todo, List<String> failed, int rounds) {
    }

    private WarmupStamp() {
    }

    /** What to do with this stamp ("" when there is none); all = the whole list in building order. */
    static Plan plan(String text, String fingerprint, List<String> all) {
        if (!fingerprint.equals(line(text, "fingerprint="))) {
            return new Plan(Kind.FRESH, List.copyOf(all), List.of(), 0);
        }
        List<String> left = list(line(text, "left="));
        List<String> failed = list(line(text, "failed="));
        int attempts = attempts(text, failed);
        if (!left.isEmpty()) {
            return new Plan(Kind.RESUME, left, failed, Math.max(attempts - 1, 0));
        }
        if (failed.isEmpty()) {
            return new Plan(Kind.DONE, List.of(), List.of(), 0);
        }
        return attempts >= MAX_ATTEMPTS ? new Plan(Kind.GIVEN_UP, List.of(), failed, attempts) : new Plan(Kind.RETRY, failed, List.of(), attempts);
    }

    /** The stamp after a world: left = the worlds still to build in this round (none: the round is over). */
    static String text(String fingerprint, String built, String states, List<String> left, List<String> failed, int rounds, String times) {
        StringBuilder sb = new StringBuilder("# Bons Space Program: the worlds' shaders were built at the title screen for this shader configuration;"
                + " delete this file to build them again\n");
        sb.append("fingerprint=").append(fingerprint).append("\nbuilt=").append(built).append("\nstates=").append(states).append('\n');
        if (!left.isEmpty()) {
            sb.append("left=").append(String.join(",", left)).append('\n');
        }
        if (!failed.isEmpty()) {
            sb.append("failed=").append(String.join(",", failed)).append('\n');
        }
        if (!failed.isEmpty() || !left.isEmpty()) {
            sb.append("attempts=").append(rounds + 1).append('\n');
        }
        return sb.append(times).toString();
    }

    private static int attempts(String text, List<String> failed) {
        try {
            return Integer.parseInt(String.valueOf(line(text, "attempts=")));
        } catch (NumberFormatException e) {
            return failed.isEmpty() ? 0 : 1;
        }
    }

    private static List<String> list(String value) {
        List<String> out = new ArrayList<>();
        if (value != null) {
            for (String s : value.split(",")) {
                if (!s.isBlank()) {
                    out.add(s.trim());
                }
            }
        }
        return out;
    }

    /** The value of a "key=" line, or null. */
    private static String line(String text, String key) {
        for (String line : text.split("\n")) {
            if (line.startsWith(key)) {
                return line.substring(key.length()).trim();
            }
        }
        return null;
    }
}
