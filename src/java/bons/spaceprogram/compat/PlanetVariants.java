package bons.spaceprogram.compat;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.registries.ForgeRegistries;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Sweep item L13: per-planet variants of Ad Astra mobs, as a small table (VARIANTS). Stats are permanent attribute
 * modifiers with fixed UUIDs, applied when the mob joins a level (EntityJoinLevelEvent reaches natural, spawner, bred
 * and structure-template mobs and every reload; Forge's FinalizeSpawn event misses structure mobs). Permanent
 * modifiers are saved with the mob, so its raised maximum is restored before its health is read at load. A mob outside
 * its variant's dimension (or with planet_mob_variants off) loses them on its next join. "Ignite" sets what the mob hits
 * in melee (a landed hit: damage left after a shield) on fire.
 */
public final class PlanetVariants {
    private record Stat(Attribute attribute, UUID id, String name, double amount, AttributeModifier.Operation operation) {
    }

    private record Variant(String entity, String dimension, List<Stat> stats, int igniteSeconds) {
    }

    private static final List<Variant> VARIANTS = List.of(
            // Pluto (-230 C, 6 % gravity): tougher glacian rams
            new Variant("ad_astra:glacian_ram", "cosmos:plutowastelands", List.of(
                    stat(Attributes.f_22276_, "pluto_glacian_ram_health", 0.5, AttributeModifier.Operation.MULTIPLY_BASE),
                    stat(Attributes.f_22284_, "pluto_glacian_ram_armor", 2.0, AttributeModifier.Operation.ADDITION)), 0),
            // Venus (464 C): moglers set what they hit alight for 3 seconds
            new Variant("ad_astra:mogler", "cosmos:venuslands", List.of(), 3),
            new Variant("bons_space_program:fumarole_boar", "cosmos:venuslands", List.of(), 3));

    private static final Logger LOG = LogManager.getLogger("Bons Space Program");
    private static volatile Map<EntityType<?>, List<Variant>> byType;

    private PlanetVariants() {
    }

    private static Stat stat(Attribute attribute, String key, double amount, AttributeModifier.Operation operation) {
        return new Stat(attribute, UUID.nameUUIDFromBytes(("bons_space_program:" + key).getBytes(StandardCharsets.UTF_8)),
                "bons_space_program " + key, amount, operation);
    }

    /** By entity type, built at first use (registries are frozen once entities exist). */
    private static Map<EntityType<?>, List<Variant>> byType() {
        Map<EntityType<?>, List<Variant>> map = byType;
        if (map == null) {
            map = new HashMap<>();
            for (Variant v : VARIANTS) {
                EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(new ResourceLocation(v.entity()));
                if (type != null && v.entity().equals(String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(type)))) {
                    map.computeIfAbsent(type, t -> new ArrayList<>()).add(v);
                }
            }
            byType = map;
        }
        return map;
    }

    /**
     * EntityJoinLevelEvent (server). When a modifier is added or removed, health keeps its share of the maximum: a fresh
     * mob (natural, bred, spawner, or placed by world generation, which joins as "loaded from disk") is at full health
     * either way, and a wounded one stays as wounded as it was.
     */
    static void onJoin(LivingEntity living, ServerLevel level) {
        List<Variant> variants = byType().get(living.m_6095_());
        if (variants == null) {
            return;
        }
        String dimension = level.m_46472_().m_135782_().toString();
        boolean on = CompatConfig.planetMobVariants();
        float maxBefore = living.m_21233_();
        boolean changed = false;
        for (Variant v : variants) {
            boolean here = on && v.dimension().equals(dimension);
            for (Stat s : v.stats()) {
                AttributeInstance attribute = living.m_21051_(s.attribute());
                if (attribute == null) {
                    continue;
                }
                boolean has = attribute.m_22111_(s.id()) != null;
                if (here && !has) {
                    attribute.m_22125_(new AttributeModifier(s.id(), s.name(), s.amount(), s.operation()));
                    changed = true;
                } else if (!here && has) {
                    attribute.m_22127_(s.id());
                    changed = true;
                }
            }
        }
        float maxAfter = living.m_21233_();
        if (changed && maxBefore > 0.0F && maxAfter != maxBefore) {
            living.m_21153_(living.m_21223_() * maxAfter / maxBefore);
        }
        if (changed) {
            LOG.debug("Bons Space Program [compat]: planet variant stats changed for {} in {}: max health {} -> {}", EntityType.m_20613_(living.m_6095_()),
                    dimension, maxBefore, maxAfter);
        }
    }

    /** LivingHurtEvent, lowest priority, not cancelled: a variant's melee hit landed. */
    static void onHurt(LivingHurtEvent event) {
        if (event.getAmount() <= 0.0F || !CompatConfig.planetMobVariants()) {
            return;
        }
        DamageSource source = event.getSource();
        Entity attacker = source.m_7639_();
        if (attacker == null || attacker != source.m_7640_() || !source.m_276093_(DamageTypes.f_268566_)) {
            return;
        }
        List<Variant> variants = byType().get(attacker.m_6095_());
        if (variants == null) {
            return;
        }
        String dimension = attacker.m_9236_().m_46472_().m_135782_().toString();
        for (Variant v : variants) {
            if (v.igniteSeconds() > 0 && v.dimension().equals(dimension)) {
                event.getEntity().m_20254_(v.igniteSeconds());
                return;
            }
        }
    }
}
