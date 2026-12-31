package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.standin.StandIns;
import java.util.List;
import net.minecraft.world.level.DataPackConfig;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 2.21.0: a world keeps the order of its data packs, and Forge (DataPackConfig.addModPacks) puts a mod that is new to a world at the very
 * end. Ad Astra's files, in a world that was played without it, would then lie above the few of them we write anew (its planets' steps,
 * its chests, the ice in its freezer, a biome of Venus). In a new world they lie under ours; here too. The plugin leaves this hook out
 * when Ad Astra is not installed.
 */
@Mixin(DataPackConfig.class)
public abstract class PackOrderMixin {
    /** The packs that are on, the lowest first. */
    @Shadow(remap = false)
    @Final
    private List<String> f_45844_;

    @Inject(method = "addModPacks", remap = false, at = @At("HEAD"))
    private void bsp_compat$under(List<String> mods, CallbackInfo done) {
        StandIns.underOurs(f_45844_, mods);
    }
}
