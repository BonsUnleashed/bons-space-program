package bons.spaceprogram.wildlife;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public final class NativeRenderer extends GeoEntityRenderer<NativeAnimal> {
    public static void init(IEventBus bus) { bus.addListener(NativeRenderer::register); }
    private static void register(EntityRenderersEvent.RegisterRenderers e) {
        NativeLife.TYPES.values().forEach(t -> e.registerEntityRenderer(t.get(), NativeRenderer::new));
    }
    public NativeRenderer(EntityRendererProvider.Context context) {
        super(context, new Model());
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }
    @Override protected void applyRotations(NativeAnimal e, com.mojang.blaze3d.vertex.PoseStack pose,
                                               float age,float yaw,float partial) {
        super.applyRotations(e,pose,age,yaw,partial);
        if (!e.freeMoving() || e.m_21224_()) return;
        float center=e.m_20206_()*.5F;
        pose.m_252880_(0,center,0);
        pose.m_252781_(com.mojang.math.Axis.f_252403_.m_252977_(-e.bank(partial)));
        // The muzzle points down local -Z. Positive X rotation lifts it during ascent.
        pose.m_252781_(com.mojang.math.Axis.f_252529_.m_252977_(e.tilt(partial)));
        pose.m_252880_(0,-center,0);
    }
    private static final class Model extends GeoModel<NativeAnimal> {
        public ResourceLocation getModelResource(NativeAnimal e) { return e.geometry; }
        public ResourceLocation getTextureResource(NativeAnimal e) { return e.skin(); }
        public ResourceLocation getAnimationResource(NativeAnimal e) { return e.clips; }
    }
}
