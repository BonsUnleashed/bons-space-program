package bons.spaceprogram.companions;

import bons.spaceprogram.thirdkind.CreatureEntity;
import bons.spaceprogram.thirdkind.Species;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** A14 d (2.6.18, lane companions; the companion expansion's M2 home and spacing, m9 navigation recovery): what
 *  CreatureEntity's CompanionGoal asks (the patch replaces its destination block and its go()). Distances are squared
 *  throughout (2.6.17 compared a linear distance with squared limits; CompanionPolicy.arrival keeps the distance that
 *  gave, as the default). */
public final class CompanionNav {
    private CompanionNav(){}

    /** Where a following pet heads: home (HOME, in this world), the guarded spot (GUARD), else its owner; null = stand. */
    public static Vec3 destination(CreatureEntity c,LivingEntity owner,Vec3 guard){
        if(c.mode()==CompanionPolicy.HOME)return CompanionHome.here(c);
        if(owner==null||!owner.m_6084_())return null;
        return c.mode()==CreatureEntity.GUARD&&guard!=null?guard:owner.m_20182_();
    }
    /** The squared distance at which it stops: 2 blocks from home; a courier carrying something comes to 1 block; else its
     *  spacing (as today until ordered). */
    public static double arrival(CreatureEntity c){
        if(c.mode()==CompanionPolicy.HOME)return 4;
        if(c.species.role==Species.Role.COURIER&&!c.cargo.m_7983_())return 1;
        double a=CompanionPolicy.arrival(CompanionHome.spacing(c),c.species.width);
        return a*a;
    }
    /** Only toward a loaded spot (no terrain is loaded or generated for a walk); home within 64 blocks; the owner or the
     *  guarded spot as far as 2.6.17 tried (4096 blocks: the path search itself is limited to the follow range). */
    public static boolean canRoute(CreatureEntity c,Vec3 d,double distanceSquared){
        boolean loaded=c.m_9236_().m_46805_(BlockPos.m_274561_(d.f_82479_,d.f_82480_,d.f_82481_));
        if(c.mode()==CompanionPolicy.HOME)return CompanionPolicy.canRoute(loaded,true,distanceSquared);
        return loaded&&Double.isFinite(distanceSquared)&&distanceSquared<4096.0*4096.0;
    }

    /** A job's walk (CompanionWork, CompanionRoutes, CompanionRoles): only toward a loaded spot. */
    static void moveLoaded(CreatureEntity c,double x,double y,double z,double speed){
        if(c.m_9236_().m_46805_(BlockPos.m_274561_(x,y,z)))c.m_21573_().m_26519_(x,y,z,speed);
    }
    static void moveLoaded(CreatureEntity c,Vec3 at,double speed){moveLoaded(c,at.f_82479_,at.f_82480_,at.f_82481_,speed);}

    private static final Map<CreatureEntity,double[]> STALL=new WeakHashMap<>();   // last x, y, z, checks without moving
    /** CompanionGoal.go (patched): walk there, unless the target is not loaded (stop). After four checks without moving it
     *  tries a short side step either way onto safe floor (never a teleport, never a broken block), else waits 3 s and
     *  tells its owner once. Returns the ticks CompanionGoal should wait before its next path (0 = its own rhythm). */
    public static int go(CreatureEntity c,double x,double y,double z,double speed){
        if(!c.m_9236_().m_46805_(BlockPos.m_274561_(x,y,z))){c.m_21573_().m_26573_();return 0;}
        double[] s=STALL.computeIfAbsent(c,k->new double[]{Double.NaN,0,0,0});
        Vec3 here=c.m_20182_();
        boolean still=!Double.isNaN(s[0])&&here.m_82531_(s[0],s[1],s[2])<.0016;
        s[0]=here.f_82479_;s[1]=here.f_82480_;s[2]=here.f_82481_;s[3]=still?s[3]+1:0;
        if(s[3]>=4){
            for(int side:new int[]{1,-1}){
                double dx=z-c.m_20189_(),dz=c.m_20185_()-x,len=Math.max(1,Math.hypot(dx,dz));
                double sx=c.m_20185_()+side*dx/len*2,sz=c.m_20189_()+side*dz/len*2;
                if(CompanionSafety.safeFloor(c.m_9236_(),BlockPos.m_274561_(sx,c.m_20186_(),sz))&&c.m_21573_().m_26519_(sx,c.m_20186_(),sz,.7)){s[3]=0;return 40;}
            }
            c.m_21573_().m_26573_();
            if(s[3]==4&&c.m_269323_() instanceof Player owner)
                owner.m_5661_(Component.m_237110_("message.bons_space_program.companion.blocked",c.m_5446_()),true);
            return 60;
        }
        c.m_21573_().m_26519_(x,y,z,speed);
        return 0;
    }
}
