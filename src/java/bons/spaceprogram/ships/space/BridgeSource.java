package bons.spaceprogram.ships.space;

import com.simibubi.create.api.behaviour.display.DisplaySource;
import com.simibubi.create.api.registry.CreateRegistries;
import com.simibubi.create.content.redstone.displayLink.DisplayLinkContext;
import com.simibubi.create.content.redstone.displayLink.target.DisplayTargetStats;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import java.util.List;

/** Loaded only on installations with Create. */
public final class BridgeSource extends DisplaySource {
    public static void register(IEventBus mod){
        DeferredRegister<DisplaySource> entries=DeferredRegister.create(CreateRegistries.DISPLAY_SOURCE,"bons_space_program");
        var entry=entries.register("bridge_console",BridgeSource::new);
        entries.register(mod);
        mod.addListener((FMLCommonSetupEvent e)->e.enqueueWork(()->BY_BLOCK.add(Bridge.BLOCK.get(),entry.get())));
    }
    @Override public Component getName(){return Component.m_237115_("block.bons_space_program.bridge_console");}
    @Override public int getPassiveRefreshTicks(){return 40;}
    @Override public List<MutableComponent> provideText(DisplayLinkContext context,DisplayTargetStats stats){
        return context.level() instanceof ServerLevel level?Bridge.read(level,context.getSourcePos()):List.of();
    }
}
