package bons.spaceprogram.compat.mixin;

import net.minecraft.world.entity.projectile.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 1.3.0: read access to AbstractArrow.inGround (f_36703_) for CosmicArrowGroundMixin. */
@Mixin(value = AbstractArrow.class, remap = false)
public interface AbstractArrowGroundAccessor {
    @Accessor(value = "f_36703_", remap = false)
    boolean bsp_compat$inGround();
}
