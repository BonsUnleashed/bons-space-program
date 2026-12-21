package bons.spaceprogram.logistics.mixin;

import java.util.function.Consumer;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * 2.6.12 (space sweep 6 LG1): PersistentEntitySectionManager.storeChunkSections(long, Consumer) (m_157512_, private), the
 * call autoSave makes for each loaded chunk, so CargoCommit writes a cargo rocket's or lander's chunk the moment the
 * carrier is gone (or a new lander took the load), not at the next autosave.
 */
@Mixin(value = PersistentEntitySectionManager.class, remap = false)
public interface EntitySectionsInvoker {
    @Invoker(value = "m_157512_", remap = false)
    boolean bsp_logistics$store(long chunk, Consumer<?> onSave);
}
