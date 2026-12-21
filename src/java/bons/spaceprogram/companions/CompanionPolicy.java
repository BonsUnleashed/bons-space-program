package bons.spaceprogram.companions;

/** A14 d (2.6.18, space sweep 7, lane companions): the companion expansion's pure rules (approved 2026-10-15, ported from
 *  projects/third_kind_companions_20261015 CompanionPolicy, Third Kind 2.8.0-dev candidate b75f3f88 / a694daeb), shared by
 *  the entity hooks and the fixture. No world access, no state.
 *  One change from the candidate: spacing -1 (never ordered) keeps the follow distance a pet has today, so nothing moves
 *  closer or farther until its owner picks close / comfortable / loose. */
public final class CompanionPolicy {
    /** CreatureEntity's orders: FOLLOW, STAY and GUARD are 2.6.17's; HOME and WORK come with the expansion. */
    public static final int FOLLOW=0,STAY=1,GUARD=2,HOME=3,WORK=4;
    /** Spacing levels: -1 = as today (never ordered), 0 close, 1 comfortable, 2 loose. */
    public static final int AS_TODAY=-1;
    private CompanionPolicy(){}

    /** Any stored or requested order maps to a known one (an unknown value is FOLLOW). */
    public static int mode(int value){return value>=FOLLOW&&value<=WORK?value:FOLLOW;}
    public static int spacing(int value){return Math.max(AS_TODAY,Math.min(2,value));}
    /** The follow distance in blocks. AS_TODAY is 2.6.17's effective distance: its arrival test compared the LINEAR distance
     *  with max(2.5, width + 1.5) SQUARED, so a pet stopped 6.25 blocks off (10.9 for a Cradleback); kept on purpose. */
    public static double arrival(int spacing,float width){
        if(spacing(spacing)==AS_TODAY)return Math.pow(Math.max(2.5,width+1.5),2);
        return Math.max(width+1.5,new double[]{2.5,5,9}[spacing(spacing)]);
    }
    /** The cargo a carrier shows: 0 none, 1 partly loaded, 2 full (every slot used). */
    public static int cargoStage(int used,int capacity){return capacity<=0||used<=0?0:used>=capacity?2:1;}
    /** Only the owner, alive, within 32 blocks may give an order (an operator's permission is no ownership). */
    public static boolean canCommand(java.util.UUID owner,java.util.UUID sender,boolean alive,double distanceSquared){
        return owner!=null&&owner.equals(sender)&&alive&&Double.isFinite(distanceSquared)&&distanceSquared>=0&&distanceSquared<=1024;
    }
    /** A walk target: in a loaded chunk, the same world, within 64 blocks (never generate or load terrain to get there). */
    public static boolean canRoute(boolean loaded,boolean sameDimension,double distanceSquared){
        return loaded&&sameDimension&&Double.isFinite(distanceSquared)&&distanceSquared>=0&&distanceSquared<=4096;
    }
    /** A collected item: dropped by nobody else (no other owner, no other thrower). */
    public static boolean canCollect(java.util.UUID owner,java.util.UUID itemOwner,java.util.UUID thrower){
        return owner!=null&&(itemOwner==null||owner.equals(itemOwner))&&(thrower==null||owner.equals(thrower));
    }
}
