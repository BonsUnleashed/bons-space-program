package bons.spaceprogram.logistics.mixin.client;

import bons.spaceprogram.logistics.SpaceConfig;
import bons.spaceprogram.logistics.client.StationButton;
import earth.terrarium.adastra.api.planets.Planet;
import earth.terrarium.adastra.client.screens.PlanetsScreen;
import earth.terrarium.adastra.common.menus.PlanetsMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * F13 fallback: Ad Astra shows the station "+" on every planet page (init sets it visible, render sets it again every
 * frame). Hide it after both where no station can be built (StationButton.buildable).
 */
@Mixin(value = PlanetsScreen.class, remap = false)
public abstract class PlanetsScreenStationButtonMixin {
    @Shadow
    private Button addSpaceStatonButton;

    @Shadow
    private Planet selectedPlanet;

    @Inject(method = "m_7856_()V", at = @At("TAIL"), remap = false)
    private void bsp_logistics$initButton(CallbackInfo ci) {
        bsp_logistics$hide();
    }

    @Inject(method = "m_88315_(Lnet/minecraft/client/gui/GuiGraphics;IIF)V", at = @At("TAIL"), remap = false)
    private void bsp_logistics$renderButton(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        bsp_logistics$hide();
    }

    @Unique
    private void bsp_logistics$hide() {
        if (addSpaceStatonButton == null || selectedPlanet == null || !SpaceConfig.hideStationButton()) {
            return;
        }
        PlanetsMenu menu = ((PlanetsScreen) (Object) this).m_6262_();
        if (!StationButton.buildable(menu, selectedPlanet)) {
            addSpaceStatonButton.f_93624_ = false;
        }
    }
}
