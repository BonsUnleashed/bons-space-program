package bons.spaceprogram.ships.space;

import bons.spaceprogram.ships.ShipsConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.ticks.BlackholeTickAccess;
import net.minecraft.world.ticks.TickContainerAccess;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * enable_empty_space_chunk (off in this pack): every non-shipyard chunk of a Cosmic Horizons "space" world is an empty,
 * unsavable chunk, so flying fast through space neither generates nor stores terrain; blocks then exist only on ships.
 * 2.6.0: except where a meteor field may reach (MeteorFields.mayTouch: a planned field start within 8 chunks), so the
 * fields keep their rocks with this option on; 2.11.0: the same for the wonders adrift there (WonderEcho.mayTouch).
 */
public final class EmptySpaceChunks {
    private EmptySpaceChunks() {
    }

    public static boolean applies(Level level, int chunkX, int chunkZ) {
        return ShipsConfig.on(ShipsConfig.EMPTY_SPACE_CHUNKS) && !VSGameUtilsKt.isChunkInShipyard(level, chunkX, chunkZ)
                && SpaceWorlds.of(level).isSpace() && !bons.spaceprogram.worlds.MeteorFields.mayTouch(level, chunkX, chunkZ)
                && !bons.spaceprogram.wonders.WonderEcho.mayTouch(level, chunkX, chunkZ);
    }

    /** 2.14.0: whether any part of a box of blocks would lie in such a chunk, where nothing that is placed stays. */
    public static boolean touches(Level level, BlockPos origin, Vec3i size) {
        for (int x = origin.m_123341_() >> 4; x <= origin.m_123341_() + size.m_123341_() - 1 >> 4; x++) {
            for (int z = origin.m_123343_() >> 4; z <= origin.m_123343_() + size.m_123343_() - 1 >> 4; z++) {
                if (applies(level, x, z)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** An always-empty full chunk: air everywhere, no block entities, no entities kept, no ticks, never saved. */
    public static final class EmptyChunk extends LevelChunk {
        public EmptyChunk(Level level, ChunkPos pos) {
            super(level, pos);
        }

        @Override
        public BlockEntity m_7702_(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState m_8055_(BlockPos pos) {
            return Blocks.f_50016_.m_49966_();
        }

        @Override
        public FluidState m_6425_(BlockPos pos) {
            return Fluids.f_76191_.m_76145_();
        }

        @Override
        public FluidState m_62814_(int x, int y, int z) {
            return Fluids.f_76191_.m_76145_();
        }

        @Override
        public BlockState m_6978_(BlockPos pos, BlockState state, boolean moving) {
            return null;
        }

        @Override
        public void m_142169_(BlockEntity blockEntity) {
        }

        @Override
        public void m_6286_(Entity entity) {
        }

        @Override
        public ChunkStatus m_6415_() {
            return ChunkStatus.f_62326_;
        }

        @Override
        public void m_8114_(BlockPos pos) {
        }

        @Override
        public CompoundTag m_8051_(BlockPos pos) {
            return null;
        }

        @Override
        public TickContainerAccess<Block> m_183531_() {
            return BlackholeTickAccess.m_193144_();
        }

        @Override
        public TickContainerAccess<Fluid> m_183526_() {
            return BlackholeTickAccess.m_193144_();
        }

        @Override
        public ChunkAccess.TicksToSave m_183568_() {
            return null;
        }
    }
}
