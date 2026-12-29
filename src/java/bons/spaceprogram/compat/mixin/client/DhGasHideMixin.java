package bons.spaceprogram.compat.mixin.client;

import bons.spaceprogram.compat.CompatConfig;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.util.List;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * 2.6.14 (the owner 2026-11-19, the photo survey's "3. fix it"): on the five gas giants Distant Horizons drew walls and
 * towers on the horizon. A giant is a core 8 blocks thick at the bottom of the world with floating layers far above it:
 * Cosmic Horizons' gas decks (cosmos:hydrogen, helium, methane, ...: full blocks with collision) and this mod's one-block
 * cloud sheets. Distant Horizons 3.3.2 builds each coarser level of its far terrain from 2 x 2 columns, keeping in every
 * vertical slice the most common block that is not air (FullDataSourceV2.determineMostCommonValueInColumnSlice), so the
 * sparse layers spread level by level, and a non-colliding cloud passes its colour to the next drawn block below unless
 * air is in between: walls of gas, then towers once the gas was hidden. The default list holds all of it (gases, core,
 * clouds); only structures and the rare spore colonies stay in the giants' far terrain.
 * Distant Horizons leaves a block out of its far terrain when the block is in
 * its renderer-ignored set, which it builds once (and again after a change of its settings) from "AIR" plus its config
 * list ignoredRenderBlockCsv: this adds [compat] dh_lod_hidden_blocks to the names it starts from, before the set is
 * built and published to its worker threads. Nothing is written to Distant Horizons' config; an id that does not exist
 * is skipped by Distant Horizons itself (one warning). On Forge the wrapper class is BlockStateWrapper_forge (checked
 * with javap against Distant Horizons 3.3.2 and 3.5.0; Upstream.ONLY_IN keeps it to those versions).
 */
@Mixin(targets = "com.seibel.distanthorizons.common.wrappers.block.BlockStateWrapper_forge", remap = false)
public abstract class DhGasHideMixin {
    private static final Logger bsp_compat$LOG = LogManager.getLogger("Bons Space Program");
    /** Distant Horizons builds its list on several threads at once at the first LODs: one log line, not one per thread. */
    private static volatile boolean bsp_compat$logged;

    @ModifyArg(method = "getRendererIgnoredBlocks", remap = false, index = 1, at = @At(value = "INVOKE", remap = false,
            target = "Lcom/seibel/distanthorizons/common/wrappers/block/BlockStateWrapper_forge;getAllBlockWrappers(Lcom/seibel/distanthorizons/core/config/types/ConfigEntry;Lit/unimi/dsi/fastutil/objects/ObjectOpenHashSet;Lcom/seibel/distanthorizons/core/wrapperInterfaces/world/ILevelWrapper;)Lit/unimi/dsi/fastutil/objects/ObjectOpenHashSet;"))
    private static ObjectOpenHashSet<String> bsp_compat$hide(ObjectOpenHashSet<String> names) {
        try {
            List<String> hidden = CompatConfig.dhLodHiddenBlocks();
            if (!hidden.isEmpty()) {
                names.addAll(hidden);
            }
            if (!hidden.isEmpty() && !bsp_compat$logged) {
                bsp_compat$logged = true;
                bsp_compat$LOG.info("Bons Space Program [compat]: Distant Horizons leaves {} block(s) out of its far terrain (dh_lod_hidden_blocks: {})",
                        hidden.size(), String.join(", ", hidden));
            }
        } catch (RuntimeException ex) {
            bsp_compat$LOG.warn("Bons Space Program [compat]: dh_lod_hidden_blocks not applied ({}); Distant Horizons' own list applies", ex.toString());
        }
        return names;
    }
}
