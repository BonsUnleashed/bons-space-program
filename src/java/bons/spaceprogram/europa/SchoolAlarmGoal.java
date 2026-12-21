package bons.spaceprogram.europa;

import java.util.EnumSet;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.phys.Vec3;

/** Bounded local warning, not a new predator target or a global ecology tick. */
final class SchoolAlarmGoal extends Goal {
    private final Glimmerfin fish;
    private Vec3 threat;
    private long until;
    private long nextScan;
    private long nextPath;

    SchoolAlarmGoal(Glimmerfin fish) {
        this.fish = fish;
        m_7021_(EnumSet.of(Flag.MOVE));
    }

    void warn(Vec3 position, long now) {
        threat = position;
        until = now + 60;
    }

    @Override
    public boolean m_8036_() {
        if (!fish.m_20069_()) return false;
        long now = fish.m_9236_().m_46467_();
        if (now >= nextScan) {
            nextScan = now + 20 + Math.floorMod(fish.m_19879_(), 7);
            var predators = fish.m_9236_().m_6443_(HollowLurker.class, fish.m_20191_().m_82400_(12),
                    p -> p.m_6084_() && p.m_20069_() && fish.m_142582_(p));
            if (!predators.isEmpty()) {
                HollowLurker predator = predators.get(0);
                warn(predator.m_20182_(), now);
                int count = 0;
                for (Glimmerfin other : fish.m_9236_().m_6443_(Glimmerfin.class, fish.m_20191_().m_82400_(6),
                        f -> f != fish && f.m_20069_() && fish.m_142582_(f))) {
                    other.alarm().warn(threat, now);
                    if (++count == 8) break;
                }
            }
        }
        return threat != null && now < until;
    }

    @Override
    public boolean m_8045_() {
        return fish.m_20069_() && fish.m_9236_().m_46467_() < until;
    }

    @Override
    public void m_8056_() { nextPath = 0; }

    @Override
    public void m_8037_() {
        long now = fish.m_9236_().m_46467_();
        if (now < nextPath) return;
        nextPath = now + 10;
        Vec3 away = DefaultRandomPos.m_148407_(fish, 8, 4, threat);
        if (away != null) fish.m_21573_().m_26519_(away.f_82479_, away.f_82480_, away.f_82481_, 1.2D);
    }

    @Override
    public void m_8041_() {
        fish.m_21573_().m_26573_();
    }
}