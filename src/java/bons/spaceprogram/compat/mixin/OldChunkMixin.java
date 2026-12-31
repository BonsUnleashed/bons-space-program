package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.standin.OldChunks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 2.21.0: ChunkSerializer.read (m_188230_) makes a chunk of what is on disk. In a world that was played with Ad Astra and is without it now,
 * or the other way round, doors, pads, flags and machines are put right first (OldChunks); in any other world it asks one switch.
 */
@Mixin(ChunkSerializer.class)
public abstract class OldChunkMixin {
    @Inject(method = "m_188230_", remap = false, at = @At("HEAD"))
    private static void bsp_compat$old(ServerLevel level, PoiManager places, ChunkPos pos, CompoundTag saved, CallbackInfoReturnable<ProtoChunk> made) {
        OldChunks.bring(level, saved);
    }
}
