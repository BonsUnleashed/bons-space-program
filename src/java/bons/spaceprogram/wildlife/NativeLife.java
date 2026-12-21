package bons.spaceprogram.wildlife;

import java.util.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.item.Item;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.registries.*;

/** Planetary wildlife. The three lab strains retain their optional registry entries. */
public final class NativeLife {
    static final String NS = "bons_space_program";
    static final Map<Kind, RegistryObject<EntityType<NativeAnimal>>> TYPES = new EnumMap<>(Kind.class);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, NS);
    private static final DeferredRegister<Item> EGGS = DeferredRegister.create(ForgeRegistries.ITEMS, NS);

    public static EntityType<?> type(Kind k) { return TYPES.get(k).get(); }

    public static void init(IEventBus mod) {
        for (Kind k : Kind.values()) {
            if (k.mode.equals("lab")) continue;
            var type = ENTITIES.register(k.id, () -> {
                var b = EntityType.Builder.<NativeAnimal>m_20704_((t,l) -> k.hostile
                        ? new NativeAnimal.Hunter(t,l,k) : new NativeAnimal(t,l,k), k.category)
                        .m_20699_(k.width,k.height).m_20702_(k.flying ? 10 : 8).m_20717_(3);
                if (k.volcanic || k == Kind.FORGE_LACE || k == Kind.WICK_HUNTER || k == Kind.FLINT_WYVERN ||
                        k == Kind.FUMAROLE_BOAR || k == Kind.CINDER_BOUNCER) b.m_20719_();
                return b.m_20712_(NS + ":" + k.id);
            });
            TYPES.put(k,type);
            EGGS.register(k.id + "_spawn_egg", () -> new ForgeSpawnEggItem(type,k.coat,k.signal,new Item.Properties()));
        }
        ENTITIES.register(mod);
        EGGS.register(mod);
        mod.addListener(NativeLife::attributesEvent);
        mod.addListener(NativeLife::placements);
        mod.addListener(NativeLife::tabs);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> NativeRenderer.init(mod));
    }

    public static AttributeSupplier.Builder attributes(Kind k) {
        return Mob.m_21552_().m_22268_(Attributes.f_22276_, k.health)
                .m_22268_(Attributes.f_22279_, k.speed).m_22268_(Attributes.f_22281_, k.bite)
                .m_22268_(Attributes.f_22284_, k.mode.equals("lab") ? (k == Kind.HEMOPHAGE ? 5 : 2) : 0)
                .m_22268_(Attributes.f_22277_, k.hostile ? 26 : 16);
    }

    private static void attributesEvent(EntityAttributeCreationEvent e) {
        TYPES.forEach((k,t) -> e.put(t.get(),attributes(k).m_22265_()));
    }

    private static void placements(SpawnPlacementRegisterEvent e) {
        TYPES.forEach((k,t) -> e.register(t.get(), k.flying || k.liquid ? SpawnPlacements.Type.NO_RESTRICTIONS :
                SpawnPlacements.Type.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (type,l,reason,p,r) -> NativeAnimal.canPlace(k,l,reason,p) && NativeAnimal.darkEnough(k,l,reason,p,r),
                SpawnPlacementRegisterEvent.Operation.REPLACE));
    }

    private static void tabs(BuildCreativeModeTabContentsEvent e) {
        if (e.getTabKey() == net.minecraft.world.item.CreativeModeTabs.f_256731_) EGGS.getEntries().forEach(x -> e.accept(x));
    }
}
