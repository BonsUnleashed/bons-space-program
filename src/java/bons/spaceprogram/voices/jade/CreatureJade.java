package bons.spaceprogram.voices.jade;

import bons.spaceprogram.europa.Glimmerfin;
import bons.spaceprogram.europa.HollowLurker;
import bons.spaceprogram.europa.RimeDrifter;
import bons.spaceprogram.europa.Tidewing;
import bons.spaceprogram.europa.Ventcrawler;
import bons.spaceprogram.thirdkind.Bellback;
import bons.spaceprogram.thirdkind.CreatureEntity;
import bons.spaceprogram.thirdkind.Species;
import bons.spaceprogram.thirdkind.Thornback;
import bons.spaceprogram.thirdkind.Veilwing;
import bons.spaceprogram.thirdkind.XenoMod;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import snownee.jade.api.EntityAccessor;
import snownee.jade.api.IEntityComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/**
 * X5 "Tooltip lines for animals" (2.6.18, space sweep 7 lane voices). Looking at a wild Cradleback, Jade reads:
 * "Wild. Cargo carrier, 27 slots." / "Tamed with Pelagic Culture, 1 in 8." From what the entities already carry: the
 * synced wild flag, tame state, mode and culture reserve, the species' role, slots, culture and tier (the 1 in 3 / 5 / 8
 * roll of WildLife.interact). Every species of ours: the 24 of the menagerie, the Thornback, Bellback and Veilwing,
 * Europa's five. Client lines; one small server part (only with Jade on the server too) sends three numbers from the
 * creature's own save data when they exist: the trust count of lane companions (Q13 b, NBT "XenoTrust" = feeds given;
 * the line then reads "Tamed with Pelagic Culture, 5 feeds."), the elder scale and the colony size of lane herds. No
 * reflection and no compile dependency on those lanes: a key that is absent changes nothing.
 *
 * <p>Found by Jade's @WailaPlugin scan, so this class loads only with Jade (as ships' JadeSupport and logistics'
 * ScoopJade); no other class names it. Toggle: Jade's plugin settings, "Creatures: wild or tame, role, how to tame".
 */
@WailaPlugin
public final class CreatureJade implements IWailaPlugin {
    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerEntityDataProvider(Lines.INSTANCE, CreatureEntity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        List<Class<? extends Entity>> types = List.of(CreatureEntity.class, Thornback.class, Bellback.class, Veilwing.class,
                Glimmerfin.class, RimeDrifter.class, Tidewing.class, Ventcrawler.class, HollowLurker.class);
        for (Class<? extends Entity> type : types) {
            registration.registerEntityComponent(Lines.INSTANCE, type);
        }
    }

    enum Lines implements IEntityComponentProvider, IServerDataProvider<EntityAccessor> {
        INSTANCE;

        private static final ResourceLocation UID = new ResourceLocation("bons_space_program", "creature_lines");
        private static final String K = "bons_space_program.jade.";
        /** Keys of the creature's own save data (CreatureEntity.addAdditionalSaveData) the server passes on: lane
         *  companions' feeds given toward taming, lane herds' elder scale and colony size. */
        static final String TRUST = "XenoTrust", SCALE = "XenoScale", COLONY = "XenoColony";
        private static final String DATA = "BspCreature";
        private static final int ANY_NUMBER = 99;   // Tag.TAG_ANY_NUMERIC
        private static final TagKey<Item> BELLBACK_TREAT = tag("mount/bellback_treat"), VEILWING_TAME = tag("mount/veilwing_tame");

        @Override
        public void appendServerData(CompoundTag data, EntityAccessor accessor) {
            if (!(accessor.getEntity() instanceof CreatureEntity c)) {
                return;
            }
            CompoundTag saved = new CompoundTag();
            c.m_7380_(saved);                                        // addAdditionalSaveData: writes into the new tag only
            CompoundTag out = new CompoundTag();
            if (saved.m_128425_(TRUST, ANY_NUMBER)) out.m_128405_(TRUST, saved.m_128451_(TRUST));
            if (saved.m_128425_(SCALE, ANY_NUMBER)) out.m_128350_(SCALE, saved.m_128457_(SCALE));
            if (saved.m_128425_(COLONY, ANY_NUMBER)) out.m_128405_(COLONY, saved.m_128451_(COLONY));
            if (!out.m_128456_()) data.m_128365_(DATA, out);
        }

        @Override
        public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
            Entity e = accessor.getEntity();
            CompoundTag server = accessor.getServerData().m_128469_(DATA);
            if (e instanceof CreatureEntity c) creature(tooltip, c, server);
            else if (e instanceof Thornback t) mount(tooltip, t.m_30614_(), "thornback", null, null);              // isTamed
            else if (e instanceof Bellback b) mount(tooltip, b.m_21824_(), "bellback", BELLBACK_TREAT, "minecraft:kelp");
            else if (e instanceof Veilwing v) mount(tooltip, v.m_21824_(), "veilwing", VEILWING_TAME, "minecraft:rabbit_foot");
            else if (e instanceof HollowLurker) line(tooltip, "creature.hostile", ChatFormatting.RED, "native.hollow_lurker");
            else if (e instanceof Glimmerfin) line(tooltip, "creature.wild", ChatFormatting.GOLD, "native.glimmerfin");
            else if (e instanceof RimeDrifter) line(tooltip, "creature.wild", ChatFormatting.GOLD, "native.rime_drifter");
            else if (e instanceof Tidewing) line(tooltip, "creature.wild", ChatFormatting.GOLD, "native.tidewing");
            else if (e instanceof Ventcrawler) line(tooltip, "creature.wild", ChatFormatting.GOLD, "native.ventcrawler");
        }

        /** "Wild. Cargo carrier, 27 slots." / "Tamed with Pelagic Culture, 1 in 8." (or "..., 5 feeds." with the trust
         *  count); tame: "Tame. Cargo carrier, 27 slots." / "Following, Culture reserve: 9 / 12" (the existing status
         *  line message.bons_space_program.status). */
        private static void creature(ITooltip tooltip, CreatureEntity c, CompoundTag server) {
            Species s = c.species;
            if (s == null) return;
            MutableComponent state;
            if (c.m_21824_()) state = tr("creature.tame").m_130940_(ChatFormatting.GREEN);                    // isTame
            else if (!c.isWild()) state = null;            // neither: a growth-vat display or a fixture copy, role only
            else if (server.m_128451_(COLONY) > 1) state = Component.m_237110_(K + "creature.colony", new Object[] {server.m_128451_(COLONY)}).m_130940_(ChatFormatting.GOLD);
            else if (server.m_128457_(SCALE) > 1.01F) state = tr("creature.elder").m_130940_(ChatFormatting.GOLD);
            else state = tr("creature.wild").m_130940_(ChatFormatting.GOLD);
            MutableComponent role = role(s);
            tooltip.add(state == null ? role : Component.m_237119_().m_7220_(state).m_130946_(" ").m_7220_(role));
            if (c.m_21824_()) {
                tooltip.add(Component.m_237110_("message.bons_space_program.status", new Object[] {
                        Component.m_237115_("message.bons_space_program.mode." + c.mode()), c.fuel()}).m_130940_(ChatFormatting.GRAY));
                return;
            }
            if (!c.isWild()) return;
            Component culture = culture(s);
            int needed = s.tier == 1 ? 3 : s.tier == 2 ? 5 : 8;                // WildLife.interact's odds by tier
            if (bons.spaceprogram.voices.Voices.tamingCount || server.m_128425_(TRUST, ANY_NUMBER)) {
                int left = Math.max(1, needed - server.m_128451_(TRUST));
                tooltip.add(left == 1 ? Component.m_237110_(K + "creature.feed", new Object[] {culture})
                        : Component.m_237110_(K + "creature.feeds", new Object[] {culture, left}));
            } else {
                tooltip.add(Component.m_237110_(K + "creature.roll", new Object[] {culture, needed}));
            }
        }

        private static MutableComponent role(Species s) {
            if (s.role == Species.Role.CARGO) return Component.m_237110_(K + "role.cargo", new Object[] {s.slots});
            String key = switch (s.role) {
                case MOUNT -> s.locomotion == Species.Locomotion.FLIGHT ? "flying_mount"
                        : s == Species.RIFT_HOPPER || s == Species.THOLIN_KITE ? "leaping_mount" : "mount";
                default -> s.role.name().toLowerCase(java.util.Locale.ROOT);
            };
            return tr("role." + key);
        }

        private static Component culture(Species s) {
            var item = XenoMod.CONTENT.get(s.culture + "_culture");
            return item != null && item.isPresent() ? item.get().m_41466_() : Component.m_237113_(s.culture);   // getDescription
        }

        /** The three mounts: "Wild. Sea mount: saddle, chest and armour." / "Tamed with Kelp, 1 in 3." */
        private static void mount(ITooltip tooltip, boolean tame, String id, TagKey<Item> food, String fallback) {
            MutableComponent state = tr(tame ? "creature.tame" : "creature.wild").m_130940_(tame ? ChatFormatting.GREEN : ChatFormatting.GOLD);
            tooltip.add(Component.m_237119_().m_7220_(state).m_130946_(" ").m_7220_(tr("mount." + id)));
            if (tame) return;
            tooltip.add(food == null ? tr("mount." + id + ".tame")
                    : Component.m_237110_(K + "mount." + id + ".tame", new Object[] {itemName(food, fallback)}));
        }

        /** Europa's natives (none can be tamed): "Wild. Schools under the ice; a water bucket catches one." */
        private static void line(ITooltip tooltip, String state, ChatFormatting colour, String text) {
            tooltip.add(Component.m_237119_().m_7220_(tr(state).m_130940_(colour)).m_130946_(" ").m_7220_(tr(text)));
        }

        /** The first item of the tag (the data pack may change it), else the item it held in 2.6.17. */
        private static Component itemName(TagKey<Item> tag, String fallback) {
            Optional<HolderSet.Named<Item>> set = BuiltInRegistries.f_257033_.m_203431_(tag);   // ITEM.getTag
            if (set.isPresent() && set.get().m_203632_() > 0) return set.get().m_203662_(0).m_203334_().m_41466_();
            return BuiltInRegistries.f_257033_.m_7745_(new ResourceLocation(fallback)).m_41466_();
        }

        private static TagKey<Item> tag(String path) {
            return TagKey.m_203882_(Registries.f_256913_, new ResourceLocation("bons_space_program", path));
        }

        private static MutableComponent tr(String key) {
            return Component.m_237115_(K + key);
        }

        @Override
        public ResourceLocation getUid() {
            return UID;
        }
    }
}
