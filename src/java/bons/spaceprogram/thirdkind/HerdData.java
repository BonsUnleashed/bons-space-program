package bons.spaceprogram.thirdkind;

import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.level.ServerLevelAccessor;

/**
 * A11 b and c (2.6.18, space sweep 7 lane herds): the group data the members of one natural herd share. Minecraft's
 * spawner passes the object a member's finalizeSpawn returned to the next member of the same pack (per-tick spawning and
 * chunk generation alike), so the herd is known while it forms:
 * <ul>
 * <li>calves (FA-15): a grazing herd spawns one member in five young (vanilla's AgeableMob rule with a chance of 0.2
 * instead of 0.05; the first member is never one);</li>
 * <li>the elder (FA-17): the member that makes the herd three strong (or a later one, if its larger box does not fit
 * where it stands) becomes the elder. It is the member being placed, never one placed before: chunk generation saves a
 * member the moment it is added, so an earlier member could not change any more.</li>
 * </ul>
 * The herd director (HerdDirector) chooses its own elders and calves: its data turns both rules off.
 */
final class HerdData extends AgeableMob.AgeableMobGroupData {
    final boolean director;
    int members;
    boolean elderChosen;

    private HerdData(float babyChance) {
        super(babyChance);
        this.director = false;
    }

    private HerdData(boolean babies, boolean director) {
        super(babies);
        this.director = director;
    }

    /** The first member of a natural pack: calves for the grazing herds (when calves are on), vanilla's 5 % otherwise. */
    static HerdData natural(CreatureEntity first) {
        boolean calves = WildConfig.calves() && HerdDirector.CALF_SPECIES.contains(first.species.id);
        return calves ? new HerdData(0.2F) : new HerdData(true, false);
    }

    /** The director's groups: no rolls here (it picks the elder and the calves itself). */
    static HerdData director() {
        return new HerdData(false, true);
    }

    /** After the member's own finalizeSpawn (the calf roll is done): count it, and maybe make it the elder. */
    void join(CreatureEntity c, ServerLevelAccessor level) {
        if (director) {
            return;
        }
        members++;
        if (elderChosen || members < 3 || c.m_6162_() || !WildConfig.elders() || !HerdDirector.ELDER_SPECIES.contains(c.species.id)) {
            return;
        }
        float scale = 1.5F + c.m_217043_().m_188501_() * 0.5F;
        if (c.becomeElder(level, scale) || c.becomeElder(level, 1.5F)) {
            elderChosen = true;
        }
    }
}
