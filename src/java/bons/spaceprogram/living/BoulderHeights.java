package bons.spaceprogram.living;

import java.util.EnumSet;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 2.14.0: chunks made before {@link BoulderFeature} carry height maps that do not know their boulders and floating reefs.
 * Such a chunk is measured again when it loads. Its blocks stay as they are. The look is short: only sections above the
 * lowest known height, and of those only the ones whose palette holds a block of the tag bons_space_program:blobs (what the
 * boulders and reefs are made of; full blocks, so both maps asked here have to know them). Only the chunk itself is read:
 * nothing here may ask the world for a block while a chunk loads.
 */
@Mod.EventBusSubscriber(modid = "bons_space_program")
public final class BoulderHeights {
    private static final TagKey<Block> BLOBS = TagKey.m_203882_(Registries.f_256747_, new ResourceLocation("bons_space_program", "blobs"));
    private static final EnumSet<Heightmap.Types> MAPS = EnumSet.of(Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
            Heightmap.Types.OCEAN_FLOOR, Heightmap.Types.WORLD_SURFACE);

    @SubscribeEvent
    static void loaded(ChunkEvent.Load event) {
        if (event.isNewChunk() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        String space = level.m_46472_().m_135782_().m_135827_();
        if ((space.equals("cosmos") || space.equals("bons_space_program")) && wrong(event.getChunk())) {
            Heightmap.m_64256_(event.getChunk(), MAPS);
            event.getChunk().m_8092_(true);
        }
    }

    /** True when a boulder's or a reef's block stands at or above the first free place the chunk's maps name. */
    private static boolean wrong(ChunkAccess chunk) {
        if (!chunk.m_187658_(Heightmap.Types.WORLD_SURFACE) || !chunk.m_187658_(Heightmap.Types.MOTION_BLOCKING)) {
            return false;
        }
        Heightmap surface = chunk.m_6005_(Heightmap.Types.WORLD_SURFACE);
        Heightmap motion = chunk.m_6005_(Heightmap.Types.MOTION_BLOCKING);
        int[] free = new int[256];
        int low = Integer.MAX_VALUE;
        for (int i = 0; i < 256; i++) {
            free[i] = Math.min(surface.m_64242_(i & 15, i >> 4), motion.m_64242_(i & 15, i >> 4));
            low = Math.min(low, free[i]);
        }
        LevelChunkSection[] sections = chunk.m_7103_();
        for (int n = sections.length - 1; n >= 0; n--) {
            int base = SectionPos.m_123223_(chunk.m_151568_(n));
            if (base + 15 < low) {
                return false;
            }
            LevelChunkSection section = sections[n];
            if (section.m_188008_() || !section.m_63002_(state -> state.m_204336_(BLOBS))) {
                continue;
            }
            for (int i = 0; i < 256; i++) {
                for (int y = 15; y >= 0 && base + y >= free[i]; y--) {
                    if (section.m_62982_(i & 15, y, i >> 4).m_204336_(BLOBS)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private BoulderHeights() {
    }
}
