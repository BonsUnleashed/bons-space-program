package bons.spaceprogram.logistics.mixin;

import java.io.File;
import net.minecraft.world.level.storage.DimensionDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * 2.6.12 (space sweep 6 LG1): DimensionDataStorage.getDataFile(String) (m_78156_, private), the file the game itself
 * saves a SavedData to, so CargoCommit writes the cargo ledger alone (the whole storage's save() would also write every
 * other dirty file of the overworld, Ad Astra's always-dirty planet data among them).
 */
@Mixin(value = DimensionDataStorage.class, remap = false)
public interface DataFileInvoker {
    @Invoker(value = "m_78156_", remap = false)
    File bsp_logistics$dataFile(String name);
}
