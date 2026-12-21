package bons.spaceprogram.companions;

import bons.spaceprogram.thirdkind.CreatureEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.registries.ForgeRegistries;

/** A14 d m8 / m9 (2.6.18, lane companions; ported from the companion expansion's CompanionSafety): conservative checks on
 *  loaded ground only; nothing is generated or loaded to find a place. */
public final class CompanionSafety {
    private CompanionSafety(){}

    /** Standing room on a sturdy, harmless floor, no fluid at feet or head, all three blocks loaded. */
    public static boolean safeFloor(Level level,BlockPos feet){
        BlockPos floor=feet.m_7495_();
        if(!level.m_46805_(feet)||!level.m_46805_(floor)||!level.m_46805_(feet.m_7494_()))return false;
        var state=level.m_8055_(floor);
        if(!state.m_60783_(level,floor,Direction.UP))return false;
        String id=String.valueOf(ForgeRegistries.BLOCKS.getKey(state.m_60734_()));
        if(id.contains("magma")||id.contains("campfire")||id.contains("cactus")||id.contains("fire")||id.contains("berry")||id.contains("powder_snow"))return false;
        return level.m_6425_(feet).m_76178_()&&level.m_6425_(feet.m_7494_()).m_76178_();
    }
    /** The first safe floor in rings of 1 to 4 blocks round the mount, one block up to two down, with room for the rider's
     *  box; null when there is none (the caller falls back to vanilla's place). */
    public static Vec3 dismount(CreatureEntity mount,LivingEntity rider){
        Level level=mount.m_9236_();
        for(int radius=1;radius<=4;radius++)for(int dy=1;dy>=-2;dy--)for(int i=0;i<16;i++){
            double angle=i*Math.PI/8;
            BlockPos p=BlockPos.m_274561_(mount.m_20185_()+Math.cos(angle)*radius,mount.m_20186_()+dy,mount.m_20189_()+Math.sin(angle)*radius);
            if(!safeFloor(level,p))continue;
            Vec3 at=new Vec3(p.m_123341_()+.5,p.m_123342_(),p.m_123343_()+.5);
            double w=rider.m_20205_()/2.0;
            AABB box=new AABB(at.f_82479_-w,at.f_82480_,at.f_82481_-w,at.f_82479_+w,at.f_82480_+rider.m_20206_(),at.f_82481_+w);
            if(level.m_45756_(rider,box))return at;
        }
        return null;
    }
}
