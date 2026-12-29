package bons.spaceprogram.companions;

import bons.spaceprogram.thirdkind.CreatureEntity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

/** A14 d M2 (2.6.18, lane companions; the companion expansion): a home spot per pet and its follow spacing, saved in
 *  CompanionData's compound (HomeX/Y/Z, HomeDim, Spacing). Home is per world: a pet whose home is elsewhere stays put
 *  when told to go home. Ported from the candidate's CreatureEntity fields (XenoHome*, XenoFollowSpacing). */
public final class CompanionHome {
    private CompanionHome(){}

    private static String world(CreatureEntity c){return c.m_9236_().m_46472_().m_135782_().toString();}
    public static void assign(CreatureEntity c){
        CompoundTag t=CompanionData.tag(c);Vec3 p=CompanionNav.spot(c);
        t.m_128347_("HomeX",p.f_82479_);t.m_128347_("HomeY",p.f_82480_);t.m_128347_("HomeZ",p.f_82481_);t.m_128359_("HomeDim",world(c));
    }
    /** Where its home is in this world now (2.14.0: a home aboard a ship goes with the ship), or null (none, another world's, or
     *  damaged data). */
    public static Vec3 here(CreatureEntity c){
        CompoundTag t=CompanionData.peek(c);
        if(t==null||!t.m_128441_("HomeX")||!t.m_128441_("HomeDim"))return null;
        double x=t.m_128459_("HomeX"),y=t.m_128459_("HomeY"),z=t.m_128459_("HomeZ");
        return Double.isFinite(x)&&Double.isFinite(y)&&Double.isFinite(z)?CompanionNav.world(c.m_9236_(),new Vec3(x,y,z),t.m_128461_("HomeDim")):null;
    }
    /** Null denotes an ordinary reachable destination. Never request a chunk for a status check. */
    public static String problem(CreatureEntity c){
        var t=CompanionData.peek(c);
        if(t==null || !t.m_128441_("HomeDim"))return "unset";
        Vec3 goal=here(c);
        if(goal==null)return t.m_128441_("HomeX")?"world":"unset";
        if(c.m_20182_().m_82557_(goal)>4096)return "far";
        return c.m_9236_().m_46805_(net.minecraft.core.BlockPos.m_274446_(goal)) ? null : "asleep";
    }
    public static boolean hasHomeHere(CreatureEntity c){return here(c)!=null;}
    /** The order to go home: refused (false) without a home in this world. */
    public static boolean returnHome(CreatureEntity c){if(!hasHomeHere(c))return false;c.setMode(CompanionPolicy.HOME);return true;}
    /** CompanionPolicy spacing: -1 as today (never ordered), 0 close, 1 comfortable, 2 loose. */
    public static int spacing(CreatureEntity c){
        CompoundTag t=CompanionData.peek(c);
        return t==null||!t.m_128441_("Spacing")?CompanionPolicy.AS_TODAY:CompanionPolicy.spacing(t.m_128451_("Spacing"));
    }
    public static void setSpacing(CreatureEntity c,int value){CompanionData.tag(c).m_128405_("Spacing",CompanionPolicy.spacing(value));}
}
