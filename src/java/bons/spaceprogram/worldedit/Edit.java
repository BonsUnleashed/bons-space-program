package bons.spaceprogram.worldedit;

import com.mojang.serialization.Codec;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.RegistryAccess;

/**
 * One worldgen edit (a file of {@code data/<ns>/bons_space_program/worldgen_edit/}). Ported from Lithostitched 1.4.11's
 * Modifier (Copyright (c) 2023 Apollo, MIT License: NOTICE.txt); only the three types our data uses, no predicates.
 */
public interface Edit {
    /** Lithostitched's ModifierPhase order (its NONE phase is not needed here). */
    enum Phase {
        BEFORE_ALL, REPLACE, ADD, REMOVE, MODIFY, AFTER_ALL
    }

    Map<String, Supplier<Codec<? extends Edit>>> TYPES = Map.of(
            "bons_space_program:remove_structure_set_entries", () -> RemoveStructureSetEntries.CODEC,
            "bons_space_program:set_pool_element_processors", () -> SetPoolElementProcessors.CODEC,
            "bons_space_program:add_template_pool_elements", () -> AddTemplatePoolElements.CODEC);

    Codec<Edit> CODEC = Codecs.dispatch("type", "worldgen edit", TYPES, Edit::type);

    String type();

    Phase phase();

    void apply(RegistryAccess access);
}
