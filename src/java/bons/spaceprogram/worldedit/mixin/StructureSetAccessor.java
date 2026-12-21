package bons.spaceprogram.worldedit.mixin;

import java.util.List;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** StructureSet.structures (f_210003_), writable: RemoveStructureSetEntries (Lithostitched 1.4.11's accessor, MIT). */
@Mixin(StructureSet.class)
public interface StructureSetAccessor {
    @Mutable
    @Accessor(value = "f_210003_", remap = false)
    void bsp$setStructures(List<StructureSet.StructureSelectionEntry> structures);
}
