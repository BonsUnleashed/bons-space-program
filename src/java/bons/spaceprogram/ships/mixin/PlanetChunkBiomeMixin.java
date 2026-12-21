package bons.spaceprogram.ships.mixin;

import bons.spaceprogram.ships.space.PlanetTops;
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
 * 2.6.11 (space sweep 6 F1): a chunk read in a Cosmic Horizons world that was saved before its planet's build top was
 * raised gets biomes above its old top (space.PlanetTops) instead of vanilla's plains. Forge's ChunkDataEvent.Load is no
 * substitute: it carries no level for a ProtoChunk.
 */
@Mixin(value = ChunkSerializer.class, remap = false)
public abstract class PlanetChunkBiomeMixin {
    @Inject(method = "m_188230_", at = @At("RETURN"), remap = false)
    private static void bsp_ships$biomesAbove(ServerLevel level, PoiManager poi, ChunkPos pos, CompoundTag tag,
                                              CallbackInfoReturnable<ProtoChunk> cir) {
        PlanetTops.fillAbove(level, tag, cir.getReturnValue());
    }
}
