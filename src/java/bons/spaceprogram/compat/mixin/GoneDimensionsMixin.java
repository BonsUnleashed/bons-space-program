package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.standin.GoneWorlds;
import com.mojang.serialization.Dynamic;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 2.21.0: LevelStorageSource.readWorldGenSettings (m_247212_) decodes the worlds saved in level.dat, and one that names something no
 * mod has any more stops the whole save from opening. Without Ad Astra its own worlds are taken out first (GoneWorlds). The plugin
 * leaves this hook out when Ad Astra is installed.
 */
@Mixin(LevelStorageSource.class)
public abstract class GoneDimensionsMixin {
    @ModifyVariable(method = "m_247212_", remap = false, at = @At("HEAD"), argsOnly = true)
    private static Dynamic<?> bsp_compat$gone(Dynamic<?> data) {
        return GoneWorlds.without(data);
    }
}
