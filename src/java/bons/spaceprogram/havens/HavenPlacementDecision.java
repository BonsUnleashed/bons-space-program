package bons.spaceprogram.havens;
/** Per-piece verdict. Null means this is not one of our haven pieces. */
public interface HavenPlacementDecision {
    Boolean havenDecision();
    void havenDecision(boolean accepted);
    /** 2.6.0: the piece's saved bounding box (a piece saved by a build with the small havens has the small box). */
    net.minecraft.world.level.levelgen.structure.BoundingBox havenBox();
}
