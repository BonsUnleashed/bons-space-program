package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.space.EmptySpaceChunks;
import com.mojang.datafixers.util.Either;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** enable_empty_space_chunk: space chunks are served empty and never saved (see EmptySpaceChunks; inert while off). */
@Mixin(ChunkMap.class)
public abstract class EmptySpaceChunksMixin {
    @Shadow(remap = false)
    @Final
    ServerLevel f_140133_;

    @Inject(method = "m_140292_", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_ships$emptyChunk(ChunkHolder holder, ChunkStatus status,
                                             CallbackInfoReturnable<CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> cir) {
        ChunkPos pos = holder.m_140092_();
        if (EmptySpaceChunks.applies(f_140133_, pos.f_45578_, pos.f_45579_)) {
            EmptySpaceChunks.EmptyChunk empty = new EmptySpaceChunks.EmptyChunk(f_140133_, pos);
            ChunkAccess chunk = status.m_62494_() == ChunkStatus.ChunkType.PROTOCHUNK ? new ImposterProtoChunk(empty, true) : empty;
            cir.setReturnValue(CompletableFuture.completedFuture(Either.left(chunk)));
        }
    }

    @Inject(method = "m_140258_", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_ships$noSave(ChunkAccess chunk, CallbackInfoReturnable<Boolean> cir) {
        if (chunk instanceof EmptySpaceChunks.EmptyChunk || chunk instanceof ImposterProtoChunk imposter
                && imposter.m_62768_() instanceof EmptySpaceChunks.EmptyChunk) {
            cir.setReturnValue(false);
        }
    }
}
