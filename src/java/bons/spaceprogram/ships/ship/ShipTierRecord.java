package bons.spaceprogram.ships.ship;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * The rocket tier blocks on a ship (position -> tier); tier = the highest, at least 1. Stored with the ship under
 * {@link #KEY} (field name as Starlance's).
 */
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.NONE, isGetterVisibility = JsonAutoDetect.Visibility.NONE,
        getterVisibility = JsonAutoDetect.Visibility.NONE, setterVisibility = JsonAutoDetect.Visibility.NONE)
@JsonIgnoreProperties(ignoreUnknown = true)
public final class ShipTierRecord {
    public static final String KEY = "bons_space_program:ship_tier";

    @JsonProperty("tierMods")
    private final Map<Long, Integer> tierMods = new HashMap<>();

    public static ShipTierRecord get(LoadedServerShip ship) {
        return ship.getOrPutAttachment(ShipTierRecord.class, ShipTierRecord::new);
    }

    public synchronized void put(BlockPos pos, int tier) {
        tierMods.put(pos.m_121878_(), tier);
    }

    public synchronized void remove(BlockPos pos) {
        tierMods.remove(pos.m_121878_());
    }

    public synchronized int highestTier() {
        int best = 1;
        for (int t : tierMods.values()) {
            best = Math.max(best, t);
        }
        return best;
    }
}
