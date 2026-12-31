package bons.spaceprogram.ships;

import java.util.Set;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.MissingMappingsEvent;

/**
 * 2.6.2 (the owner 2026-10-28, "Only remove the thrusters from Bons space program that only run on electricity"): the
 * thruster (Starlance's first block, 512 FE/t) and C8's large and heavy thrusters are gone. 2.15.0 (the owner 2026-12-27, "remove
 * the small nuclear engine as it does not have space for that"): so is the one-block nuclear thruster. A world saved with them lists
 * their ids in its registry snapshot (level.dat; 2.6.1 was installed on both instances 2026-10-28 03:36). Unhandled,
 * Forge 47.4.16 logs "unidentified mappings", loads the blocks as air and drops the items anyway, and every chunk section
 * that holds one logs a "Recoverable errors" line. These exact ids are remapped to air instead (KNOWLEDGE 2026-10-08:
 * a remap to an already registered object makes Forge alias the old name, so chunk palettes decode it as the target):
 * the blocks load as air and the item stacks are empty, quietly. Block entity types are not in the snapshot (KNOWLEDGE
 * 2026-10-13), so a removed thruster's block entity is skipped with Minecraft's usual warning. Every other missing id
 * keeps Forge's own handling.
 */
public final class RemovedThrusters {
    static final Set<String> BLOCKS = Set.of("thruster_block", "large_thruster_block", "large_thruster_part",
            "heavy_thruster_block", "heavy_thruster_part", "nuclear_thruster_block");
    /** The item ids (the part blocks had none). */
    static final Set<String> ITEMS = Set.of("thruster_block", "large_thruster_block", "heavy_thruster_block",
            "nuclear_thruster_block");

    private RemovedThrusters() {
    }

    static void register() {
        MinecraftForge.EVENT_BUS.addListener(RemovedThrusters::onMissing);
    }

    private static void onMissing(MissingMappingsEvent event) {
        int n = 0;
        for (MissingMappingsEvent.Mapping<Block> m : event.getMappings(ForgeRegistries.Keys.BLOCKS, BonsSpaceShips.MOD_ID)) {
            if (BLOCKS.contains(m.getKey().m_135815_())) {
                m.remap(Blocks.f_50016_);
                n++;
            }
        }
        for (MissingMappingsEvent.Mapping<Item> m : event.getMappings(ForgeRegistries.Keys.ITEMS, BonsSpaceShips.MOD_ID)) {
            if (ITEMS.contains(m.getKey().m_135815_())) {
                m.remap(Items.f_41852_);
                n++;
            }
        }
        if (n > 0) {
            BonsSpaceShips.LOG.info("Bons Space Program [ships]: {} registry entries of the removed thrusters (thruster, large, heavy, one-block nuclear) now load as air", n);
        }
    }
}
