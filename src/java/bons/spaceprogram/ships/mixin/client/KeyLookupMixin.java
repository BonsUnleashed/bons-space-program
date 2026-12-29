package bons.spaceprogram.ships.mixin.client;

import bons.spaceprogram.ships.helm.client.HelmClient;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.settings.KeyMappingLookup;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 2.10.0: at a helm, a key the helm uses reaches the helm and no other mod (see HelmClient.heard). */
@Mixin(value = KeyMappingLookup.class, remap = false)
public abstract class KeyLookupMixin {
    @Inject(method = "getAll(Lcom/mojang/blaze3d/platform/InputConstants$Key;)Ljava/util/List;", at = @At("RETURN"), cancellable = true, remap = false)
    private void bsp_ships$helmKeys(InputConstants.Key key, CallbackInfoReturnable<List<KeyMapping>> cir) {
        List<KeyMapping> all = cir.getReturnValue();
        List<KeyMapping> left = HelmClient.heard(key, all);
        if (left != all) {
            cir.setReturnValue(left);
        }
    }
}
