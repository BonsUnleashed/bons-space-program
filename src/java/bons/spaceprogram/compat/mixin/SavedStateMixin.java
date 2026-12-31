package bons.spaceprogram.compat.mixin;

import bons.spaceprogram.standin.OldChunks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraftforge.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * 2.21.0: NbtUtils.readBlockState (m_247651_) reads a block that is saved by itself: aboard a contraption or a train, falling, pushed by a
 * piston, in the hands of an enderman, in a template. It asks the registry by key, and Forge follows a name that leads elsewhere only for those
 * who ask by name; so there a block of Ad Astra's was air in a world without it, and one of ours in a world that got Ad Astra (OldChunks.known).
 */
@Mixin(NbtUtils.class)
public abstract class SavedStateMixin {
    @ModifyVariable(method = "m_247651_", remap = false, at = @At("HEAD"), argsOnly = true)
    private static CompoundTag bsp_compat$known(CompoundTag saved) {
        return ModList.get() == null ? saved : OldChunks.known(saved);   // before the mods are there nobody has a name of theirs
    }
}
