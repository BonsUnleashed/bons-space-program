package bons.spaceprogram.darkearth.client;

import bons.spaceprogram.darkearth.DarkEarth;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Dark Earth's plants answer the weather (A19), client side only, near the player and under the Particles setting:
 * <ul>
 *   <li>in the rain, the lantern fruit of the trees and the tips of the glow reeds shed glow motes that rise from them,
 *       and now and then a reed chimes;</li>
 *   <li>for three minutes after the rain, a low mist drifts up from still water (the fens, the rivers, the pools).</li>
 * </ul>
 * Six columns sampled a tick in the rain (three after it) within 24 blocks; nothing on the server, nothing saved.
 */
public final class DarkEarthWeather {
    static final int RADIUS = 24;
    static final long AFTER_TICKS = 3600L;
    /** The glow reed's chime head and the lantern trees' fruit (Dark Earth's own Living Worlds forms). */
    static final ResourceLocation REED_TIP = new ResourceLocation(DarkEarth.ID, "dark_earth_glow_reed_tip");
    static final ResourceLocation FRUIT = new ResourceLocation(DarkEarth.ID, "dark_earth_lantern_fruit");
    private static long lastRain = Long.MIN_VALUE / 2;
    private static Block reedTip;
    private static Block fruitBlock;
    private static boolean looked;

    private DarkEarthWeather() {
    }

    /** ClientTickEvent, Forge bus (DarkEarthClient). */
    static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.m_91087_();
        ClientLevel level = mc.f_91073_;
        LocalPlayer player = mc.f_91074_;
        if (player == null || !DarkEarth.is(level)) {
            return;
        }
        long now = level.m_46467_();
        boolean raining = level.m_46722_(1.0F) > 0.2F;
        if (raining) {
            lastRain = now;
        }
        boolean after = !raining && now >= lastRain && now - lastRain < AFTER_TICKS;
        if (!raining && !after) {
            return;
        }
        if (!looked) {
            looked = true;
            reedTip = ForgeRegistries.BLOCKS.getValue(REED_TIP);
            if (reedTip == Blocks.f_50016_) {
                reedTip = null;             // a defaulted registry: an unknown id answers air, which would match every gap
            }
            fruitBlock = ForgeRegistries.BLOCKS.getValue(FRUIT);
            if (fruitBlock == Blocks.f_50016_) {
                fruitBlock = null;
            }
        }
        RandomSource r = level.m_213780_();
        int px = (int) Math.floor(player.m_20185_());
        int py = (int) Math.floor(player.m_20186_());
        int pz = (int) Math.floor(player.m_20189_());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int samples = raining ? 6 : ((now & 3L) == 0L ? 3 : 0);
        for (int i = 0; i < samples; i++) {
            int x = px + r.m_188503_(2 * RADIUS + 1) - RADIUS;
            int z = pz + r.m_188503_(2 * RADIUS + 1) - RADIUS;
            int top = level.m_6924_(Heightmap.Types.MOTION_BLOCKING, x, z);
            if (Math.abs(top - py) > 40) {
                continue;
            }
            if (raining) {
                rainAnswer(level, r, pos, x, top, z);
            } else {
                pos.m_122178_(x, top - 1, z);
                if (level.m_8055_(pos).m_60713_(Blocks.f_49990_)) {
                    level.m_7106_(ParticleTypes.f_123796_, x + r.m_188500_(), top + 0.05D, z + r.m_188500_(), 0.0D, 0.004D, 0.0D);
                }
            }
        }
    }

    /** From four blocks above the column's top (reeds do not block motion) down through the canopy. */
    private static void rainAnswer(ClientLevel level, RandomSource r, BlockPos.MutableBlockPos pos, int x, int top, int z) {
        for (int y = top + 4; y > top - 10; y--) {
            pos.m_122178_(x, y, z);
            BlockState s = level.m_8055_(pos);
            boolean fruit = fruitBlock != null && s.m_60713_(fruitBlock);
            boolean reed = reedTip != null && s.m_60713_(reedTip);
            if (!fruit && !reed) {
                continue;
            }
            for (int k = 0; k < 2; k++) {
                level.m_7106_(ParticleTypes.f_175827_, x + r.m_188500_(), y + 0.2D + r.m_188500_() * 0.6D, z + r.m_188500_(),
                        0.0D, 0.03D + r.m_188500_() * 0.03D, 0.0D);
            }
            if (reed && r.m_188503_(40) == 0) {
                level.m_7785_(x + 0.5D, y + 0.5D, z + 0.5D, SoundEvents.f_144243_, SoundSource.AMBIENT, 0.35F,
                        1.4F + r.m_188501_() * 0.4F, false);
            }
            return;
        }
    }
}
