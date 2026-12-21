package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.compat.CompatConfig;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Cosmic Horizons' rocket (rocket_seat, a 10 HP mob) drops nothing when it dies, so lava, suffocation, a mob or the void
 * destroyed the crafted rocket for good. It now drops its rocket item (hull steel/titanium/nickel from DATA_type, the
 * engine tier in the item's "engine" tag, as the placing procedure reads it). Picking it up with shift + right click
 * removes it without dying, so that path is unchanged.
 */
@Mixin(targets = "net.lointain.cosmos.entity.RocketSeatEntity", remap = false)
public abstract class CosmicRocketDropMixin {
    @Shadow
    @Final
    public static EntityDataAccessor<Integer> DATA_type;

    @Shadow
    @Final
    public static EntityDataAccessor<Integer> DATA_engine;

    @Unique
    private boolean bsp_compat$dropped;

    @Inject(method = "m_6469_", at = @At("RETURN"), remap = false)
    private void bsp_compat$drop(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        LivingEntity self = (LivingEntity) (Object) this;
        if (bsp_compat$dropped || !CompatConfig.rocketDropsItem() || self.m_9236_().m_5776_() || !self.m_21224_()) {
            return;
        }
        bsp_compat$dropped = true;
        int type = self.m_20088_().m_135370_(DATA_type);
        int engine = self.m_20088_().m_135370_(DATA_engine);
        String id = type == 1 ? "titanium_space_nodule" : type == 2 ? "nickel_space_nodule" : "steel_space_nodule";
        Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation("cosmos", id));
        if (item == null) {
            return;
        }
        ItemStack stack = new ItemStack(item);
        stack.m_41784_().m_128347_("engine", engine);
        self.m_19983_(stack);
    }
}
