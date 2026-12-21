package bons.spaceprogram.compat;

import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.phys.Vec3;

/**
 * Ad Astra's sulfur creeper (sweep item F5). After its explosion it drains the oxygen tank of every suited player the
 * blast hit by {@code max(0, (7 - distance) * 125)} mB, but the distance it measures is the player's to the player
 * itself (0), so everyone within the blast's hit radius (6 blocks, 12 charged) lost the full 875 mB, behind walls too.
 *
 * <p>Here the distance Ad Astra reads is replaced by an effective one, so that its own formula drains
 * {@code 875 mB x (1 - d / reach) x exposure}: d = creeper (blast centre) to player, reach 7 blocks (12 for a charged
 * creeper, whose blast reaches that far), exposure = Minecraft's explosion exposure of the player seen from the blast
 * centre (Explosion.getSeenPercent, the share of rays to the player's box that no block stops: 0 behind a solid wall).
 * The exposure is taken right after the blast, so blocks the blast destroyed no longer shield the player.
 */
public final class SulfurDrain {
    private static final double AD_ASTRA_REACH = 7.0;

    private SulfurDrain() {
    }

    /** The distance to hand Ad Astra's drain formula {@code (7 - x) * 125 mB} so it drains the corrected amount. */
    public static double effectiveDistance(Creeper creeper, Player player) {
        Vec3 centre = creeper.m_20182_();
        double reach = creeper.m_7090_() ? 12.0 : AD_ASTRA_REACH;
        double share = Math.max(0.0, 1.0 - centre.m_82554_(player.m_20182_()) / reach);
        if (share > 0.0) {
            share *= Explosion.m_46064_(centre, player);
        }
        return AD_ASTRA_REACH * (1.0 - share);
    }
}
