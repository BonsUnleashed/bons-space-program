package bons.spaceprogram.living;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Bloom days (2.6.18, space sweep 7 A15 g): every eighth day a world blooms. The day comes from the level's day time
 * (no saved state); each world has its own offset, so the worlds bloom on different days. On a bloom day the plants
 * shed spores into the air round them (client, from the blocks' animateTick), every harvested pod is ripe again (its
 * regrowth tick is never scheduled past the next bloom day's dawn), and a player who arrives in a blooming world sees a
 * line on the action bar. The brighter glow of a bloom day is the shader's (see the lane notes).
 */
@Mod.EventBusSubscriber(modid = "bons_space_program")
public final class LivingBloom {
    /** Worlds whose arrival line is shown (Mars is left out: its plants live only in the Hollows). */
    static final Set<String> ANNOUNCED = Set.of("cosmos:venuslands", "cosmos:glacio_lands", "cosmos:europa_lands", "cosmos:j_1900",
            "cosmos:jupiterlands", "cosmos:saturn_lands", "cosmos:uranus_lands", "cosmos:neptune_lands", "cosmos:j_1407blands");

    private LivingBloom() {
    }

    static long day(Level level) {
        return Math.floorDiv(level.m_46468_(), 24000L);
    }

    static int offset(ResourceKey<Level> dimension) {
        return Math.floorMod(dimension.m_135782_().toString().hashCode(), 8);
    }

    public static boolean isBloomDay(Level level) {
        return Math.floorMod(day(level) + offset(level.m_46472_()), 8L) == 0L;
    }

    /** Ticks from now to the dawn of the next bloom day of this level. */
    public static long ticksToNextBloom(Level level) {
        long d = day(level) + 1;
        int off = offset(level.m_46472_());
        while (Math.floorMod(d + off, 8L) != 0L) {
            d++;
        }
        return d * 24000L - level.m_46468_();
    }

    /** A regrowth delay between min and max ticks, but never past the next bloom day's dawn. */
    public static int regrowDelay(Level level, int min, int max) {
        int d = min + level.m_213780_().m_188503_(max - min + 1);
        return (int) Math.max(20L, Math.min((long) d, ticksToNextBloom(level)));
    }

    /** Client: on a bloom day a plant now and then sheds a spore into the air round it. */
    public static void spores(Level level, BlockPos pos, RandomSource r) {
        if (r.m_188503_(4) != 0 || !isBloomDay(level)) {
            return;
        }
        ParticleOptions p = particle(level);
        level.m_7106_(p, pos.m_123341_() + r.m_188500_(), pos.m_123342_() + 0.3D + r.m_188500_(), pos.m_123343_() + r.m_188500_(),
                0.0D, 0.01D, 0.0D);
    }

    static ParticleOptions particle(Level level) {
        switch (level.m_46472_().m_135782_().toString()) {
            case "cosmos:marslands":
                return ParticleTypes.f_175833_;      // spore blossom air: the cathedral's pink spores
            case "cosmos:venuslands":
                return ParticleTypes.f_123784_;      // crimson spores: red-brown pollen in the haze
            case "cosmos:glacio_lands":
                return ParticleTypes.f_123785_;      // warped spores: cyan-green, the aurora pods' colour
            case "cosmos:europa_lands":
                return ParticleTypes.f_175827_;      // glow: points of light in the dark water
            case "cosmos:j_1900":
                return ParticleTypes.f_175829_;      // wax off: pale sparks over the metal-eating crusts
            default:
                return ParticleTypes.f_175828_;      // wax on: amber motes round the giants' colonies
        }
    }

    @SubscribeEvent
    public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        announce(event.getEntity());
    }

    @SubscribeEvent
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        announce(event.getEntity());
    }

    private static void announce(Player player) {
        Level level = player.m_9236_();
        String id = level.m_46472_().m_135782_().toString();
        if (level.f_46443_ || !ANNOUNCED.contains(id) || !isBloomDay(level)) {
            return;
        }
        player.m_5661_(Component.m_237115_("bons_space_program.living.bloom." + level.m_46472_().m_135782_().m_135815_()), true);
    }
}
