package bons.spaceprogram.thirdkind;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** 2.6.10 (the owner 2026-11-12, "Remove this depedency!"): the Bellback and the Veilwing are our own mounts (XenoMount), no
 *  longer Ice and Fire's hippocampus and hippogryph, so they exist in every pack. Was IceAndFireContent (2.5.0-2.6.8).
 *  Registered at the same place in XenoMod.init as before (first), so with Ice and Fire present every registry lists the
 *  same entries in the same order as 2.6.8; new here: the mount menu, six sounds, three spawn eggs (Thornback, Bellback,
 *  Veilwing, after every other item). The food and armour tags hold Ice and Fire's own choices (vanilla items). */
public final class MountContent {
    public static RegistryObject<EntityType<Bellback>> BELLBACK;
    public static RegistryObject<EntityType<Veilwing>> VEILWING;
    static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(ForgeRegistries.MENU_TYPES, XenoMod.ID);
    static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, XenoMod.ID);
    public static final RegistryObject<MenuType<MountMenu>> MENU = MENUS.register("mount", () -> IForgeMenuType.create(MountMenu::client));
    static final RegistryObject<SoundEvent> BELLBACK_AMBIENT = sound("entity.bellback.ambient"), BELLBACK_HURT = sound("entity.bellback.hurt"),
            BELLBACK_DEATH = sound("entity.bellback.death"), VEILWING_AMBIENT = sound("entity.veilwing.ambient"),
            VEILWING_HURT = sound("entity.veilwing.hurt"), VEILWING_DEATH = sound("entity.veilwing.death");
    // Ice and Fire 2.1.13's tags for its hippocampus / hippogryph, same contents
    static final TagKey<Item> BELLBACK_BREED = tag("mount/bellback_breed"), BELLBACK_TREAT = tag("mount/bellback_treat"),
            BELLBACK_TEMPT = tag("mount/bellback_tempt"), VEILWING_BREED = tag("mount/veilwing_breed"),
            VEILWING_TAME = tag("mount/veilwing_tame"), VEILWING_TEMPT = tag("mount/veilwing_tempt");
    // armour: vanilla horse armour, plus Ice and Fire's hippogryph armour as optional entries (a Veilwing that wore it keeps it)
    static final TagKey<Item> ARMOR_IRON = tag("mount/armor_iron"), ARMOR_GOLD = tag("mount/armor_gold"), ARMOR_DIAMOND = tag("mount/armor_diamond");

    private MountContent() {
    }

    private static RegistryObject<SoundEvent> sound(String path) {
        return SOUNDS.register(path, () -> SoundEvent.m_262824_(XenoMod.id(path)));
    }

    private static TagKey<Item> tag(String path) {
        return TagKey.m_203882_(Registries.f_256913_, XenoMod.id(path));
    }

    /** XenoMod.init, where IceAndFireContent.registerEntities was: same ids, sizes, tracking range and update interval. */
    static void registerEntities() {
        BELLBACK = XenoMod.ENTITIES.register("bellback", () -> EntityType.Builder.<Bellback>m_20704_(Bellback::new, MobCategory.CREATURE)
                .m_20699_(2.2F, 2.2F).m_20702_(8).m_20717_(3).m_20712_(XenoMod.ID + ":bellback"));
        VEILWING = XenoMod.ENTITIES.register("veilwing", () -> EntityType.Builder.<Veilwing>m_20704_(Veilwing::new, MobCategory.CREATURE)
                .m_20699_(1.9F, 2.8F).m_20702_(10).m_20717_(3).m_20712_(XenoMod.ID + ":veilwing"));
    }

    /** After every other Third Kind item (XenoMod.init): the legacy mounts' spawn eggs, in the Space Program tab. */
    static void registerItems() {
        egg("thornback", XenoMod.THORNBACK, 0xe9957c, 0x5a2a1c);
        egg("bellback", BELLBACK, 0x66d3d0, 0x1d3f5c);
        egg("veilwing", VEILWING, 0xb3a8e3, 0x3a2d5e);
    }

    private static void egg(String id, RegistryObject<? extends EntityType<? extends Mob>> type, int back, int spots) {
        XenoMod.CONTENT.put(id + "_spawn_egg", XenoMod.ITEMS.register(id + "_spawn_egg", () -> new ForgeSpawnEggItem(type, back, spots, new Item.Properties())));
    }

    static void init(IEventBus bus) {
        MENUS.register(bus);
        SOUNDS.register(bus);
        bus.addListener(MountContent::attributes);
    }

    /** The 2.6.8 values: the Bellback on Ice and Fire's hippocampus base (40 health, speed .3, attack 1 overridden), the
     *  Veilwing on its hippogryph base (flying speed 1.0 = hippogryphFlightSpeedMod, follow range 32). */
    private static void attributes(EntityAttributeCreationEvent e) {
        e.put(BELLBACK.get(), Mob.m_21552_().m_22268_(Attributes.f_22276_, 100).m_22268_(Attributes.f_22279_, .35)
                .m_22268_(Attributes.f_22281_, 1).m_22268_(Attributes.f_22284_, 8).m_22268_(Attributes.f_22278_, .5).m_22265_());
        e.put(VEILWING.get(), Mob.m_21552_().m_22268_(Attributes.f_22276_, 90).m_22268_(Attributes.f_22279_, .32)
                .m_22268_(Attributes.f_22280_, 1).m_22268_(Attributes.f_22281_, 10).m_22268_(Attributes.f_22277_, 32)
                .m_22268_(Attributes.f_22284_, 6).m_22265_());
    }

    /** 0 none, 1 iron, 2 gold, 3 diamond (Ice and Fire's armour types, 10 / 20 / 30 armour). */
    static int armorTier(ItemStack stack) {
        if (stack.m_41619_()) return 0;
        if (stack.m_204117_(ARMOR_DIAMOND) || stack.m_150930_(Items.f_42653_)) return 3;
        if (stack.m_204117_(ARMOR_GOLD) || stack.m_150930_(Items.f_42652_)) return 2;
        if (stack.m_204117_(ARMOR_IRON) || stack.m_150930_(Items.f_42651_)) return 1;
        return 0;
    }
}
