package bons.spaceprogram.worldedit;

import bons.spaceprogram.worldedit.mixin.SinglePoolElementAccessor;
import bons.spaceprogram.worldedit.mixin.StructureTemplatePoolAccessor;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;

/**
 * {@code bons_space_program:set_pool_element_processors}: the single pool elements of the listed template pools (only
 * those of the given template "locations", if any) get the processor list's processors, after their own with "append"
 * (default true) or instead of them. Ported from Lithostitched 1.4.11's SetPoolElementProcessorsModifier (Copyright (c)
 * 2023 Apollo, MIT License: NOTICE.txt); phase REPLACE when appending, ADD otherwise, as there.
 */
public record SetPoolElementProcessors(HolderSet<StructureTemplatePool> templatePools, Optional<List<ResourceLocation>> locations,
                                       Holder<StructureProcessorList> processorList, boolean append) implements Edit {
    public static final Codec<SetPoolElementProcessors> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codecs.registrySet(Registries.f_256948_, "template_pool").forGetter(SetPoolElementProcessors::templatePools),
            Codecs.singleOrList(ResourceLocation.f_135803_).optionalFieldOf("locations").forGetter(SetPoolElementProcessors::locations),
            StructureProcessorType.f_74468_.fieldOf("processor_list").forGetter(SetPoolElementProcessors::processorList),
            Codec.BOOL.fieldOf("append").orElse(true).forGetter(SetPoolElementProcessors::append)
    ).apply(i, SetPoolElementProcessors::new));

    @Override
    public String type() {
        return "bons_space_program:set_pool_element_processors";
    }

    @Override
    public Phase phase() {
        return append ? Phase.REPLACE : Phase.ADD;
    }

    @Override
    public void apply(RegistryAccess access) {
        for (Holder<StructureTemplatePool> holder : templatePools) {
            StructureTemplatePoolAccessor pool = (StructureTemplatePoolAccessor) holder.m_203334_();
            for (StructurePoolElement element : pool.bsp$getRawTemplates().stream().map(Pair::getFirst).toList()) {
                applyTo(element);
            }
        }
    }

    private void applyTo(StructurePoolElement element) {
        if (!(element instanceof SinglePoolElement)) {
            return;   // (Lithostitched also descends into its own delegating pool element; this mod has none)
        }
        SinglePoolElementAccessor single = (SinglePoolElementAccessor) element;
        Optional<ResourceLocation> template = single.bsp$getTemplate().left();
        if (locations.isEmpty() || (template.isPresent() && locations.get().contains(template.get()))) {
            List<StructureProcessor> processors = new ArrayList<>();
            if (append) {
                processors.addAll(single.bsp$getProcessors().m_203334_().m_74425_());
            }
            processors.addAll(processorList.m_203334_().m_74425_());
            single.bsp$setProcessors(Holder.m_205709_(new StructureProcessorList(processors)));
        }
    }
}
