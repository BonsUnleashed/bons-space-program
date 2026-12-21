package bons.spaceprogram.logistics.mixin;

import net.minecraft.server.level.ChunkMap;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * 2.6.12 (space sweep 6 LG1): ChunkMap.save(ChunkAccess) (m_140258_, private), the game's own write of one chunk (Forge's
 * ChunkDataEvent.Save included), for CargoCommit: a cargo pad or chest that just received a shipment is written at once
 * instead of whenever smoothchunk's delayed save pass gets to it.
 */
@Mixin(value = ChunkMap.class, remap = false)
public interface ChunkSaveInvoker {
    @Invoker(value = "m_140258_", remap = false)
    boolean bsp_logistics$save(ChunkAccess chunk);
}
