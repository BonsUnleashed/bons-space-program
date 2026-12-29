package bons.spaceprogram.compat.mixin.client;

import com.seibel.distanthorizons.core.pos.blockPos.DhBlockPos2D;
import com.seibel.distanthorizons.core.render.QuadTree.LodRenderSection;
import com.seibel.distanthorizons.core.render.QuadTree.QuadTreeTickNodeHolder;
import com.seibel.distanthorizons.core.util.objects.quadTree.QuadNode;
import com.seibel.distanthorizons.core.util.objects.quadTree.QuadTree;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 2.14.0: far land that Distant Horizons 3.3.2 did not ask the server for. Its client looks for missing land once: the
 * first tick with few pieces left to load hands the pieces it can draw at that moment to a queue thread, and no other
 * piece is looked at until that thread has queued everything it found, the whole circle of its render distance. The pieces
 * still loading at that tick are the small ones farthest from the player, so land stayed missing in squares of 256
 * blocks on a ring around the place where the player stood (on the Moon 10 of them, one under The Dig, which waits for its land),
 * and so did land the player reached later. It also kept asking in the order of distance from that first place.
 * While the thread runs, every tick now passes on the pieces that could not be drawn before, once each, and the thread looks
 * them up like its own (its database reads stay on that thread) and asks in the order of distance from where the player is now.
 * The thread, its loop and its end are left as they are. For 3.3.2 only: 3.5.0 lets its thread end as soon as it can ask for no
 * more, and takes a new list (Upstream.ONLY_IN).
 */
@Mixin(targets = "com.seibel.distanthorizons.core.render.QuadTree.LodQuadTree", remap = false)
public abstract class DhLateLandMixin {
    @Shadow(remap = false)
    @Final
    private AtomicBoolean queueThreadRunningRef;
    @Shadow(remap = false)
    @Final
    private QuadTreeTickNodeHolder tickNodeHolder;
    /** Sections that could be drawn only after the queue thread took its list: filled by the tick, emptied by that thread. */
    @Unique
    private final ConcurrentLinkedQueue<Long> bsp_compat$late = new ConcurrentLinkedQueue<>();
    @Unique
    private volatile DhBlockPos2D bsp_compat$player;

    @Shadow(remap = false)
    private void tryQueuePosForRetrieval(long pos) {
        throw new AssertionError();
    }

    /** End of a tick (under the tree's lock): the list is this tick's, a section is marked the way the thread marks its own. */
    @Inject(method = "updateAllRenderSections(Lcom/seibel/distanthorizons/core/pos/blockPos/DhBlockPos2D;)V", at = @At("TAIL"), remap = false)
    private void bsp_compat$passOn(DhBlockPos2D player, CallbackInfo ci) {
        this.bsp_compat$player = player;
        if (!this.queueThreadRunningRef.get()) {
            return;
        }
        List<QuadNode<LodRenderSection>> nodes = this.tickNodeHolder.getEnableDeleteChildrenNodes();
        for (int i = 0; i < nodes.size(); i++) {
            QuadNode<LodRenderSection> node = nodes.get(i);
            LodRenderSection section = node == null ? null : node.value;
            if (section != null && !section.queuedMissingSectionsForRetrieval) {
                section.queuedMissingSectionsForRetrieval = true;
                this.bsp_compat$late.add(section.pos);
            }
        }
    }

    /** On the queue thread, before it sorts what is missing: a section the tree has left behind since is not looked up. */
    @ModifyVariable(method = "startQueuedRetrievalTasks(Lcom/seibel/distanthorizons/core/pos/blockPos/DhBlockPos2D;)V", at = @At("HEAD"), argsOnly = true, remap = false)
    private DhBlockPos2D bsp_compat$lookUp(DhBlockPos2D then) {
        Long pos;
        while ((pos = this.bsp_compat$late.poll()) != null) {
            if (((QuadTree<?>) (Object) this).isSectionPosInBounds(pos)) {
                this.tryQueuePosForRetrieval(pos);
            }
        }
        DhBlockPos2D now = this.bsp_compat$player;
        return now == null ? then : now;
    }
}
