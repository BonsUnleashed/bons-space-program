package bons.spaceprogram.compat;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 2.4.0 (C3, space sweep 3; the owner 2026-10-22 "do it"): lightning in the gas giants' clouds.
 *
 * <p>The gas giants had no weather to see: a fog over a dim floor (tour captures 2026-10-21). In every world of
 * gas_giant_lightning, each player sees a bolt every min..max ticks (three times as often while the world's own storm runs,
 * PlanetWeather): visual only (the flash and the thunder, no fire, no damage, nothing struck), 48 to 160 blocks away, at a
 * height near the player's. Server thread only.
 *
 * <p>2.5.1 (space sweep 4 review): a bolt goes to its player's client only and never into the world. 2.4.0 added real bolts
 * to the level: one beyond the simulation distance (the server: 8 chunks) never ticked, so it never went away, and the next time it
 * was sent to a client it flashed and thundered again; and every player near another saw the other's bolts too (four crew
 * = four times the rate). Now the client gets the bolt the way the server's entity tracker would send it, ticks it (flash
 * and thunder) and discards it itself; it lands inside the simulation distance, where a client ticks it.
 *
 * <p>2.6.18 (space sweep 7 VE5 / MA7, the owner 2026-11-22 "DO IT ALL!"): a row may strike only inside the world's own storm
 * (",storm", and every row of the new storm_lightning list), and a row may be sheet lightning (",sheet"): a flash inside
 * the haze, sent to that player's client only (CompatNetwork.Flash), with no bolt, no sound and nothing on the ground.
 * Defaults: Venus' acid storm gets forks (drawn violet on the client, VioletBoltMixin), Mars' dust storm sheet lightning.
 * A storm "runs" from half strength on (PlanetWeather.stormStrength: the rain level, or the dust of a dust storm); while it
 * does not, a storm-only row keeps no timer, so the first bolt comes one interval after the storm has built up.
 */
public final class GasGiantSkies {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static final double NEAR = 48.0;
    private static final double FAR = 160.0;
    /**
     * 2.6.18 (space sweep 7 A9 / A18 b, lane air_big): the giants' belts and great storms (the a9 lane's biomes: five
     * belts, Jupiter's Great Red Spot, Saturn's hexagon, Neptune's Great Dark Spot). A gas_giant_lightning row strikes
     * three times as often for a player standing in one (storm_biome_lightning); with a squall too it stays three times.
     */
    private static final net.minecraft.tags.TagKey<net.minecraft.world.level.biome.Biome> STORM_BIOMES = net.minecraft.tags.TagKey.m_203882_(
            net.minecraft.core.registries.Registries.f_256952_, new ResourceLocation("bons_space_program", "storm_lightning"));
    private static long stormBiomeTimers;

    /** One row: ticks between two bolts, strikes only in the world's storm, a sheet flash instead of a bolt. */
    record Row(int min, int max, boolean stormOnly, boolean sheet) {
    }

    private static List<? extends String> source;
    private static List<? extends String> stormSource;
    private static Map<ResourceKey<Level>, Row> rows = Map.of();
    private static final Map<UUID, Long> NEXT = new HashMap<>();
    private static long bolts;
    private static long flashes;

    private GasGiantSkies() {
    }

    private static Map<ResourceKey<Level>, Row> rows() {
        List<? extends String> giants = CompatConfig.gasGiantLightning();
        List<? extends String> storms = CompatConfig.stormLightning();
        if (giants != source || storms != stormSource) {
            Map<ResourceKey<Level>, Row> out = new HashMap<>();
            parse(giants, false, "gas_giant_lightning", out);
            parse(storms, true, "storm_lightning", out);
            rows = Map.copyOf(out);
            source = giants;
            stormSource = storms;
        }
        return rows;
    }

    /** "dimension=min-max[,storm][,sheet]"; a world listed twice keeps its first row. */
    static void parse(List<? extends String> list, boolean stormOnly, String key, Map<ResourceKey<Level>, Row> out) {
        for (String row : list) {
            try {
                String[] kv = row.split("=", 2);
                String[] parts = kv[1].split(",");
                String[] ab = parts[0].trim().split("-");
                int a = Math.max(20, Integer.parseInt(ab[0].trim()));
                int b = Math.max(a, Integer.parseInt(ab[ab.length - 1].trim()));
                boolean storm = stormOnly;
                boolean sheet = false;
                for (int i = 1; i < parts.length; i++) {
                    switch (parts[i].trim().toLowerCase(Locale.ROOT)) {
                        case "storm" -> storm = true;
                        case "sheet" -> sheet = true;
                        default -> throw new IllegalArgumentException("unknown flag '" + parts[i].trim() + "'");
                    }
                }
                ResourceKey<Level> dim = ResourceKey.m_135785_(net.minecraft.core.registries.Registries.f_256858_,
                        new ResourceLocation(kv[0].trim()));
                if (out.putIfAbsent(dim, new Row(a, b, storm, sheet)) != null) {
                    LOG.warn("Bons Space Program [compat]: {} entry '{}': that world has a lightning row already; this one is ignored", key, row);
                }
            } catch (RuntimeException e) {
                LOG.warn("Bons Space Program [compat]: {} entry '{}' not understood ({})", key, row, e.toString());
            }
        }
    }

    /** Level tick end (server). */
    static void levelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) {
            return;
        }
        Row row = rows().get(level.m_46472_());
        if (row == null || level.m_6907_().isEmpty()) {
            return;
        }
        long now = level.m_46467_();
        float strength = PlanetWeather.stormStrength(level);
        boolean storm = level.m_46471_() || strength >= 0.5F;   // the 2.4.0 rule (isRaining), and a dust storm at half strength
        boolean stormRuns = strength >= 0.5F;
        RandomSource random = level.f_46441_;
        for (ServerPlayer p : level.m_6907_()) {
            if (p.m_5833_()) {
                continue;
            }
            UUID id = p.m_20148_();
            if (row.stormOnly() && !stormRuns) {
                NEXT.remove(id);   // no storm: no timer; the first bolt comes one interval after the storm has built up
                continue;
            }
            Long next = NEXT.get(id);
            // a timer from another world's (longer) interval, or a game time set back, is simply restarted
            boolean due = next != null && now >= next;
            if (next != null && !due && next - now <= row.max()) {
                continue;
            }
            if (due) {
                if (row.sheet()) {
                    flash(level, p, random);
                } else {
                    strike(level, p, random);
                }
            }
            int delay = Mth.m_216287_(random, row.min(), row.max());
            // 2.6.18 (lane air_big): x3 in a belt or a great storm as well as in the world's storm (a squall); never beyond x3
            boolean stormBiome = !row.stormOnly() && CompatConfig.stormBiomeLightning() && level.m_204166_(p.m_20183_()).m_203656_(STORM_BIOMES);
            if (stormBiome) {
                stormBiomeTimers++;
            }
            NEXT.put(id, now + delayFor(delay, storm, stormBiome, row.stormOnly()));
        }
    }

    private static void strike(ServerLevel level, ServerPlayer p, RandomSource random) {
        LightningBolt bolt = EntityType.f_20465_.m_20615_(level);   // its own entity id; never added to the level
        if (bolt == null) {
            return;
        }
        // inside the simulation distance (getSimulationDistance), a chunk short of its edge: a client ticks entities there
        double far = Math.max(16.0, Math.min(FAR, (level.m_7654_().m_6846_().m_184213_() - 1) * 16.0 - 8.0));
        double near = Math.min(NEAR, far * 0.5);
        double angle = random.m_188500_() * Math.PI * 2.0;
        double distance = near + random.m_188500_() * (far - near);
        double x = p.m_20185_() + Math.cos(angle) * distance;
        double z = p.m_20189_() + Math.sin(angle) * distance;
        double y = Mth.m_14008_(p.m_20186_() - 24.0 + random.m_188500_() * 72.0, level.m_141937_() + 8, level.m_151558_() - 8);
        bolt.m_20219_(new net.minecraft.world.phys.Vec3(x, y, z));   // moveTo(Vec3)
        bolt.m_20874_(true);
        p.f_8906_.m_9829_(new ClientboundAddEntityPacket(bolt));   // connection.send: this player's client only
        bolts++;
    }

    /**
     * 2.6.18 (MA7): sheet lightning, a flash somewhere inside the haze (a dust storm pulls the fog in to 40 blocks), above
     * the player's head; the client lights the haze (client/SheetLightning). Nothing is created on the server.
     */
    private static void flash(ServerLevel level, ServerPlayer p, RandomSource random) {
        double angle = random.m_188500_() * Math.PI * 2.0;
        double distance = 24.0 + random.m_188500_() * 40.0;
        double x = p.m_20185_() + Math.cos(angle) * distance;
        double z = p.m_20189_() + Math.sin(angle) * distance;
        double y = Mth.m_14008_(p.m_20186_() + 6.0 + random.m_188500_() * 30.0, level.m_141937_() + 8, level.m_151558_() - 8);
        CompatNetwork.send(p, new CompatNetwork.Flash(x, y, z));
        flashes++;
    }

    /** Player gone or another world: their timer restarts there. */
    static void forget(ServerPlayer player) {
        NEXT.remove(player.m_20148_());
    }

    static void clear() {
        if (bolts > 0 || flashes > 0) {
            LOG.info("Bons Space Program [compat]: planet lightning this run: {} bolts, {} sheet flashes, {} timers set three times faster in a "
                    + "belt or great storm", bolts, flashes, stormBiomeTimers);
        }
        NEXT.clear();
        bolts = 0;
        flashes = 0;
        stormBiomeTimers = 0;
    }

    /** 2.6.18 (lane air_big, rig): {bolts, sheet flashes, timers set in a storm biome} of this run. */
    public static long[] counters() {
        return new long[] {bolts, flashes, stormBiomeTimers};
    }

    /** 2.6.18 (lane air_big, rig): the delay rule for one timer, as levelTick applies it. */
    public static int delayFor(int delay, boolean storm, boolean stormBiome, boolean stormOnly) {
        return (storm || stormBiome) && !stormOnly ? Math.max(20, delay / 3) : delay;
    }
}
