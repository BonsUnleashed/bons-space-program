package bons.spaceprogram.havens;
/** Scoped to the synchronous pool-element call; never a global position cache. */
public final class HavenPlacementContext {
    public static final ThreadLocal<HavenPlacementDecision> CURRENT=new ThreadLocal<>();
    private HavenPlacementContext(){}
}