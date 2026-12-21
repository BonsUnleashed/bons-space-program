package bons.spaceprogram.havens.mixin;

import earth.terrarium.adastra.common.blockentities.machines.OxygenDistributorBlockEntity;
import earth.terrarium.adastra.common.container.BiFluidContainer;
import earth.terrarium.botarium.common.fluid.base.FluidHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Atomic, finite bucket feed only for tagged generated haven machines. */
@Mixin(OxygenDistributorBlockEntity.class)
public abstract class HavenBucketMixin {
    @Inject(method="updateSlots",at=@At("HEAD"),cancellable=true,remap=false)
    private void havenBucket(CallbackInfo ci){
        var self=(OxygenDistributorBlockEntity)(Object)this;
        if(!self.getPersistentData().m_128471_("BspHavenFiniteFeed"))return;
        var input=self.m_8020_(1);
        var bucket=ForgeRegistries.ITEMS.getValue(new ResourceLocation("ad_astra:oxygen_bucket"));
        if(input.m_41720_()!=bucket)return;
        ci.cancel();
        var output=self.m_8020_(2);
        var empty=ForgeRegistries.ITEMS.getValue(new ResourceLocation("minecraft:bucket"));
        if(!output.m_41619_()&&(output.m_41720_()!=empty||output.m_41613_()>=output.m_41741_()))return;
        var oxygen=ForgeRegistries.FLUIDS.getValue(new ResourceLocation("ad_astra:oxygen"));
        var fluid=FluidHolder.ofMillibuckets(oxygen,1000);
        var tank=((BiFluidContainer)self.getFluidContainer().container()).output();
        if(tank.internalInsert(fluid,true)!=fluid.getFluidAmount())return;
        if(tank.internalInsert(fluid,false)!=fluid.getFluidAmount())throw new IllegalStateException("Non-atomic haven oxygen insert");
        input.m_41774_(1);
        if(output.m_41619_())self.m_6836_(2,new ItemStack(empty));
        else output.m_41769_(1);
        self.m_6596_();
    }
}