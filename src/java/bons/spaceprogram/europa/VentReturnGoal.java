package bons.spaceprogram.europa;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;

/** Return to a remembered feeding patch after a disturbance. No block edits, chunk loads or new combat. */
final class VentReturnGoal extends Goal {
    private final Ventcrawler crawler;
    private long nextAttempt;
    private long deadline;

    VentReturnGoal(Ventcrawler crawler) {
        this.crawler = crawler;
        m_7021_(EnumSet.of(Flag.MOVE));
    }

    private boolean danger() {
        return !crawler.m_9236_().m_6443_(HollowLurker.class, crawler.m_20191_().m_82400_(12),
                p -> p.m_6084_() && crawler.m_142582_(p)).isEmpty();
    }

    @Override
    public boolean m_8036_() {
        long now = crawler.m_9236_().m_46467_();
        BlockPos patch = crawler.feedingPatch();
        if (now < nextAttempt || patch == null || crawler.m_5448_() != null || !crawler.m_20069_()) return false;
        nextAttempt = now + 40 + Math.floorMod(crawler.m_19879_(), 13);
        double distance = crawler.m_20275_(patch.m_123341_() + 0.5, patch.m_123342_(), patch.m_123343_() + 0.5);
        if (distance > 32 * 32) { crawler.forgetPatch(); return false; }
        return distance > 9 && crawler.m_9236_().m_46749_(patch) && !danger();
    }

    @Override
    public void m_8056_() {
        BlockPos patch = crawler.feedingPatch();
        deadline = crawler.m_9236_().m_46467_() + 160;
        if (!crawler.m_21573_().m_26519_(patch.m_123341_() + 0.5, patch.m_123342_(), patch.m_123343_() + 0.5, 0.8D)) {
            deadline = 0;
        }
    }

    @Override
    public boolean m_8045_() {
        return crawler.m_5448_() == null && crawler.m_20069_()
                && crawler.m_9236_().m_46467_() < deadline && !crawler.m_21573_().m_26571_();
    }

    @Override
    public void m_8041_() { crawler.m_21573_().m_26573_(); }
}