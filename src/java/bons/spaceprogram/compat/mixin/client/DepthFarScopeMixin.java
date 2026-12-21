package bons.spaceprogram.compat.mixin.client;

import bons.spaceprogram.compat.CompatConfig;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;
import org.joml.primitives.AABBdc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.valkyrienskies.core.api.ships.ClientShip;
import org.valkyrienskies.mod.common.VSGameUtilsKt;

/**
 * Cosmic Horizons' MixinGameRenderer makes GameRenderer.getDepthFar() return +Infinity in every dimension so its
 * planets thousands of blocks away are never clipped. In the overworld that infinite far plane is what shader packs
 * and Distant Horizons get too: in the look test (2026-10-11, Complementary + DH) the overworld lost all its clouds and
 * the water reflections broke as soon as Cosmic Horizons was installed, with or without its sky changes.
 *
 * <p>This runs first (priority 900, before Cosmic Horizons' head inject): outside Cosmic Horizons' own dimensions it
 * returns what the game would without Cosmic Horizons, vanilla's renderDistance * 4 widened, as Valkyrien Skies'
 * includeShipsIn does, to the farthest corner of every loaded ship's render box (VS's own hook sits on the method's
 * return and is skipped by any early return, so its rule is repeated here). Inside cosmos:* the infinite far plane stays.
 */
@Mixin(value = GameRenderer.class, priority = 900, remap = false)
public abstract class DepthFarScopeMixin {
    @Shadow(remap = false)
    private float f_109062_;
    @Shadow(remap = false)
    @Final
    private Camera f_109054_;

    @Unique
    private static int bsp_compat$vs = -1;

    @Inject(method = "m_172790_", at = @At("HEAD"), cancellable = true, remap = false)
    private void bsp_compat$far(CallbackInfoReturnable<Float> cir) {
        if (!CompatConfig.scopeFarPlane()) {
            return;
        }
        Minecraft mc = Minecraft.m_91087_();
        ClientLevel level = mc.f_91073_;
        if (level == null || "cosmos".equals(level.m_46472_().m_135782_().m_135827_())) {
            return;
        }
        float far = this.f_109062_ * 4.0F;
        if (bsp_compat$vs < 0) {
            bsp_compat$vs = ModList.get().isLoaded("valkyrienskies") ? 1 : 0;
        }
        if (bsp_compat$vs == 1) {
            try {
                Vec3 cam = this.f_109054_.m_90583_();
                for (ClientShip ship : VSGameUtilsKt.getShipObjectWorld(mc).getLoadedShips()) {
                    AABBdc b = ship.getRenderAABB();
                    double x = Math.max(sq(b.minX() - cam.f_82479_), sq(b.maxX() - cam.f_82479_));
                    double y = Math.max(sq(b.minY() - cam.f_82480_), sq(b.maxY() - cam.f_82480_));
                    double z = Math.max(sq(b.minZ() - cam.f_82481_), sq(b.maxZ() - cam.f_82481_));
                    far = Math.max(far, (float) Math.sqrt(x + y + z));
                }
            } catch (Throwable t) {
                bsp_compat$vs = 0;
            }
        }
        cir.setReturnValue(far);
    }

    @Unique
    private static double sq(double v) {
        return v * v;
    }
}
