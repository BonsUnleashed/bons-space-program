package bons.spaceprogram.compat.client;

import bons.spaceprogram.compat.CompatConfig;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 2.6.18 (space sweep 7 A18 c, lane air_big): spore fall in Mars' aeronos cathedral (a Martian Hollow; the surface stays
 * lifeless). Once a Minecraft day (every twenty minutes), at dusk (day time 12000 to 14400, two minutes: the same moment
 * for every player of the world), the hall exhales:
 * <ul>
 *   <li>spores fall like slow glowing rain through the air above the player (AirParticle SINK, full-bright, twinkling;
 *       6 a tick at the peak, 2 at Decreased particles, none at Minimal);</li>
 *   <li>the bulbs pulse: the tendril and chandelier bulbs, sporebeds and sporelings within 24 blocks (found by 48 random
 *       cells a tick, at most 40 followed) flare in a wave running out from the player every 1.5 s;</li>
 *   <li>the hall's hum deepens (a low warped-forest drone swelling and fading with it).</li>
 * </ul>
 * A client effect keyed to the day time: nothing is placed, nothing grows, no block changes.
 */
public final class SporeFall {
    private static final ResourceLocation CATHEDRAL = new ResourceLocation("bons_space_program", "mars_aeronos_cathedral");
    private static final String[] BULB_IDS = {"tendril_bulb", "chandelier_bulb", "velvet_sporebed", "sporeling"};
    private static final int START = 12000;
    private static final int LENGTH = 2400;
    private static final int MAX_BULBS = 40;
    private static final Map<Long, BlockPos> BULBS = new HashMap<>();
    private static Block[] bulbs;
    private static AirSounds.Loop swell;
    private static long ticks;
    private static long spores;
    private static long pulses;

    private SporeFall() {
    }

    static void reset() {
        BULBS.clear();
        if (swell != null) {
            swell.end();
        }
    }

    static String report() {
        return ticks == 0 ? "" : "spore fall: " + ticks + " ticks, spores " + spores + ", bulb pulses " + pulses;
    }

    /** 0..1 over the exhale: up in 15 s, down over the last 30 s. */
    static float exhale(ClientLevel level) {
        int t = Math.floorMod(SkyClient.dayTime(level) - START, 24000);
        if (t >= LENGTH) {
            return 0F;
        }
        return Math.max(0F, Math.min(1F, Math.min(t / 300F, (LENGTH - t) / 600F)));
    }

    private static Block[] bulbs() {
        if (bulbs == null) {
            java.util.List<Block> found = new java.util.ArrayList<>();
            for (String id : BULB_IDS) {
                Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("bons_space_program", id));
                if (b != null && b != Blocks.f_50016_) {
                    found.add(b);
                }
            }
            bulbs = found.toArray(new Block[0]);
        }
        return bulbs;
    }

    private static boolean bulb(BlockState s) {
        for (Block b : bulbs()) {
            if (s.m_60713_(b)) {
                return true;
            }
        }
        return false;
    }

    private static ResourceLocation biome(ClientLevel level, BlockPos pos) {
        return level.m_204166_(pos).m_203543_().map(ResourceKey::m_135782_).orElse(null);
    }

    static void tick(Minecraft mc, ClientLevel level) {
        Vec3 cam = mc.f_91063_.m_109153_().m_90583_();
        BlockPos at = BlockPos.m_274446_(cam);
        float env = CompatConfig.sporeFall() && SkyClient.is(level, SkyClient.MARS) && CATHEDRAL.equals(biome(level, at)) ? exhale(level) : 0F;
        if (env <= 0.01F) {
            if (swell != null) {
                swell.end();
            }
            if (!BULBS.isEmpty() && !SkyClient.is(level, SkyClient.MARS)) {
                BULBS.clear();
            }
            return;
        }
        if (mc.m_91104_()) {
            return;
        }
        ticks++;
        swell = AirSounds.keep(swell, "air.cathedral.exhale", SoundSource.AMBIENT, 0.03F);
        swell.set(0.28F * env, 0.6F);
        ParticleStatus status = mc.f_91066_.m_231929_().m_231551_();
        if (status == ParticleStatus.MINIMAL) {
            return;
        }
        int div = status == ParticleStatus.DECREASED ? 3 : 1;
        RandomSource r = level.f_46441_;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int n = Math.round(10F * env) / div;   // 2.6.18 photo review: 6 -> 10 a tick, spores twice as big (AirStyles)
        for (int k = 0; k < n; k++) {
            double x = cam.f_82479_ + (r.m_188500_() - 0.5) * 40.0;
            double y = cam.f_82480_ + 3.0 + r.m_188500_() * 23.0;
            double z = cam.f_82481_ + (r.m_188500_() - 0.5) * 40.0;
            pos.m_122169_(x, y, z);
            if (!level.m_8055_(pos).m_60795_() || !CATHEDRAL.equals(biome(level, pos))) {
                continue;   // in the hall's air only
            }
            AirParticle p = AirParticle.make(level, x, y, z, 0, 0, 0, AirStyles.SPORE_FALL, AirParticle.KIND_MOTE);
            if (p != null) {
                mc.f_91061_.m_107344_(p);
                spores++;
            }
        }
        // the bulbs: find them, then pulse them in a wave out from the player
        for (int i = 0; i < 48 && BULBS.size() < MAX_BULBS; i++) {
            pos.m_122178_(at.m_123341_() + r.m_188503_(16) - r.m_188503_(16), at.m_123342_() + r.m_188503_(12) - r.m_188503_(12),
                    at.m_123343_() + r.m_188503_(16) - r.m_188503_(16));
            if (bulb(level.m_8055_(pos))) {
                BULBS.put(pos.m_121878_(), pos.m_7949_());
            }
        }
        BULBS.values().removeIf(b -> b.m_123331_(at) > 28 * 28);
        long now = level.m_46467_();
        int made = 0;
        for (BlockPos b : BULBS.values()) {
            double d = Math.sqrt(b.m_123331_(at));
            if (Math.floorMod(now + (long) (d * 2.0), 30L) != 0L || made >= MAX_BULBS / div) {
                continue;
            }
            AirParticle p = AirParticle.make(level, b.m_123341_() + 0.5, b.m_123342_() + 0.5, b.m_123343_() + 0.5, 0, 0, 0, AirStyles.BULB_PULSE,
                    AirParticle.KIND_MOTE);
            if (p != null) {
                mc.f_91061_.m_107344_(p);
                pulses++;
                made++;
            }
        }
    }
}
