package bons.spaceprogram.worlds;

import bons.spaceprogram.BonsSpaceProgram;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * 2.6.18 (space sweep 7, lane sites2): structure types that seat a site on its own ground where the vanilla rules
 * cannot reach it on the new terrain.
 * <ul>
 * <li>{@code bons_space_program:sea_floor_site} (SeaFloorSiteStructure): Europa's Vent Lab and Probe Kestrel on the sea
 * floor under the ice shell, the Vent Lab searching for the narrowed vents band.</li>
 * <li>{@code bons_space_program:level_fossil} (LevelFossilStructure): Pluto's mega fossils seated like Nether
 * Expansion's own type, but on the flattest spot of their chunk when the drawn spot is a slope.</li>
 * </ul>
 */
public final class SiteStructures {
    private static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.f_256938_, BonsSpaceProgram.MOD_ID);
    public static final RegistryObject<StructureType<SeaFloorSiteStructure>> SEA_FLOOR_SITE =
            TYPES.register("sea_floor_site", () -> () -> SeaFloorSiteStructure.CODEC);
    public static final RegistryObject<StructureType<LevelFossilStructure>> LEVEL_FOSSIL =
            TYPES.register("level_fossil", () -> () -> LevelFossilStructure.CODEC);

    private SiteStructures() {
    }

    public static void init(IEventBus mod) {
        TYPES.register(mod);
    }
}
