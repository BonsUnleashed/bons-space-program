package bons.spaceprogram.compat;

import earth.terrarium.adastra.common.entities.mob.StarCrawler;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;

/**
 * Sweep item L3: Ad Astra's star crawler pounces like a spider (vanilla LeapAtTargetGoal, upward speed 0.4: when on the
 * ground with its target 2 to 4 blocks away, now and then, it jumps at it). Gravity is not touched: in Cosmic Horizons'
 * low gravity (the Moon 0.166 g) the same jump becomes a long bound. Added at priority 0, ahead of its melee attack
 * (priority 1), as the spider has it; star_crawler_pounce switches it off at any time.
 */
public final class StarCrawlerPounce extends LeapAtTargetGoal {
    private StarCrawlerPounce(Mob mob) {
        super(mob, 0.4F);
    }

    @Override
    public boolean m_8036_() {
        return CompatConfig.starCrawlerPounce() && super.m_8036_();
    }

    /** EntityJoinLevelEvent (server): give a star crawler the pounce once (goals live as long as the entity object). */
    static void onJoin(Mob mob) {
        if (!(mob instanceof StarCrawler)) {
            return;
        }
        for (WrappedGoal goal : mob.f_21345_.m_148105_()) {
            if (goal.m_26015_() instanceof LeapAtTargetGoal) {
                return;
            }
        }
        mob.f_21345_.m_25352_(0, new StarCrawlerPounce(mob));
    }
}
