package bons.spaceprogram.worldedit.mixin;

import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.levelgen.RandomState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** RandomState.random (f_224545_): NoiseWiring (Lithostitched 1.4.11's accessor, MIT). */
@Mixin(RandomState.class)
public interface RandomStateAccessor {
    @Accessor(value = "f_224545_", remap = false)
    PositionalRandomFactory bsp$getRandom();
}
