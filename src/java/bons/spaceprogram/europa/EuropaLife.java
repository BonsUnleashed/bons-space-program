package bons.spaceprogram.europa;

import com.mojang.serialization.Codec;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SmithingTemplateItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.armortrim.TrimPattern;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.event.AnvilUpdateEvent;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * The europa part of Bons Space Program (was Bons Europa Life 1.0.0): five original species for the ocean under
 * Europa's ice shell. Sources use SRG names for Minecraft members (production Forge 1.20.1 runtime names); the official
 * name of every non-obvious member is noted beside it.
 */
public final class EuropaLife {
    public static final String ID = bons.spaceprogram.BonsSpaceProgram.MOD_ID;

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ID);
    public static final DeferredRegister<Codec<? extends BiomeModifier>> MODIFIERS =
            DeferredRegister.create(ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS, ID);

    public static final RegistryObject<Codec<ConfiguredSpawns>> CONFIGURED_SPAWNS = MODIFIERS.register("configured_spawns", () -> ConfiguredSpawns.CODEC);

    // TagKey.create / Registries.ENTITY_TYPE / Registries.ITEM
    public static final TagKey<EntityType<?>> NATIVES = TagKey.m_203882_(Registries.f_256939_, id("europa_natives"));
    public static final TagKey<Item> ELYTRA_REPAIR = TagKey.m_203882_(Registries.f_256913_, id("elytra_repair_materials"));
    // ResourceKey.create(Registries.TRIM_PATTERN, ...)
    public static final ResourceKey<TrimPattern> VENT_CHITIN_TRIM = ResourceKey.m_135785_(Registries.f_266063_, id("vent_chitin"));

    // ---- entities: EntityType.Builder.of(..).sized(w, h).clientTrackingRange(r).build(id)
    public static final RegistryObject<EntityType<Glimmerfin>> GLIMMERFIN = ENTITIES.register("glimmerfin",
            () -> EntityType.Builder.<Glimmerfin>m_20704_(Glimmerfin::new, MobCategory.WATER_AMBIENT).m_20699_(0.5F, 0.35F).m_20702_(4).m_20712_(ID + ":glimmerfin"));
    public static final RegistryObject<EntityType<RimeDrifter>> RIME_DRIFTER = ENTITIES.register("rime_drifter",
            () -> EntityType.Builder.<RimeDrifter>m_20704_(RimeDrifter::new, MobCategory.WATER_CREATURE).m_20699_(1.3F, 1.2F).m_20702_(8).m_20712_(ID + ":rime_drifter"));
    public static final RegistryObject<EntityType<Ventcrawler>> VENTCRAWLER = ENTITIES.register("ventcrawler",
            () -> EntityType.Builder.<Ventcrawler>m_20704_(Ventcrawler::new, MobCategory.UNDERGROUND_WATER_CREATURE).m_20699_(1.3F, 0.7F).m_20702_(8).m_20712_(ID + ":ventcrawler"));
    public static final RegistryObject<EntityType<Tidewing>> TIDEWING = ENTITIES.register("tidewing",
            () -> EntityType.Builder.<Tidewing>m_20704_(Tidewing::new, MobCategory.WATER_CREATURE).m_20699_(2.6F, 0.8F).m_20702_(10).m_20712_(ID + ":tidewing"));
    public static final RegistryObject<EntityType<HollowLurker>> HOLLOW_LURKER = ENTITIES.register("hollow_lurker",
            () -> EntityType.Builder.<HollowLurker>m_20704_(HollowLurker::new, MobCategory.MONSTER).m_20699_(2.2F, 1.6F).m_20702_(10).m_20712_(ID + ":hollow_lurker"));

    // ---- sounds (definitions in assets/bons_space_program/sounds.json delegate to re-pitched vanilla events)
    public static final RegistryObject<SoundEvent> GLIMMERFIN_HURT = sound("entity.glimmerfin.hurt");
    public static final RegistryObject<SoundEvent> GLIMMERFIN_DEATH = sound("entity.glimmerfin.death");
    public static final RegistryObject<SoundEvent> GLIMMERFIN_FLOP = sound("entity.glimmerfin.flop");
    public static final RegistryObject<SoundEvent> RIME_DRIFTER_AMBIENT = sound("entity.rime_drifter.ambient");
    public static final RegistryObject<SoundEvent> RIME_DRIFTER_HURT = sound("entity.rime_drifter.hurt");
    public static final RegistryObject<SoundEvent> RIME_DRIFTER_DEATH = sound("entity.rime_drifter.death");
    public static final RegistryObject<SoundEvent> RIME_DRIFTER_STING = sound("entity.rime_drifter.sting");
    public static final RegistryObject<SoundEvent> VENTCRAWLER_AMBIENT = sound("entity.ventcrawler.ambient");
    public static final RegistryObject<SoundEvent> VENTCRAWLER_HURT = sound("entity.ventcrawler.hurt");
    public static final RegistryObject<SoundEvent> VENTCRAWLER_DEATH = sound("entity.ventcrawler.death");
    public static final RegistryObject<SoundEvent> VENTCRAWLER_STEP = sound("entity.ventcrawler.step");
    public static final RegistryObject<SoundEvent> VENTCRAWLER_PINCH = sound("entity.ventcrawler.pinch");
    public static final RegistryObject<SoundEvent> TIDEWING_AMBIENT = sound("entity.tidewing.ambient");
    public static final RegistryObject<SoundEvent> TIDEWING_HURT = sound("entity.tidewing.hurt");
    public static final RegistryObject<SoundEvent> TIDEWING_DEATH = sound("entity.tidewing.death");
    public static final RegistryObject<SoundEvent> HOLLOW_LURKER_AMBIENT = sound("entity.hollow_lurker.ambient");
    public static final RegistryObject<SoundEvent> HOLLOW_LURKER_HURT = sound("entity.hollow_lurker.hurt");
    public static final RegistryObject<SoundEvent> HOLLOW_LURKER_DEATH = sound("entity.hollow_lurker.death");
    public static final RegistryObject<SoundEvent> HOLLOW_LURKER_WINDUP = sound("entity.hollow_lurker.windup");
    public static final RegistryObject<SoundEvent> HOLLOW_LURKER_BITE = sound("entity.hollow_lurker.bite");

    // ---- blocks. Properties.of().mapColor(..).forceSolidOn().requiresCorrectToolForDrops().strength(..).sound(..)
    //      .lightLevel(..).noOcclusion().pushReaction(..) - the glimmer lantern copies the vanilla lantern minus 1 light.
    public static final RegistryObject<Block> GLIMMER_LANTERN = BLOCKS.register("glimmer_lantern", () -> new LanternBlock(
            BlockBehaviour.Properties.m_284310_().m_284180_(MapColor.f_283772_).m_280606_().m_60999_().m_60978_(3.5F)
                    .m_60918_(SoundType.f_56762_).m_60953_(state -> 14).m_60955_().m_278166_(PushReaction.DESTROY)));
    public static final RegistryObject<Block> VENT_CHITIN_BLOCK = BLOCKS.register("vent_chitin_block", () -> new Block(
            BlockBehaviour.Properties.m_284310_().m_284180_(MapColor.f_283846_).m_60999_().m_60913_(3.0F, 9.0F).m_60918_(SoundType.f_154679_)));
    public static final RegistryObject<Block> LUMINOUS_LAMP = BLOCKS.register("luminous_lamp", () -> new Block(
            BlockBehaviour.Properties.m_284310_().m_284180_(MapColor.f_283821_).m_60978_(0.3F).m_60918_(SoundType.f_222465_).m_60953_(state -> 15)));

    // ---- items
    public static final RegistryObject<Item> GLIMMERFIN_FOOD = ITEMS.register("glimmerfin", () -> new Item(new Item.Properties()
            .m_41489_(new FoodProperties.Builder().m_38760_(2).m_38758_(0.1F).m_38767_())));
    public static final RegistryObject<Item> COOKED_GLIMMERFIN = ITEMS.register("cooked_glimmerfin", () -> new Item(new Item.Properties()
            .m_41489_(new FoodProperties.Builder().m_38760_(5).m_38758_(0.6F).m_38762_(new MobEffectInstance(MobEffects.f_19611_, 200, 0), 1.0F).m_38767_())));
    public static final RegistryObject<Item> GLIMMERFIN_BUCKET = ITEMS.register("glimmerfin_bucket",
            () -> new MobBucketItem(GLIMMERFIN, () -> Fluids.f_76193_, () -> SoundEvents.f_11779_, new Item.Properties().m_41487_(1)));
    public static final RegistryObject<Item> GLIMMER_SCALE = plain("glimmer_scale");
    public static final RegistryObject<Item> GLIMMER_LANTERN_ITEM = block(GLIMMER_LANTERN);
    public static final RegistryObject<Item> RIME_JELLY = plain("rime_jelly");
    public static final RegistryObject<Item> VENT_CHITIN = plain("vent_chitin");
    public static final RegistryObject<Item> VENT_CHITIN_BLOCK_ITEM = block(VENT_CHITIN_BLOCK);
    public static final RegistryObject<Item> SULPHUR_CRUST = plain("sulphur_crust");
    public static final RegistryObject<Item> TRIM_TEMPLATE = ITEMS.register("vent_chitin_armor_trim_smithing_template",
            () -> SmithingTemplateItem.m_266304_(VENT_CHITIN_TRIM));
    public static final RegistryObject<Item> TIDEWING_MEMBRANE = plain("tidewing_membrane");
    public static final RegistryObject<Item> LURKER_FANG = ITEMS.register("lurker_fang", () -> new Item(new Item.Properties().m_41497_(Rarity.UNCOMMON)));
    public static final RegistryObject<Item> LURKER_FANG_DAGGER = ITEMS.register("lurker_fang_dagger",
            () -> new SwordItem(FangTier.INSTANCE, 2, -1.8F, new Item.Properties()));
    public static final RegistryObject<Item> LUMINOUS_ORGAN = ITEMS.register("luminous_organ", () -> new Item(new Item.Properties().m_41497_(Rarity.UNCOMMON)));
    public static final RegistryObject<Item> LUMINOUS_LAMP_ITEM = block(LUMINOUS_LAMP);

    public static final RegistryObject<Item> GLIMMERFIN_EGG = egg("glimmerfin", GLIMMERFIN, 0x0E2A40, 0x7FF5FF);
    public static final RegistryObject<Item> RIME_DRIFTER_EGG = egg("rime_drifter", RIME_DRIFTER, 0xBFE6F5, 0x4FC8F0);
    public static final RegistryObject<Item> VENTCRAWLER_EGG = egg("ventcrawler", VENTCRAWLER, 0x1A2533, 0x4FD8FF);
    public static final RegistryObject<Item> TIDEWING_EGG = egg("tidewing", TIDEWING, 0x123A4A, 0xCFE4EA);
    public static final RegistryObject<Item> HOLLOW_LURKER_EGG = egg("hollow_lurker", HOLLOW_LURKER, 0x0A0F1A, 0x9FFFF5);

    private EuropaLife() {
    }

    public static void init(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        SOUNDS.register(bus);
        MODIFIERS.register(bus);
        MinecraftForge.EVENT_BUS.addListener(EuropaLife::onAnvil);
    }

    /** The europa part of the mod's creative tab. */
    public static void tabItems(CreativeModeTab.Output out) {
        for (RegistryObject<Item> item : java.util.List.of(GLIMMERFIN_FOOD, COOKED_GLIMMERFIN, GLIMMERFIN_BUCKET, GLIMMER_SCALE,
                GLIMMER_LANTERN_ITEM, RIME_JELLY, VENT_CHITIN, VENT_CHITIN_BLOCK_ITEM, SULPHUR_CRUST, TRIM_TEMPLATE, TIDEWING_MEMBRANE,
                LURKER_FANG, LURKER_FANG_DAGGER, LUMINOUS_ORGAN, LUMINOUS_LAMP_ITEM, GLIMMERFIN_EGG, RIME_DRIFTER_EGG,
                VENTCRAWLER_EGG, TIDEWING_EGG, HOLLOW_LURKER_EGG)) {
            out.m_246326_(item.get());
        }
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(ID, path);
    }

    private static RegistryObject<SoundEvent> sound(String path) {
        return SOUNDS.register(path, () -> bons.spaceprogram.voices.Voices.event(id(path)));   // X7 (2.6.18, lane voices): a fixed range for the voices that carry, createVariableRangeEvent for the rest
    }

    private static RegistryObject<Item> plain(String path) {
        return ITEMS.register(path, () -> new Item(new Item.Properties()));
    }

    private static RegistryObject<Item> block(RegistryObject<Block> block) {
        return ITEMS.register(block.getId().m_135815_(), () -> new BlockItem(block.get(), new Item.Properties()));
    }

    private static RegistryObject<Item> egg(String name, RegistryObject<? extends EntityType<? extends net.minecraft.world.entity.Mob>> type, int base, int spots) {
        return ITEMS.register(name + "_spawn_egg", () -> new ForgeSpawnEggItem(type, base, spots, new Item.Properties()));
    }

    /** Tidewing membrane mends elytra like phantom membrane (vanilla hardcodes the phantom membrane, so this goes through the anvil event). */
    static void onAnvil(AnvilUpdateEvent event) {
        ItemStack left = event.getLeft();
        ItemStack right = event.getRight();
        // isEmpty, getItem, is(Item), is(TagKey), isDamaged
        if (left.m_41619_() || right.m_41619_() || !(left.m_41720_() instanceof ElytraItem) || right.m_150930_(Items.f_42714_)
                || !right.m_204117_(ELYTRA_REPAIR) || !left.m_41768_()) {
            return;
        }
        ItemStack out = left.m_41777_();
        int perItem = Math.max(1, left.m_41776_() / 4);
        int damage = out.m_41773_();
        int used = 0;
        while (damage > 0 && used < right.m_41613_()) {
            damage = Math.max(0, damage - perItem);
            used++;
        }
        out.m_41721_(damage);
        int cost = left.m_41610_() + right.m_41610_() + used;
        String name = event.getName();
        if (name == null || name.isBlank()) {
            if (left.m_41788_()) {
                out.m_41787_();
                cost++;
            }
        } else if (!name.equals(left.m_41786_().getString())) {
            out.m_41714_(Component.m_237113_(name));
            cost++;
        }
        Player player = event.getPlayer();
        if (cost >= 40 && (player == null || !player.m_150110_().f_35937_)) {
            return;   // vanilla's "Too Expensive"
        }
        out.m_41742_(left.m_41610_() * 2 + 1);
        event.setOutput(out);
        event.setCost(cost);
        event.setMaterialCost(used);
    }

    @Mod.EventBusSubscriber(modid = ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModEvents {
        private ModEvents() {
        }

        @SubscribeEvent
        public static void attributes(EntityAttributeCreationEvent event) {
            event.put(GLIMMERFIN.get(), Glimmerfin.attributes().m_22265_());
            event.put(RIME_DRIFTER.get(), RimeDrifter.attributes().m_22265_());
            event.put(VENTCRAWLER.get(), Ventcrawler.attributes().m_22265_());
            event.put(TIDEWING.get(), Tidewing.attributes().m_22265_());
            event.put(HOLLOW_LURKER.get(), HollowLurker.attributes().m_22265_());
        }

        @SubscribeEvent
        public static void spawnPlacements(SpawnPlacementRegisterEvent event) {
            SpawnPlacements.Type water = SpawnPlacements.Type.IN_WATER;
            Heightmap.Types map = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
            SpawnPlacementRegisterEvent.Operation replace = SpawnPlacementRegisterEvent.Operation.REPLACE;
            event.register(GLIMMERFIN.get(), water, map, SpawnRules::glimmerfin, replace);
            event.register(RIME_DRIFTER.get(), water, map, SpawnRules::rimeDrifter, replace);
            event.register(VENTCRAWLER.get(), water, map, SpawnRules::ventcrawler, replace);
            event.register(TIDEWING.get(), water, map, SpawnRules::tidewing, replace);
            event.register(HOLLOW_LURKER.get(), water, map, SpawnRules::hollowLurker, replace);
        }

        /** Spawn eggs also go to vanilla's Spawn Eggs tab; everything else lives in the mod's own tab (SpaceTab). */
        @SubscribeEvent
        public static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
            ResourceKey<CreativeModeTab> tab = event.getTabKey();
            if (tab == CreativeModeTabs.f_256731_) {            // SPAWN_EGGS
                event.accept(GLIMMERFIN_EGG);
                event.accept(RIME_DRIFTER_EGG);
                event.accept(VENTCRAWLER_EGG);
                event.accept(TIDEWING_EGG);
                event.accept(HOLLOW_LURKER_EGG);
            }
        }
    }
}
