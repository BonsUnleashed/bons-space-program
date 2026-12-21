package bons.spaceprogram.logistics.advancement;

import bons.spaceprogram.logistics.SpaceConfig;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.advancements.critereon.AbstractCriterionTriggerInstance;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.DeserializationContext;
import net.minecraft.advancements.critereon.SerializationContext;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * One trigger class for the Space Program tab's own criteria. Conditions are plain string fields next to "player"
 * ({"direction": "to_planet", "dimension": "cosmos:earth_moon"}); a criterion matches when every field it names
 * equals what the event reported.
 */
public final class SpaceTrigger extends SimpleCriterionTrigger<SpaceTrigger.Instance> {
    private final ResourceLocation id;

    public SpaceTrigger(ResourceLocation id) {
        this.id = id;
    }

    @Override
    public ResourceLocation m_7295_() {
        return id;
    }

    @Override
    protected Instance m_7214_(JsonObject json, ContextAwarePredicate player, DeserializationContext context) {
        Map<String, String> conditions = new HashMap<>();
        for (Map.Entry<String, JsonElement> e : json.entrySet()) {
            if (!"player".equals(e.getKey()) && e.getValue().isJsonPrimitive()) {
                conditions.put(e.getKey(), e.getValue().getAsString());
            }
        }
        return new Instance(id, player, Map.copyOf(conditions));
    }

    public void fire(ServerPlayer player, Map<String, String> facts) {
        if (SpaceConfig.triggers()) {
            this.m_66234_(player, instance -> instance.matches(facts));
        }
    }

    public static final class Instance extends AbstractCriterionTriggerInstance {
        private final Map<String, String> conditions;

        Instance(ResourceLocation id, ContextAwarePredicate player, Map<String, String> conditions) {
            super(id, player);
            this.conditions = conditions;
        }

        boolean matches(Map<String, String> facts) {
            for (Map.Entry<String, String> c : conditions.entrySet()) {
                if (!c.getValue().equals(facts.get(c.getKey()))) {
                    return false;
                }
            }
            return true;
        }

        @Override
        public JsonObject m_7683_(SerializationContext context) {
            JsonObject json = super.m_7683_(context);
            conditions.forEach(json::addProperty);
            return json;
        }
    }
}
