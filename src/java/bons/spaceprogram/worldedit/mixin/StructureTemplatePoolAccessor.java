package bons.spaceprogram.worldedit.mixin;

import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.List;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * StructureTemplatePool.rawTemplates (f_210559_) and templates (f_210560_), writable: AddTemplatePoolElements and
 * SetPoolElementProcessors (Lithostitched 1.4.11's accessor, MIT).
 */
@Mixin(StructureTemplatePool.class)
public interface StructureTemplatePoolAccessor {
    @Accessor(value = "f_210559_", remap = false)
    List<Pair<StructurePoolElement, Integer>> bsp$getRawTemplates();

    @Mutable
    @Accessor(value = "f_210559_", remap = false)
    void bsp$setRawTemplates(List<Pair<StructurePoolElement, Integer>> rawTemplates);

    @Accessor(value = "f_210560_", remap = false)
    ObjectArrayList<StructurePoolElement> bsp$getTemplates();

    @Mutable
    @Accessor(value = "f_210560_", remap = false)
    void bsp$setTemplates(ObjectArrayList<StructurePoolElement> templates);
}
