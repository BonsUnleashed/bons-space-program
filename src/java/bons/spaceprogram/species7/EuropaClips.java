package bons.spaceprogram.species7;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.world.entity.Mob;
import software.bernie.geckolib.core.animation.RawAnimation;

/**
 * A13 e: which of the new clips (feed, court, flee, sleep) one of Europa's five plays, chosen from what its client
 * already knows (no new synced data, no world reads): flee while hurt or moving fast; sleep at night (day time
 * 13000-23000) while still; while still by day a calm rotation per individual (its id shifts the phase): its idle clip,
 * feeding, its idle clip, courting, each about ten seconds; otherwise the species' own moving clip. The entity classes
 * call {@link #pick} from their animation controllers (patch P2: one line each, after their own special states such as
 * stranded, wind-up, lunge).
 */
public final class EuropaClips {
    private static final Map<String, RawAnimation[]> CLIPS = new HashMap<>();

    private EuropaClips() {
    }

    private static RawAnimation[] of(String species) {
        return CLIPS.computeIfAbsent(species, s -> new RawAnimation[]{
                RawAnimation.begin().thenLoop("animation." + s + ".feed"),
                RawAnimation.begin().thenLoop("animation." + s + ".court"),
                RawAnimation.begin().thenLoop("animation." + s + ".flee"),
                RawAnimation.begin().thenLoop("animation." + s + ".sleep")});
    }

    /**
     * @param species  the species id (the animation file's name)
     * @param moving   its clip while it moves at its normal pace
     * @param idle     its clip while it stays
     * @param fast     squared horizontal speed (blocks per tick) above which it is fleeing
     */
    public static RawAnimation pick(Mob e, String species, RawAnimation moving, RawAnimation idle, double fast) {
        return pick(e, species, moving, idle, fast, false);
    }

    /** cruiser: an animal that never stops (the Tidewing circles): its calm rotation runs while it glides at its pace. */
    public static RawAnimation pick(Mob e, String species, RawAnimation moving, RawAnimation idle, double fast, boolean cruiser) {
        RawAnimation[] c = of(species);
        double speed = e.m_20184_().m_82556_();                       // getDeltaMovement().lengthSqr()
        if (e.f_20916_ > 0 || speed > fast) {                          // hurtTime
            return c[2];
        }
        boolean still = cruiser || speed < 0.0004;
        long day = e.m_9236_().m_46468_() % 24000L;                    // getDayTime
        if (still && day >= 13000L && day < 23000L) {
            return c[3];
        }
        if (!still) {
            return moving;
        }
        int slot = (int) Math.floorMod((e.f_19797_ + e.m_19879_() * 37L) / 200L, 4L);   // ten seconds a phase
        return slot == 1 ? c[0] : slot == 3 ? c[1] : idle;
    }
}
