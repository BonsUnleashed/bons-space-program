package bons.spaceprogram.companions;

import bons.spaceprogram.thirdkind.CreatureEntity;
import bons.spaceprogram.thirdkind.Species;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;
import org.joml.primitives.AABBic;
import org.valkyrienskies.core.api.ships.Ship;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.util.IEntityDraggingInformationProvider;

/** A14 d (2.6.18, lane companions; the companion expansion's M2 home and spacing, m9 navigation recovery): what
 *  CreatureEntity's CompanionGoal asks (the patch replaces its destination block and its go()). Distances are squared
 *  throughout (2.6.17 compared a linear distance with squared limits; CompanionPolicy.arrival keeps the distance that
 *  gave, as the default). */
public final class CompanionNav {
    private CompanionNav(){}

    /** 2.14.0: the spot a pet is told to keep (guard, home, work). Aboard a ship it is kept as a place of the ship (its shipyard), so
     *  it goes where the ship goes; as a place in the world it was the empty air the deck had been in, and a flyer left for it. */
    public static Vec3 spot(Entity e){
        Vec3 p=e.m_20182_();Level level=e.m_9236_();
        if(VSGameUtilsKt.isBlockInShipyard(level,p))return p;
        var info=e instanceof IEntityDraggingInformationProvider d?d.getDraggingInformation():null;
        Long on=info!=null&&info.isEntityBeingDraggedByAShip()?info.getLastShipStoodOn():null;
        Vec3 inside=null;
        for(Ship s:VSGameUtilsKt.getShipsIntersecting(level,e.m_20191_().m_82400_(1))){
            Vector3d at=s.getTransform().getWorldToShip().transformPosition(new Vector3d(p.f_82479_,p.f_82480_,p.f_82481_));
            if(on!=null&&on==s.getId())return new Vec3(at.x,at.y,at.z);
            AABBic yard=s.getShipAABB();   // hovering in a cabin or low over the deck
            if(inside==null&&yard!=null&&at.x>yard.minX()&&at.x<yard.maxX()+1&&at.y>yard.minY()&&at.y<yard.maxY()+2&&at.z>yard.minZ()&&at.z<yard.maxZ()+1
                    &&!onGround(level,p,s))inside=new Vec3(at.x,at.y,at.z);
        }
        return inside!=null?inside:p;
    }
    /** Under a parked ship's wing or between its legs: the first block below, within three, is the world's own and not the ship's. */
    private static boolean onGround(Level level,Vec3 p,Ship s){
        for(int dy=0;dy<=2;dy++){
            double y=p.f_82480_-.05-dy;
            Vector3d at=s.getTransform().getWorldToShip().transformPosition(new Vector3d(p.f_82479_,y,p.f_82481_));
            if(solid(level,BlockPos.m_274561_(at.x,at.y,at.z)))return false;
            if(solid(level,BlockPos.m_274561_(p.f_82479_,y,p.f_82481_)))return true;
        }
        return false;
    }
    private static boolean solid(Level level,BlockPos at){return level.m_46805_(at)&&!level.m_8055_(at).m_60812_(level,at).m_83281_();}
    /** Where a kept spot is in the world now; null when its ship is not here, or it is a place of another world ({@code dim}, empty
     *  when a save from before 2.14.0 does not say). */
    public static Vec3 world(Level level,Vec3 spot,String dim){
        if(spot==null)return null;
        if(!VSGameUtilsKt.isBlockInShipyard(level,spot))return dim==null||dim.isEmpty()||dim.equals(level.m_46472_().m_135782_().toString())?spot:null;
        Ship s=VSGameUtilsKt.getShipManagingPos(level,spot.f_82479_,spot.f_82480_,spot.f_82481_);
        return s==null?null:VSGameUtilsKt.toWorldCoordinates(s,spot);
    }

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
