package bons.spaceprogram.compat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * W12 (Ad Astra sweep): weather that exists on Cosmic Horizons' worlds.
 *
 * <p>Vanilla gives every other dimension a DerivedLevelData that reads the overworld's rain flags (its setters do
 * nothing), and ServerLevel.advanceWeatherCycle moves each skylit level's own rain level toward those shared flags. So
 * every skylit Cosmic Horizons world rained exactly when the overworld did: invisibly (Cosmic Horizons draws nothing
 * where "weather" is false) but for real (fires out, cauldrons filled, Ad Astra acid rain where tagged).
 *
 * <p>For the worlds this manages, ServerWeatherMixin hands advanceWeatherCycle to {@link #tick}: an own cycle per world
 * (clear -> 10 s announcement -> storm -> clear) saved in the world's data folder, the level's rain level moved at
 * vanilla's 0.01 per tick toward it, and vanilla's own weather packets sent the same way vanilla sends them (to that
 * dimension only, which is what Forge 47's ServerLevel does too). Everything that asks the level whether it rains
 * (Level.isRaining = rain level > 0.2, isRainingAt, precipitation ticks, the client's renderer) then follows the
 * planet's storm. Thunder stays off. A dust storm (Mars) has no precipitation: its strength is synced in
 * CompatNetwork.Dust and drawn on the client only.
 *
 * <p>2.6.18 (space sweep 7 A17 / A18, lane air_big; the owner 2026-11-22 "DO IT ALL!"). Nothing below adds a gameplay effect:
 * every storm keeps exactly its effects and its timing.
 * <ul>
 *   <li><b>Fronts (A18 a):</b> the last {@link #FRONT_TICKS} ticks of a storm world's clear phase are its front; the
 *       client draws the wall of haze arriving and the rising voice from the phase timing in CompatNetwork.Sky (sent at
 *       every phase change, when the front begins, when doWeatherCycle flips and to a player who arrives). The cycle's
 *       durations are not touched: the front is carved from the end of the clear phase the cycle drew anyway.</li>
 *   <li><b>Squalls (A18 b):</b> a fourth kind, dry like the dust kind (no rain, no precipitation, nothing on the ground):
 *       its strength is the dust kind's (stormStrength), so GasGiantSkies' gas_giant_lightning rows strike three times as
 *       often while it blows at half strength or more (the existing x3 rule, nothing beyond it). Cycles come from the new
 *       key planet_squall_cycles (Jupiter, Saturn, J-1407b); the strength reaches the client in CompatNetwork.Sky, never
 *       as a dust storm.</li>
 *   <li><b>Sky events (A17 c / d):</b> worlds of planet_sky_events run meteor showers (a few minutes every hour or two;
 *       now and then one low impact somewhere near a player, sent as CompatNetwork.SkyEvent) and quakes (a thump felt by
 *       everyone in that world), counted down with the weather (doWeatherCycle) and saved with the world. Visuals and
 *       sound only: no block changes, no crater, no entity, no damage. Pluto is refused whatever the config says (the
 *       owner's question "wind or silence" is open).</li>
 * </ul>
 */
public final class PlanetWeather {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    public static final String DATA_NAME = "bons_space_weather";
    static final int BREW_TICKS = 200;
    static final float RAIN_STEP = 0.01F;     // vanilla's rate (storm full in 5 s, isRaining after 1 s)
    static final float DUST_STEP = 0.005F;    // a dust storm (and a squall) builds over 10 s
    /** 2.6.18 (A18 a): the front: the last 60 s of a storm world's clear phase, before the 10 s announcement. */
    public static final int FRONT_TICKS = 1200;
    /** 2.6.18: the owner's open question (Q5): no event on Pluto, whatever the config lists. */
    public static final ResourceLocation PLUTO = new ResourceLocation("cosmos", "plutowastelands");
    private static final ResourceLocation MARS = new ResourceLocation("cosmos", "marslands");
    public enum Kind { STORM, DUST, CLEAR, SQUALL }
    /** 2.6.18 (A17 c / d): the sky events of planet_sky_events. */
    public enum Event { SHOWER, QUAKE }

    public record Profile(Kind kind, int clearMin, int clearMax, int stormMin, int stormMax) {
    }

    /** 2.6.18: one row of planet_sky_events; impactChance is the shower's chance of one low impact (0 for quakes). */
    public record EventRow(Event event, int gapMin, int gapMax, int lenMin, int lenMax, float impactChance) {
    }

    private static final Profile CLEAR = new Profile(Kind.CLEAR, 0, 0, 0, 0);
    private static final Profile VANILLA = new Profile(Kind.CLEAR, -1, -1, -1, -1);
    private static List<? extends String> cyclesSource;
    private static List<? extends String> squallSource;
    private static List<? extends String> namespacesSource;
    private static List<? extends String> eventsSource;
    private static Map<String, Profile> cycles = Map.of();
    private static Set<String> namespaces = Set.of();
    private static Map<String, List<EventRow>> eventRows = Map.of();
    /** Asked by every level every tick: the answer per dimension key, dropped whenever either config list changes. */
    private static final Map<ResourceKey<Level>, Profile> PROFILES = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<ServerLevel, State> STATES = new IdentityHashMap<>();
    private static final Set<ServerLevel> SNAPPED = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Map<ResourceKey<Level>, Float> DUST_SENT = new HashMap<>();
    /** 2.6.18: what CompatNetwork.Sky last told each world's players (phase, front, running, squall, shower). */
    private static final Map<ServerLevel, Long> SKY_SENT = new IdentityHashMap<>();
    private static final Map<ServerLevel, Float> SQUALL_SENT = new IdentityHashMap<>();
    private static long showers;
    private static long impacts;
    private static long impactsUnseen;
    private static long quakes;
    private static long skyPackets;

    private PlanetWeather() {
    }

    // ------------------------------------------------------------------ configuration

    private static void refresh() {
        List<? extends String> c = CompatConfig.planetWeatherCycles();
        List<? extends String> q = CompatConfig.planetSquallCycles();
        if (c != cyclesSource || q != squallSource) {
            Map<String, Profile> out = new HashMap<>();
            parseCycles(c, "planet_weather_cycles", out);
            parseCycles(q, "planet_squall_cycles", out);
            cycles = Map.copyOf(out);
            cyclesSource = c;
            squallSource = q;
            PROFILES.clear();
        }
        List<? extends String> n = CompatConfig.planetWeatherNamespaces();
        if (n != namespacesSource) {
            namespaces = Set.copyOf(n);
            namespacesSource = n;
            PROFILES.clear();
        }
        List<? extends String> e = CompatConfig.planetSkyEvents();
        if (e != eventsSource) {
            eventRows = parseEvents(e);
            eventsSource = e;
        }
    }

    /** "dimension=kind,clearMin-clearMax,stormMin-stormMax"; a world named by an earlier list keeps that row. */
    private static void parseCycles(List<? extends String> list, String key, Map<String, Profile> out) {
        for (String row : list) {
            try {
                String[] kv = row.split("=", 2);
                String[] parts = kv[1].split(",");
                Kind kind = Kind.valueOf(parts[0].trim().toUpperCase(Locale.ROOT));
                int[] clear = kind == Kind.CLEAR ? new int[] {0, 0} : range(parts[1]);
                int[] storm = kind == Kind.CLEAR ? new int[] {0, 0} : range(parts[2]);
                if (out.putIfAbsent(kv[0].trim(), new Profile(kind, clear[0], clear[1], storm[0], storm[1])) != null) {
                    LOG.warn("Bons Space Program [compat]: {} entry '{}': that world has a weather cycle already; this one is ignored", key, row);
                }
            } catch (RuntimeException e) {
                LOG.warn("Bons Space Program [compat]: {} entry '{}' not understood ({}); that world keeps no own storms", key, row, e.toString());
            }
        }
    }

    /**
     * 2.6.18: "dimension=shower,gapMin-gapMax,lenMin-lenMax[,impactChance]" or "dimension=quake,gapMin-gapMax,lenMin-lenMax"
     * (ticks). Pluto's rows are refused. Public for the rig (fixture AirBig2618).
     */
    public static Map<String, List<EventRow>> parseEvents(List<? extends String> list) {
        Map<String, List<EventRow>> out = new HashMap<>();
        for (String row : list) {
            try {
                String[] kv = row.split("=", 2);
                String dim = kv[0].trim();
                if (PLUTO.toString().equals(dim)) {
                    LOG.warn("Bons Space Program [compat]: planet_sky_events entry '{}' refused: Pluto has no sky events", row);
                    continue;
                }
                String[] parts = kv[1].split(",");
                Event ev = Event.valueOf(parts[0].trim().toUpperCase(Locale.ROOT));
                int[] gap = range(parts[1]);
                int[] len = range(parts[2]);
                float chance = ev == Event.SHOWER ? (parts.length > 3 ? Float.parseFloat(parts[3].trim()) : 0.35F) : 0F;
                List<EventRow> rows = out.computeIfAbsent(dim, k -> new ArrayList<>());
                if (rows.stream().anyMatch(r -> r.event() == ev)) {
                    LOG.warn("Bons Space Program [compat]: planet_sky_events entry '{}': that world has a {} row already; this one is ignored", row,
                            ev.name().toLowerCase(Locale.ROOT));
                    continue;
                }
                rows.add(new EventRow(ev, gap[0], gap[1], Math.max(20, len[0]), Math.max(20, len[1]), Math.max(0F, Math.min(1F, chance))));
            } catch (RuntimeException e) {
                LOG.warn("Bons Space Program [compat]: planet_sky_events entry '{}' not understood ({})", row, e.toString());
            }
        }
        Map<String, List<EventRow>> frozen = new HashMap<>();
        out.forEach((k, v) -> frozen.put(k, List.copyOf(v)));
        return Map.copyOf(frozen);
    }

    private static int[] range(String text) {
        String[] ab = text.trim().split("-");
        int a = Math.max(20, Integer.parseInt(ab[0].trim()));
        int b = Math.max(a, Integer.parseInt(ab[ab.length - 1].trim()));
        return new int[] {a, b};
    }

    /** The world's weather profile: its own cycle, CLEAR (a managed namespace), or null = vanilla. */
    public static Profile profile(ResourceKey<Level> dim) {
        refresh();
        Profile p = PROFILES.computeIfAbsent(dim, key -> {
            ResourceLocation id = key.m_135782_();
            Profile own = cycles.get(id.toString());
            return own != null ? own : namespaces.contains(id.m_135827_()) ? CLEAR : VANILLA;
        });
        return p == VANILLA ? null : p;
    }

    /** 2.6.18: the sky events of a world (empty for Pluto and for every world planet_sky_events does not name). */
    public static List<EventRow> events(ResourceKey<Level> dim) {
        refresh();
        if (PLUTO.equals(dim.m_135782_())) {
            return List.of();
        }
        return eventRows.getOrDefault(dim.m_135782_().toString(), List.of());
    }

    public static boolean manages(ServerLevel level) {
        return CompatConfig.planetWeather() && profile(level.m_46472_()) != null;
    }

    /** A dry storm (no precipitation): Mars' dust storm, the giants' squalls. */
    private static boolean dry(Kind kind) {
        return kind == Kind.DUST || kind == Kind.SQUALL;
    }

    /**
     * 2.6.18 (space sweep 7 VE5 / MA7, GasGiantSkies' storm-only lightning): how strong this world's own storm blows now,
     * 0..1: the dust of a dust world or the wind of a squall world, otherwise the level's rain level (which follows the
     * planet's storm in a managed storm world and vanilla's weather elsewhere).
     */
    public static float stormStrength(ServerLevel level) {
        Profile p = CompatConfig.planetWeather() ? profile(level.m_46472_()) : null;
        if (p != null && dry(p.kind())) {
            State s = STATES.get(level);
            return s == null ? 0F : s.dust;
        }
        return level.m_46722_(1.0F);
    }

    /**
     * 2.12.0 (N5, the weather mast): this world's own storm clock. {ticks until the storm (0 while it blows), ticks the storm
     * still lasts (0 before it)}; {-1, 0} = this world has no storms; null = vanilla's weather, not ours.
     */
    public static long[] outlook(ServerLevel level) {
        if (!CompatConfig.planetWeather()) {
            return null;
        }
        Profile p = profile(level.m_46472_());
        if (p == null) {
            return null;
        }
        if (p.kind() == Kind.CLEAR) {
            return new long[] {-1L, 0L};
        }
        State s = state(level);
        if (s.phase == State.STORM) {
            return new long[] {0L, Math.max(1L, s.ticks)};
        }
        return new long[] {s.phase == State.BREWING ? Math.max(1L, s.ticks) : Math.max(0L, s.ticks) + BREW_TICKS, 0L};
    }

    // ------------------------------------------------------------------ the per-world state, saved with the world

    static final class State extends SavedData {
        static final int CLEAR_PHASE = 0;
        static final int BREWING = 1;
        static final int STORM = 2;
        int phase;
        int ticks;
        float level;   // the strength when last saved (rain for storms, dust for dry storms): restored at load
        float dust;
        boolean started;
        // 2.6.18 (A17 c / d): sky events; -1 = not drawn yet (the first tick draws a gap)
        int showerNext = -1;
        int showerLeft;
        int showerLen;
        int showerSeed;
        int impactAt = -1;
        int quakeNext = -1;
        /** 2.6.18: counts set() calls (not saved): part of the sky signature, so a command that moves the clock resyncs clients. */
        int gen;
        /** 2.6.18 photo review (not saved): the yaw to face a front set with a bearing; NaN = from upwind. */
        float frontYaw = Float.NaN;

        static State load(CompoundTag tag) {
            State s = new State();
            s.phase = Math.max(0, Math.min(STORM, tag.m_128451_("Phase")));
            s.ticks = tag.m_128451_("Ticks");
            s.level = Math.max(0F, Math.min(1F, tag.m_128457_("Level")));
            // 2.14.0 (bug sweep O2-3): a world without storms is saved as CLEAR with nothing left; given a storm row later it
            // counted as "the clear time is over" and the storm was announced in the first tick
            s.started = s.ticks > 1 || s.phase != CLEAR_PHASE;
            // older saves have none of these: the first tick draws the gaps
            s.showerNext = tag.m_128441_("ShowerNext") ? tag.m_128451_("ShowerNext") : -1;
            s.showerLeft = Math.max(0, tag.m_128451_("ShowerLeft"));
            s.showerLen = Math.max(s.showerLeft, tag.m_128451_("ShowerLen"));
            s.showerSeed = tag.m_128451_("ShowerSeed");
            s.impactAt = tag.m_128441_("ImpactAt") ? tag.m_128451_("ImpactAt") : -1;
            s.quakeNext = tag.m_128441_("QuakeNext") ? tag.m_128451_("QuakeNext") : -1;
            return s;
        }

        @Override
        public CompoundTag m_7176_(CompoundTag tag) {
            tag.m_128405_("Phase", phase);
            tag.m_128405_("Ticks", ticks);
            tag.m_128350_("Level", level);
            // 2.6.18: extra tags; 2.6.17 and older ignore them
            tag.m_128405_("ShowerNext", showerNext);
            tag.m_128405_("ShowerLeft", showerLeft);
            tag.m_128405_("ShowerLen", showerLen);
            tag.m_128405_("ShowerSeed", showerSeed);
            tag.m_128405_("ImpactAt", impactAt);
            tag.m_128405_("QuakeNext", quakeNext);
            return tag;
        }

        void set(int newPhase, int newTicks) {
            phase = newPhase;
            ticks = Math.max(1, newTicks);
            started = true;
            gen++;
            m_77762_();
        }
    }

    static State state(ServerLevel level) {
        State s = STATES.get(level);
        if (s == null) {
            s = level.m_8895_().m_164861_(State::load, State::new, DATA_NAME);
            STATES.put(level, s);
        }
        return s;
    }

    private static int between(RandomSource random, int min, int max) {
        return max <= min ? min : min + random.m_188503_(max - min + 1);
    }

    private static String name(int phase) {
        return phase == State.STORM ? "STORM" : phase == State.BREWING ? "BREWING" : "CLEAR";
    }

    // ------------------------------------------------------------------ server tick (ServerWeatherMixin)

    /** HEAD of ServerLevel.advanceWeatherCycle: true = this world's weather is ours (vanilla's update is skipped). */
    public static boolean tick(ServerLevel level) {
        Profile p = CompatConfig.planetWeather() ? profile(level.m_46472_()) : null;
        if (p == null) {
            letGo(level);
            return false;
        }
        State s = state(level);
        boolean wasRaining = level.m_46471_();
        float rainBefore = level.m_46722_(1.0F);
        float thunderBefore = level.m_46661_(1.0F);
        boolean running = level.m_46469_().m_46207_(GameRules.f_46150_);
        if (p.kind() == Kind.CLEAR) {
            if (s.phase != State.CLEAR_PHASE) {
                s.set(State.CLEAR_PHASE, 1);
            }
            s.started = false;   // 2.14.0 (O2-3): a storm row given to it later starts with a clear time of its own
        } else if (running) {
            advance(level, p, s);
        } else if (!s.started) {
            // 2.8.7 (bug sweep D1): with doWeatherCycle off a world that never ran its cycle stood at CLEAR with 0 ticks
            // left, which signature() and every client read as a storm front at the announcement point, for good. Its
            // first clear phase is drawn anyway; like every phase it then stands still while the rule is off.
            s.set(State.CLEAR_PHASE, between(level.f_46441_, p.clearMin(), p.clearMax()));
        }
        if (running) {
            skyEvents(level, s);
        }
        boolean storm = s.phase == State.STORM;
        boolean snap = SNAPPED.add(level);   // first tick of this world in this server run: no ramp from prepareWeather's value
        float rain = p.kind() == Kind.STORM ? (snap ? s.level : approach(rainBefore, storm ? 1F : 0F, RAIN_STEP)) : approach(rainBefore, 0F, snap ? 1F : RAIN_STEP);
        float thunder = approach(thunderBefore, 0F, snap ? 1F : RAIN_STEP);
        s.dust = dry(p.kind()) ? (snap ? s.level : approach(s.dust, storm ? 1F : 0F, DUST_STEP)) : 0F;
        s.level = p.kind() == Kind.STORM ? rain : s.dust;
        level.m_46734_(rain);
        level.m_46707_(thunder);
        ResourceKey<Level> dim = level.m_46472_();
        PlayerList players = level.m_7654_().m_6846_();
        // the packets vanilla's advanceWeatherCycle would send, in its order, to this dimension only
        if (rain != rainBefore) {
            players.m_11270_(new ClientboundGameEventPacket(ClientboundGameEventPacket.f_132160_, rain), dim);
        }
        if (thunder != thunderBefore) {
            players.m_11270_(new ClientboundGameEventPacket(ClientboundGameEventPacket.f_132161_, thunder), dim);
        }
        if (wasRaining != level.m_46471_()) {
            players.m_11270_(new ClientboundGameEventPacket(wasRaining ? ClientboundGameEventPacket.f_132155_ : ClientboundGameEventPacket.f_132154_, 0.0F), dim);
            players.m_11270_(new ClientboundGameEventPacket(ClientboundGameEventPacket.f_132160_, rain), dim);
            players.m_11270_(new ClientboundGameEventPacket(ClientboundGameEventPacket.f_132161_, thunder), dim);
        }
        if (p.kind() == Kind.DUST) {   // 2.6.18: only a dust storm is a dust storm on the client (a squall goes in Sky)
            Float sent = DUST_SENT.get(dim);
            float dust = s.dust;
            if (sent == null ? dust > 0F : Math.abs(dust - sent) >= 0.02F || (dust == 0F || dust == 1F) && dust != sent) {
                DUST_SENT.put(dim, dust);
                CompatNetwork.sendToLevel(level, new CompatNetwork.Dust(dim.m_135782_(), dust));
            }
        } else {
            noDust(level);
        }
        syncSky(level, p, s, running);
        return true;
    }

    /** 2.14.0 (bug sweep O2-2): this world's weather is not ours any more (planet_weather switched off, or its row taken away,
     *  while the server runs): the players there hear it once. Before, a dust storm's red fog stayed until they left the world. */
    private static void letGo(ServerLevel level) {
        noDust(level);
        if (SKY_SENT.remove(level) != null) {
            SQUALL_SENT.remove(level);
            CompatNetwork.sendToLevel(level, new CompatNetwork.Sky(level.m_46472_().m_135782_(), (byte) Kind.CLEAR.ordinal(), (byte) State.CLEAR_PHASE,
                    FRONT_TICKS + 1, false, 0F, 0, 0, 0, Float.NaN));
        }
    }

    /** The last dust sent to this world was not zero, and there is no dust storm here now: say so once. */
    private static void noDust(ServerLevel level) {
        Float sent = DUST_SENT.isEmpty() ? null : DUST_SENT.remove(level.m_46472_());
        if (sent != null && sent > 0F) {
            CompatNetwork.sendToLevel(level, new CompatNetwork.Dust(level.m_46472_().m_135782_(), 0F));
        }
    }

    private static float approach(float value, float target, float step) {
        return value < target ? Math.min(target, value + step) : Math.max(target, value - step);
    }

    private static void advance(ServerLevel level, Profile p, State s) {
        RandomSource random = level.f_46441_;
        if (!s.started) {
            s.set(State.CLEAR_PHASE, between(random, p.clearMin(), p.clearMax()));
            return;
        }
        if (--s.ticks > 0) {
            if (s.ticks % 600 == 0) {
                s.m_77762_();
            }
            return;
        }
        switch (s.phase) {
            case State.CLEAR_PHASE -> {
                s.set(State.BREWING, BREW_TICKS);
                announce(level, p);
            }
            case State.BREWING -> s.set(State.STORM, between(random, p.stormMin(), p.stormMax()));
            default -> {
                s.frontYaw = Float.NaN;   // the next front comes from upwind again
                s.set(State.CLEAR_PHASE, between(random, p.clearMin(), p.clearMax()));
            }
        }
        // 2.1.1: debug, not info (every phase change of every planet's weather went to latest.log: ~30 lines an hour)
        LOG.debug("Bons Space Program [compat]: {} weather {} for {} ticks", level.m_46472_().m_135782_(), name(s.phase), s.ticks);
    }

    private static void announce(ServerLevel level, Profile p) {
        ResourceLocation id = level.m_46472_().m_135782_();
        Component text = Component.m_264568_("bons_space_program.weather.gathering." + id.m_135827_() + "." + id.m_135815_(),
                p.kind() == Kind.DUST ? "A dust storm is rising" : p.kind() == Kind.SQUALL ? "A squall is closing in" : "A storm is gathering");
        for (ServerPlayer player : level.m_6907_()) {
            player.m_5661_(text, true);
        }
    }

    // ------------------------------------------------------------------ 2.6.18: sky events (A17 c / d)

    private static void skyEvents(ServerLevel level, State s) {
        List<EventRow> rows = events(level.m_46472_());
        for (EventRow r : rows) {
            if (r.event() == Event.SHOWER) {
                shower(level, s, r);
            } else {
                quake(level, s, r);
            }
        }
    }

    private static void shower(ServerLevel level, State s, EventRow r) {
        RandomSource random = level.f_46441_;
        if (s.showerLeft > 0) {
            s.showerLeft--;
            if (s.impactAt >= 0 && s.showerLeft == s.impactAt) {
                s.impactAt = -1;
                impact(level, random);
            }
            if (s.showerLeft == 0) {
                s.showerNext = between(random, r.gapMin(), r.gapMax());
                s.m_77762_();
                LOG.debug("Bons Space Program [compat]: {} meteor shower over; next in {} ticks", level.m_46472_().m_135782_(), s.showerNext);
            } else if (s.showerLeft % 600 == 0) {
                s.m_77762_();
            }
            return;
        }
        if (s.showerNext < 0) {
            s.showerNext = between(random, r.gapMin(), r.gapMax());
            s.m_77762_();
            return;
        }
        if (--s.showerNext > 0) {
            if (s.showerNext % 600 == 0) {
                s.m_77762_();
            }
            return;
        }
        startShower(level, s, r, between(random, r.lenMin(), r.lenMax()));
    }

    private static void startShower(ServerLevel level, State s, EventRow r, int length) {
        RandomSource random = level.f_46441_;
        s.showerLeft = Math.max(20, length);
        s.showerLen = s.showerLeft;
        s.showerSeed = random.m_188503_(Integer.MAX_VALUE);
        // now and then one comes in low: somewhere in the middle of the shower
        s.impactAt = random.m_188501_() < r.impactChance() ? (int) (s.showerLen * (0.2 + 0.6 * random.m_188500_())) : -1;
        s.showerNext = 0;
        s.m_77762_();
        showers++;
        LOG.debug("Bons Space Program [compat]: {} meteor shower for {} ticks (impact at {})", level.m_46472_().m_135782_(), s.showerLen, s.impactAt);
    }

    /**
     * One low impact near a random player of the world (none there: nothing happens). Visual and sound only. Players in
     * the world's survival / creative modes first; a world with only spectators (a photo rig's camera) gets one too.
     */
    private static void impact(ServerLevel level, RandomSource random) {
        List<ServerPlayer> seen = new ArrayList<>();
        for (ServerPlayer p : level.m_6907_()) {
            if (!p.m_5833_()) {
                seen.add(p);
            }
        }
        if (seen.isEmpty()) {
            seen.addAll(level.m_6907_());
        }
        if (seen.isEmpty()) {
            impactsUnseen++;
            return;
        }
        ServerPlayer near = seen.get(random.m_188503_(seen.size()));
        double angle = random.m_188500_() * Math.PI * 2.0;
        double distance = 140.0 + random.m_188500_() * 240.0;
        double x = near.m_20185_() + Math.cos(angle) * distance;
        double z = near.m_20189_() + Math.sin(angle) * distance;
        float power = 0.6F + random.m_188501_() * 0.4F;
        CompatNetwork.sendToLevel(level, new CompatNetwork.SkyEvent(level.m_46472_().m_135782_(), CompatNetwork.SkyEvent.IMPACT, x, z, power, 0,
                random.m_188503_(Integer.MAX_VALUE)));
        impacts++;
        LOG.debug("Bons Space Program [compat]: {} meteor impact at {} {}", level.m_46472_().m_135782_(), Math.round(x), Math.round(z));
    }

    private static void quake(ServerLevel level, State s, EventRow r) {
        RandomSource random = level.f_46441_;
        if (s.quakeNext < 0) {
            s.quakeNext = between(random, r.gapMin(), r.gapMax());
            s.m_77762_();
            return;
        }
        if (--s.quakeNext > 0) {
            if (s.quakeNext % 600 == 0) {
                s.m_77762_();
            }
            return;
        }
        fireQuake(level, r, random);
        s.quakeNext = between(random, r.gapMin(), r.gapMax());
        s.m_77762_();
    }

    private static void fireQuake(ServerLevel level, EventRow r, RandomSource random) {
        float power = 0.4F + random.m_188501_() * 0.6F;
        int length = between(random, r.lenMin(), r.lenMax());
        CompatNetwork.sendToLevel(level, new CompatNetwork.SkyEvent(level.m_46472_().m_135782_(), CompatNetwork.SkyEvent.QUAKE, 0.0, 0.0, power, length,
                random.m_188503_(Integer.MAX_VALUE)));
        quakes++;
        LOG.debug("Bons Space Program [compat]: {} quake power {} for {} ticks", level.m_46472_().m_135782_(), power, length);
    }

    // ------------------------------------------------------------------ 2.6.18: what the client learns (CompatNetwork.Sky)

    /**
     * The world's sky state, as one number: a change means the clients must hear it again. 2.6.18 fix (photo session B):
     * State.gen is in it, so a command that only moves the clock (front, storm / clear with ticks, a front set again while
     * one already ran) resends the state; before, a client kept the old clock and drew a frozen front at the old progress.
     */
    private static long signature(Profile p, State s, boolean running, float squall) {
        boolean front = p.kind() != Kind.CLEAR && s.phase == State.CLEAR_PHASE && s.ticks <= FRONT_TICKS;
        long sig = s.phase | (front ? 4L : 0L) | (running ? 8L : 0L) | (s.showerLeft > 0 ? 16L : 0L);
        sig |= ((long) s.showerSeed & 0xFFFFFFFL) << 5;
        sig |= ((long) Math.round(squall * 50F)) << 40;
        sig |= ((long) s.gen & 0xFFL) << 48;
        return sig;
    }

    private static void syncSky(ServerLevel level, Profile p, State s, boolean running) {
        float squall = p.kind() == Kind.SQUALL ? s.dust : 0F;
        if (p.kind() == Kind.SQUALL) {
            Float sent = SQUALL_SENT.get(level);
            // as the dust packet: in steps of 0.02, and exactly at 0 and 1
            if (sent != null && Math.abs(squall - sent) < 0.02F && !((squall == 0F || squall == 1F) && squall != sent)) {
                squall = sent;
            }
        }
        long sig = signature(p, s, running, squall);
        Long last = SKY_SENT.get(level);
        if (last != null && last == sig) {
            return;
        }
        SKY_SENT.put(level, sig);
        SQUALL_SENT.put(level, squall);
        if (last == null && p.kind() == Kind.CLEAR && s.showerLeft == 0) {
            return;   // nothing to tell yet about a world with no weather and no shower (arrivals hear it from sendSky)
        }
        CompatNetwork.sendToLevel(level, sky(level, p, s, running, squall));
        skyPackets++;
    }

    private static CompatNetwork.Sky sky(ServerLevel level, Profile p, State s, boolean running, float squall) {
        return new CompatNetwork.Sky(level.m_46472_().m_135782_(), (byte) p.kind().ordinal(), (byte) s.phase, s.ticks, running, squall,
                s.showerLeft, s.showerLen, s.showerSeed, s.frontYaw);
    }

    /** A player arrived in a world (login, respawn, dimension change): its client learns that world's sky state. */
    public static void sendSky(ServerPlayer player) {
        if (player.m_9236_() instanceof ServerLevel level && manages(level)) {
            Profile p = profile(level.m_46472_());
            State s = state(level);
            boolean running = level.m_46469_().m_46207_(GameRules.f_46150_);
            float squall = p.kind() == Kind.SQUALL ? s.dust : 0F;
            CompatNetwork.send(player, sky(level, p, s, running, squall));
            skyPackets++;
        }
    }

    // ------------------------------------------------------------------ vanilla entry points (ServerWeatherMixin)

    /** HEAD of setWeatherParameters (the /weather command run in this world): sets this world's storm instead. */
    public static boolean command(ServerLevel level, int clearTime, int rainTime, boolean raining, boolean thundering) {
        if (!manages(level)) {
            return false;
        }
        Profile p = profile(level.m_46472_());
        if (p.kind() != Kind.CLEAR) {
            force(level, raining || thundering, raining || thundering ? rainTime : clearTime);
        }
        return true;
    }

    /** HEAD of resetWeatherCycle (players slept through the night): the storm ends, as vanilla's rain would. */
    public static boolean sleep(ServerLevel level) {
        if (!manages(level)) {
            return false;
        }
        Profile p = profile(level.m_46472_());
        State s = state(level);
        if (p.kind() != Kind.CLEAR && s.phase != State.CLEAR_PHASE) {
            s.set(State.CLEAR_PHASE, between(level.f_46441_, p.clearMin(), p.clearMax()));
        }
        return true;
    }

    /** /spaceweather and /weather: storm (or clear) now for ticks (<= 0 = a duration from the world's cycle). */
    public static String force(ServerLevel level, boolean storm, int ticks) {
        Profile p = profile(level.m_46472_());
        if (p == null || !CompatConfig.planetWeather()) {
            return level.m_46472_().m_135782_() + " has no own weather (planet_weather off or not a managed world)";
        }
        if (p.kind() == Kind.CLEAR) {
            return level.m_46472_().m_135782_() + " never has storms (no planet_weather_cycles entry)";
        }
        State s = state(level);
        int t = ticks > 0 ? ticks : storm ? between(level.f_46441_, p.stormMin(), p.stormMax()) : between(level.f_46441_, p.clearMin(), p.clearMax());
        s.frontYaw = Float.NaN;
        s.set(storm ? State.STORM : State.CLEAR_PHASE, t);
        LOG.info("Bons Space Program [compat]: {} weather {} for {} ticks (command)", level.m_46472_().m_135782_(), name(s.phase), s.ticks);
        return describe(level);
    }

    /** 2.6.18 (/spaceprogram weather dim front): the front starts now (the storm follows in FRONT_TICKS + 10 s). */
    public static String front(ServerLevel level) {
        return front(level, 0F);
    }

    /**
     * 2.6.18 photo review: a front at a progress that comes from a given direction (the yaw a camera turns to face it)
     * instead of from upwind, so a photo rig can stand where the view that way is open. Until the next weather command.
     */
    public static String front(ServerLevel level, float progress, float yaw) {
        String out = front(level, progress);
        Profile p = profile(level.m_46472_());
        if (p != null && CompatConfig.planetWeather() && p.kind() != Kind.CLEAR) {
            State s = state(level);
            s.frontYaw = ((yaw % 360F) + 360F) % 360F;
            s.gen++;   // resend: only the direction changed
        }
        return out;
    }

    /**
     * 2.6.18 (/spaceprogram weather dim front progress): the front at a progress 0..1 of its FRONT_TICKS + BREW_TICKS
     * window (the client's SkyClient.front): 0 = just begun, 0.86 = the announcement, 1 = the storm. With doWeatherCycle
     * off the clock stands still there (a photo rig's frozen front); with it on the front goes on from there.
     */
    public static String front(ServerLevel level, float progress) {
        Profile p = profile(level.m_46472_());
        if (p == null || !CompatConfig.planetWeather() || p.kind() == Kind.CLEAR) {
            return level.m_46472_().m_135782_() + " has no storm cycle, so no front";
        }
        float f = Math.max(0F, Math.min(1F, progress));
        int left = Math.max(1, Math.round((FRONT_TICKS + BREW_TICKS) * (1F - f)));   // ticks until the storm
        State s = state(level);
        s.frontYaw = Float.NaN;
        if (left > BREW_TICKS) {
            s.set(State.CLEAR_PHASE, left - BREW_TICKS);
        } else {
            s.set(State.BREWING, left);
            announce(level, p);
        }
        LOG.info("Bons Space Program [compat]: {} storm front at {} (command)", level.m_46472_().m_135782_(), String.format(Locale.ROOT, "%.2f", f));
        return describe(level);
    }

    /** 2.6.18 (/spaceprogram weather dim shower [ticks]): a meteor shower now (a world of planet_sky_events only). */
    public static String shower(ServerLevel level, int ticks) {
        EventRow r = row(level, Event.SHOWER);
        if (r == null || !manages(level)) {
            return level.m_46472_().m_135782_() + " has no meteor showers (planet_sky_events, Pluto never)";
        }
        State s = state(level);
        startShower(level, s, r, ticks > 0 ? ticks : between(level.f_46441_, r.lenMin(), r.lenMax()));
        LOG.info("Bons Space Program [compat]: {} meteor shower for {} ticks (command)", level.m_46472_().m_135782_(), s.showerLeft);
        return describe(level);
    }

    /** 2.6.18 (/spaceprogram weather dim impact): one low impact now near a player of that world. */
    public static String impact(ServerLevel level) {
        if (row(level, Event.SHOWER) == null || !manages(level)) {
            return level.m_46472_().m_135782_() + " has no meteor showers (planet_sky_events, Pluto never)";
        }
        long before = impacts;
        impact(level, level.f_46441_);
        return impacts > before ? "meteor impact sent in " + level.m_46472_().m_135782_() : "no player in " + level.m_46472_().m_135782_() + " to see an impact";
    }

    /** 2.6.18 (/spaceprogram weather dim impact x z): one low impact at x z now (a photo rig frames it). */
    public static String impact(ServerLevel level, int x, int z) {
        if (row(level, Event.SHOWER) == null || !manages(level)) {
            return level.m_46472_().m_135782_() + " has no meteor showers (planet_sky_events, Pluto never)";
        }
        RandomSource random = level.f_46441_;
        CompatNetwork.sendToLevel(level, new CompatNetwork.SkyEvent(level.m_46472_().m_135782_(), CompatNetwork.SkyEvent.IMPACT, x + 0.5, z + 0.5,
                0.6F + random.m_188501_() * 0.4F, 0, random.m_188503_(Integer.MAX_VALUE)));
        impacts++;
        LOG.info("Bons Space Program [compat]: {} meteor impact at {} {} (command)", level.m_46472_().m_135782_(), x, z);
        return "meteor impact sent in " + level.m_46472_().m_135782_() + " at " + x + " " + z;
    }

    /**
     * 2.6.18 (/spaceprogram weather dim devil x z): a dust devil at x z now, for two minutes (Mars only; the client draws
     * it on its surface biomes, as the devils of the clock). For photo rigs and tests; nothing else sends it.
     */
    public static String devil(ServerLevel level, int x, int z) {
        if (!manages(level) || !MARS.equals(level.m_46472_().m_135782_())) {
            return "dust devils are Mars' only (" + level.m_46472_().m_135782_() + ")";
        }
        RandomSource random = level.f_46441_;
        CompatNetwork.sendToLevel(level, new CompatNetwork.SkyEvent(level.m_46472_().m_135782_(), CompatNetwork.SkyEvent.DEVIL, x + 0.5, z + 0.5,
                1F, 2400, random.m_188503_(Integer.MAX_VALUE)));
        LOG.info("Bons Space Program [compat]: {} dust devil at {} {} (command)", level.m_46472_().m_135782_(), x, z);
        return "dust devil sent in " + level.m_46472_().m_135782_() + " at " + x + " " + z;
    }

    /** 2.6.18 (/spaceprogram weather dim quake): a quake now. */
    public static String quake(ServerLevel level) {
        EventRow r = row(level, Event.QUAKE);
        if (r == null || !manages(level)) {
            return level.m_46472_().m_135782_() + " has no quakes (planet_sky_events, Pluto never)";
        }
        fireQuake(level, r, level.f_46441_);
        return "quake sent in " + level.m_46472_().m_135782_();
    }

    private static EventRow row(ServerLevel level, Event event) {
        for (EventRow r : events(level.m_46472_())) {
            if (r.event() == event) {
                return r;
            }
        }
        return null;
    }

    /**
     * One status line; the rig parses it ("weather <dim> kind=.. phase=.. ticks=.. rain=.. dust=.. raining=.."). 2.6.18
     * appends: front=<ticks to the front, 0 = on now, - = none> squall=<0..1> shower=<left>/<length> next_shower=<ticks>
     * next_quake=<ticks> (- where the world has none).
     */
    public static String describe(ServerLevel level) {
        Profile p = CompatConfig.planetWeather() ? profile(level.m_46472_()) : null;
        String head = "weather " + level.m_46472_().m_135782_();
        String rain = String.format(Locale.ROOT, "rain=%.2f raining=%s", level.m_46722_(1.0F), level.m_46471_());
        if (p == null) {
            return head + " kind=vanilla " + rain;
        }
        State s = state(level);
        String front = p.kind() == Kind.CLEAR ? "-" : s.phase != State.CLEAR_PHASE ? "-" : String.valueOf(Math.max(0, s.ticks - FRONT_TICKS));
        boolean hasShower = row(level, Event.SHOWER) != null;
        boolean hasQuake = row(level, Event.QUAKE) != null;
        return head + " kind=" + p.kind().name().toLowerCase(Locale.ROOT) + " phase=" + name(s.phase) + " ticks=" + s.ticks + " "
                + rain + String.format(Locale.ROOT, " dust=%.2f", s.dust)
                + " front=" + front + String.format(Locale.ROOT, " squall=%.2f", p.kind() == Kind.SQUALL ? s.dust : 0F)
                + " shower=" + (hasShower ? s.showerLeft + "/" + s.showerLen : "-")
                + " next_shower=" + (hasShower ? (s.showerLeft > 0 ? "0" : String.valueOf(s.showerNext)) : "-")
                + " next_quake=" + (hasQuake ? String.valueOf(s.quakeNext) : "-");
    }

    /** A player arrived in a world (login, respawn, dimension change): its client learns the dust strength there. */
    public static void sendDust(ServerPlayer player) {
        if (player.m_9236_() instanceof ServerLevel level) {
            State s = manages(level) ? STATES.get(level) : null;
            Profile p = s == null ? null : profile(level.m_46472_());
            CompatNetwork.send(player, new CompatNetwork.Dust(level.m_46472_().m_135782_(), s == null || p.kind() != Kind.DUST ? 0F : s.dust));
        }
    }

    public static void clear() {
        if (showers > 0 || quakes > 0 || impacts > 0 || impactsUnseen > 0) {
            LOG.info("Bons Space Program [compat]: planet sky events this run: {} meteor showers, {} impacts sent ({} with nobody there), {} quakes; "
                    + "{} sky state packets", showers, impacts, impactsUnseen, quakes, skyPackets);
        }
        STATES.clear();
        SNAPPED.clear();
        DUST_SENT.clear();
        SKY_SENT.clear();
        SQUALL_SENT.clear();
        showers = impacts = impactsUnseen = quakes = skyPackets = 0;
    }

    /** 2.6.18: the counters of this run, for the rig: {showers, impacts, impacts with nobody there, quakes, sky packets}. */
    public static long[] counters() {
        return new long[] {showers, impacts, impactsUnseen, quakes, skyPackets};
    }

    public static void forAllLevels(MinecraftServer server, java.util.function.Consumer<ServerLevel> each) {
        for (ServerLevel level : server.m_129785_()) {
            each.accept(level);
        }
    }

    /** What the client knows about dust storms (set by CompatNetwork.Dust; read by the client renderer). */
    public static final class ClientSide {
        private static volatile ResourceLocation dimension;
        private static volatile float target;

        private ClientSide() {
        }

        static void dust(ResourceLocation dim, float level) {
            dimension = dim;
            target = level;
        }

        /** Dust strength the server announced for this dimension (0 for any other). */
        public static float dustTarget(ResourceLocation dim) {
            return dim != null && dim.equals(dimension) ? target : 0F;
        }

        public static void reset() {
            dimension = null;
            target = 0F;
        }
    }
}
