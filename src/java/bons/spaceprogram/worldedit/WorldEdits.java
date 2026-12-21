package bons.spaceprogram.worldedit;

import bons.spaceprogram.BonsSpaceProgram;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DataPackRegistryEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 2.8.4 (the owner 2026-12-19, "remove both dependencies"): the worldgen tools this mod used from Lithostitched, in the mod
 * itself, so Lithostitched is no dependency any more. Ported from Lithostitched 1.4.11 by Apollo (MIT License; the notice
 * is in NOTICE.txt), only the parts our data uses, with the same JSON fields and the same behaviour:
 * <ul>
 *   <li>worldgen edits, a datapack registry of our own ({@code data/<ns>/bons_space_program/worldgen_edit/*.json}):
 *       {@link RemoveStructureSetEntries} (the planet-only mods' structures leave their sets), {@link
 *       SetPoolElementProcessors} and {@link AddTemplatePoolElements} (Ad Astra's jigsaw pools). Forge honours
 *       forge:conditions in these files like in every datapack registry file;</li>
 *   <li>the structure type {@code bons_space_program:delegating} ({@link DelegatingStructure}: another structure plus a
 *       spawn condition, {@link PlacementCondition});</li>
 *   <li>the structure processors {@code bons_space_program:block_swap}, {@code condition} and {@code set_block}.</li>
 * </ul>
 * The edits are applied in ServerAboutToStartEvent, which Forge posts in DedicatedServer / IntegratedServer.initServer
 * right before loadLevel: the moment Lithostitched applied them (javap of both, 2026-12-19), before any level builds its
 * structure placement. Phases and their order are Lithostitched's; inside a phase, registry (id) order.
 */
public final class WorldEdits {
    public static final ResourceKey<Registry<Edit>> EDITS = ResourceKey.m_135788_(new ResourceLocation(BonsSpaceProgram.MOD_ID, "worldgen_edit"));
    static final DeferredRegister<StructureType<?>> STRUCTURE_TYPES = DeferredRegister.create(Registries.f_256938_, BonsSpaceProgram.MOD_ID);
    static final DeferredRegister<StructureProcessorType<?>> PROCESSORS = DeferredRegister.create(Registries.f_256983_, BonsSpaceProgram.MOD_ID);
    public static final RegistryObject<StructureType<DelegatingStructure>> DELEGATING =
            STRUCTURE_TYPES.register("delegating", () -> () -> DelegatingStructure.CODEC);
    public static final RegistryObject<StructureProcessorType<BlockSwapProcessor>> BLOCK_SWAP =
            PROCESSORS.register("block_swap", () -> () -> BlockSwapProcessor.CODEC);
    public static final RegistryObject<StructureProcessorType<ConditionProcessor>> CONDITION =
            PROCESSORS.register("condition", () -> () -> ConditionProcessor.CODEC);
    public static final RegistryObject<StructureProcessorType<SetBlockProcessor>> SET_BLOCK =
            PROCESSORS.register("set_block", () -> () -> SetBlockProcessor.CODEC);

    private WorldEdits() {
    }

    public static void init(IEventBus mod) {
        STRUCTURE_TYPES.register(mod);
        PROCESSORS.register(mod);
        mod.addListener(WorldEdits::newRegistries);
        MinecraftForge.EVENT_BUS.addListener(WorldEdits::aboutToStart);
    }

    private static void newRegistries(DataPackRegistryEvent.NewRegistry event) {
        event.dataPackRegistry(EDITS, Edit.CODEC);
    }

    private static void aboutToStart(ServerAboutToStartEvent event) {
        apply(event.getServer().m_206579_());
    }

    /** Every edit of the registry, phase by phase; a failing edit is logged and skipped, the others still apply. */
    public static int apply(RegistryAccess access) {
        Registry<Edit> edits = access.m_6632_(EDITS).orElse(null);
        if (edits == null) {
            BonsSpaceProgram.LOG.warn("Bons Space Program [worldgen edits]: no {} registry; nothing applied", EDITS.m_135782_());
            return 0;
        }
        List<Holder.Reference<Edit>> all = new ArrayList<>(edits.m_203611_().toList());
        int applied = 0;
        int failed = 0;
        for (Edit.Phase phase : Edit.Phase.values()) {
            for (Holder.Reference<Edit> holder : all) {
                Edit edit = holder.m_203334_();
                if (edit.phase() != phase) {
                    continue;
                }
                try {
                    edit.apply(access);
                    applied++;
                } catch (RuntimeException e) {
                    failed++;
                    BonsSpaceProgram.LOG.error("Bons Space Program [worldgen edits]: {} failed: {}", edits.m_7981_(edit), e.toString());
                }
            }
        }
        BonsSpaceProgram.LOG.info("Bons Space Program [worldgen edits]: {} applied{}", applied, failed > 0 ? ", " + failed + " FAILED" : "");
        return applied;
    }
}
