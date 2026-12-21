package bons.spaceprogram.worldedit;

import bons.spaceprogram.worldedit.mixin.StructureSetAccessor;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;

/**
 * {@code bons_space_program:remove_structure_set_entries}: the listed structures leave the listed structure sets, so they
 * generate nowhere and /locate finds none, whatever the pack order. Ported from Lithostitched 1.4.11's
 * RemoveStructureSetEntriesModifier (Copyright (c) 2023 Apollo, MIT License: NOTICE.txt); fields "structure_set" (or
 * "structure_sets") and "structures", REMOVE phase.
 */
public record RemoveStructureSetEntries(HolderSet<StructureSet> structureSets, List<Holder<Structure>> entries) implements Edit {
    public static final Codec<RemoveStructureSetEntries> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codecs.registrySet(Registries.f_256998_, "structure_set").forGetter(RemoveStructureSetEntries::structureSets),
            Structure.f_226554_.listOf().fieldOf("structures").forGetter(RemoveStructureSetEntries::entries)
    ).apply(i, RemoveStructureSetEntries::new));

    @Override
    public String type() {
        return "bons_space_program:remove_structure_set_entries";
    }

    @Override
    public Phase phase() {
        return Phase.REMOVE;
    }

    @Override
    public void apply(RegistryAccess access) {
        for (Holder<StructureSet> holder : structureSets) {
            StructureSet set = holder.m_203334_();
            List<StructureSet.StructureSelectionEntry> kept = new ArrayList<>(set.f_210003_());
            kept.removeIf(entry -> entries.contains(entry.f_210026_()));
            ((StructureSetAccessor) (Object) set).bsp$setStructures(kept);
        }
    }
}
