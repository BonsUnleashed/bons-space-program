package bons.spaceprogram.compat.client;

import bons.spaceprogram.BonsSpaceProgram;
import bons.spaceprogram.compat.CompatConfig;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiBlockMaterial;
import com.seibel.distanthorizons.api.interfaces.block.IDhApiBlockStateWrapper;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBlockStateWrapperCreatedEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiEventParam;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 2.6.6 (the owner 2026-10-30, a screenshot of the Moon: the ground beyond the normal render distance white-blue and bright,
 * the ground nearer grey). Distant Horizons 3.3.2 gives every block state a material when it first wraps it
 * (BlockStateWrapper.calculateEDhApiBlockMaterialId): after its name rules, any block that gives off light at all is
 * ILLUMINATED, and Complementary's dh_terrain draws that material with emission 2.5. Cosmic Horizons builds the Moon's
 * regolith (moon_claydust, 72 % of the Moon's LOD ground) and its frozen layer (compressed_frozen_moon_claydust) with light
 * level 1, which lights nothing, not even the next block: the blocks near the player looked plain while every LOD of them
 * glowed. A block DH files as ILLUMINATED with a light level below [compat] dh_lod_glow_min_light gets UNKNOWN instead, the
 * material DH gives it without the light (the name rules come first, so nothing else changes). Lamps, glowstone, magma and
 * the glowing plants keep their glow.
 *
 * <p>2.6.14 (the owner 2026-11-19, the photo survey's "3. fix it": Europa's and Glacio's far ground glowed as a carpet
 * where small glowing plants grow): DH draws a block that has no collision (a ground cover, a sprout, glowing lichen)
 * as nothing and hands its colour AND its block (so its ILLUMINATED material) to the ground cell under it
 * (FullDataToRenderDataTransformer, tintWithAvoidedBlocks), and a crystal or bud with a small collision shape becomes a
 * whole LOD block; either way a scatter of light-6 under_glow made every far ground cell around it glow at emission
 * 2.5. This mod's own blocks that are not a full collision block lose the glowing material too ([compat]
 * dh_lod_plant_glow false, the default); full glowing blocks (the pitcher pods, spore colonies), torches, lamps and other
 * mods' blocks keep DH's own rule. They still glow near the player and keep their tint in the far terrain.
 *
 * <p>DH wraps each block state once, the first time it meets it (also for LODs a server streams), and fires
 * DhApiBlockStateWrapperCreatedEvent then; bound at mod construction, this is in place before any world's LODs load. Only
 * the material changes: no colour, and nothing DH reports to Oculus (no shader rebuild). Nothing is stored, so removing
 * this mod or setting the key to 0 gives DH's own materials at the next game start.
 */
public final class DhLodMaterials extends DhApiBlockStateWrapperCreatedEvent {
    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    /**
     * Blocks changed so far, each named once (a block has many states: small amethyst buds alone have 12, and the overworld's
     * LODs load long before the Moon's, so naming states would use the lines up before moon_claydust).
     */
    private static final Set<Block> NAMED_BLOCKS = ConcurrentHashMap.newKeySet();
    private static final int NAMED = 64;
    private static volatile boolean broken;

    private DhLodMaterials() {
    }

    public static void register() {
        try {
            DhApi.events.bind(DhApiBlockStateWrapperCreatedEvent.class, new DhLodMaterials());
            LOG.info("Bons Space Program [compat]: Distant Horizons draws blocks below dh_lod_glow_min_light{} as ground, not glowing (client)",
                    CompatConfig.dhLodPlantGlow() ? "" : " and this mod's small glowing plants");
        } catch (LinkageError | RuntimeException ex) {
            LOG.warn("Bons Space Program [compat]: Distant Horizons' block-state event is not usable ({}); its own materials apply", ex.toString());
        }
    }

    @Override
    public void blockStateWrapperCreated(DhApiEventParam<EventParam> event) {
        if (broken) {
            return;
        }
        try {
            EventParam param = event.value;
            IDhApiBlockStateWrapper wrapper = param.getBlockStateWrapper();
            if (wrapper.getMaterialId() != EDhApiBlockMaterial.ILLUMINATED.index || !(wrapper.getWrappedMcObject() instanceof BlockState state)) {
                return;
            }
            int light = state.m_60791_();   // what DH reads (BlockStateWrapper.getLightEmission)
            Block block = state.m_60734_();
            String why;
            if (light < CompatConfig.dhLodGlowMinLight()) {
                why = "light level " + light;
            } else if (!CompatConfig.dhLodPlantGlow() && isSmallPlantOfOurs(state, block)) {
                why = "light level " + light + ", smaller than a block";
            } else {
                return;
            }
            param.setBlockMaterial(EDhApiBlockMaterial.UNKNOWN);
            if (NAMED_BLOCKS.size() < NAMED && NAMED_BLOCKS.add(block)) {
                LOG.info("Bons Space Program [compat]: Distant Horizons draws {} ({}) as ground, not glowing{}",
                        ForgeRegistries.BLOCKS.getKey(block), why, NAMED_BLOCKS.size() >= NAMED ? " (further blocks are not named)" : "");
            }
        } catch (LinkageError | RuntimeException ex) {
            broken = true;   // DH's API changed under us: its own materials from now on, one line in the log
            LOG.warn("Bons Space Program [compat]: Distant Horizons' block-state event failed ({}); its own materials apply from now on", ex.toString());
        }
    }

    /**
     * 2.6.14: one of this mod's blocks whose collision is not a full block (none at all, or a crystal's or bud's).
     * 2.6.17 (bug sweep D5): one of the living worlds' blocks only (LivingBlocks), as the config text says: the rule took
     * every non-full block of the mod, so the glimmer lantern (a craftable lantern, light 14) lost its far-terrain glow
     * while a vanilla lantern beside it kept it.
     */
    private static boolean isSmallPlantOfOurs(BlockState state, Block block) {
        return bons.spaceprogram.living.LivingBlocks.BLOCKS.containsValue(block)
                && !state.m_60838_(EmptyBlockGetter.INSTANCE, BlockPos.f_121853_);   // isCollisionShapeFullBlock
    }
}
