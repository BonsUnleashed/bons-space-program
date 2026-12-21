package bons.spaceprogram.worldedit;

import bons.spaceprogram.worldedit.mixin.StructureTemplatePoolAccessor;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;

/**
 * {@code bons_space_program:add_template_pool_elements}: elements (with weights 1-150) join the listed template pools,
 * after their own, in the raw list and weight times in the drawing list. Ported from Lithostitched 1.4.11's
 * AddTemplatePoolElementsModifier (Copyright (c) 2023 Apollo, MIT License: NOTICE.txt); ADD phase.
 */
public record AddTemplatePoolElements(HolderSet<StructureTemplatePool> templatePools, List<Pair<StructurePoolElement, Integer>> elements) implements Edit {
    public static final Codec<AddTemplatePoolElements> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codecs.registrySet(Registries.f_256948_, "template_pool").forGetter(AddTemplatePoolElements::templatePools),
            Codec.mapPair(StructurePoolElement.f_210468_.fieldOf("element"), Codec.intRange(1, 150).fieldOf("weight"))
                    .codec().listOf().fieldOf("elements").forGetter(AddTemplatePoolElements::elements)
    ).apply(i, AddTemplatePoolElements::new));

    @Override
    public String type() {
        return "bons_space_program:add_template_pool_elements";
    }

    @Override
    public Phase phase() {
        return Phase.ADD;
    }

    @Override
    public void apply(RegistryAccess access) {
        for (Holder<StructureTemplatePool> holder : templatePools) {
            StructureTemplatePoolAccessor pool = (StructureTemplatePoolAccessor) holder.m_203334_();
            List<Pair<StructurePoolElement, Integer>> raw = new ArrayList<>(pool.bsp$getRawTemplates());
            raw.addAll(elements);
            pool.bsp$setRawTemplates(raw);
            ObjectArrayList<StructurePoolElement> templates = new ObjectArrayList<>(pool.bsp$getTemplates());
            for (Pair<StructurePoolElement, Integer> pair : elements) {
                for (int k = 0; k < pair.getSecond(); k++) {
                    templates.add(pair.getFirst());
                }
            }
            pool.bsp$setTemplates(templates);
        }
    }
}
