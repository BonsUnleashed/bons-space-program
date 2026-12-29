package bons.spaceprogram.ships.space;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonGetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.valkyrienskies.core.api.ships.LoadedServerShip;

/**
 * Per-ship travel state, a persistent Valkyrien Skies attachment stored under {@link #KEY} (field names as Starlance's):
 * launchPositions = the chunk each planet was last left from (HISTORY landing comes back there), launching = just left a
 * planet (it is not caught by that planet again until it is 128 blocks clear or touches it), landing = just arrived from
 * space (it is not sent back up while it stays below atmosphere + 128).
 *
 * <p>Differences from Starlance: {@code teleporting} is never left set (Starlance set it before deciding and kept it when
 * a landing waited for the menu, after which that ship could never land; the flag is saved with the ship), and the
 * velocity a frozen ship had is saved too (Starlance kept it in memory only, so a frozen ship after a restart crashed
 * the jump with a null velocity).
 */
@JsonAutoDetect(fieldVisibility = JsonAutoDetect.Visibility.NONE, isGetterVisibility = JsonAutoDetect.Visibility.NONE,
        getterVisibility = JsonAutoDetect.Visibility.NONE, setterVisibility = JsonAutoDetect.Visibility.NONE)
@JsonIgnoreProperties(ignoreUnknown = true)
public final class LandingRecord {
    public static final String KEY = "bons_space_program:landing";

    @JsonProperty
    public boolean launching = false;
    @JsonProperty
    public boolean landing = false;
    @JsonProperty
    public boolean teleporting = false;
    @JsonProperty
    public boolean frozen = false;
    // written only while a ship is frozen for its landing menu, so a record is otherwise exactly Starlance's JSON
    @JsonProperty("frozenVelocity")
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    private double[] frozenVelocity;
    @JsonProperty("frozenOmega")
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    private double[] frozenOmega;
    /** The player choosing a landing spot in PLAYER_MENU mode (not saved). */
    public transient ServerPlayer commander;
    /** 2.1.1 (SHIPS-03): the landing menu was opened for this commander (not saved). */
    public transient boolean menuShown;
    /**
     * 2.1.1 (SHIPS-03): the commander closed the landing menu: no landing and no menu until the ship has been out of
     * capture range once (not saved; Starlance and 2.1.0 reopened the menu every tick, so Esc did nothing).
     */
    public transient boolean declined;
    /**
     * 2.4.0 (JOURNEY): held where it arrived after a jump until its crew's clients have it (ArrivalHold); the motion it
     * arrives with is kept in frozenVelocity / frozenOmega. Saved (written only while true), so a ship stopped by a
     * server stop during the hold is let go when it loads again instead of staying static for good.
     */
    @JsonProperty("settling")
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    private Boolean settling;
    /**
     * 2.5.1 (space sweep 4): the players aboard a held ship (UUIDs), saved with it, so after a server stop during the hold
     * the ship waits for them again instead of moving on before anyone is back (ArrivalHold.sweepOrphans).
     */
    @JsonProperty("settlingCrew")
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    private String[] settlingCrew;
    /**
     * 2.4.0 (JOURNEY): a descent already decided (its spot picked or remembered) that waits at the edge of the atmosphere
     * while the landing site loads (LandingPrep). The landing menu hands a pick over only once, so the ship keeps it here.
     * Not saved: after a restart the landing is decided again.
     */
    public transient Pending pending;
    /** 2.4.0: frozen beside the ship with this id, whose descent waits for its landing site; goes down with it (not saved). */
    public transient long waitingWith;
    private final Map<ResourceKey<Level>, ChunkPos> launchPositions = new HashMap<>();

    /** A decided descent: into {@code dimension}, the leader's origin to {@code pos}, the group turned by {@code turn}. */
    public record Pending(ResourceKey<Level> dimension, org.joml.Vector3d pos, org.joml.Quaterniond turn, String how, long since) {
    }

    public static LandingRecord get(LoadedServerShip ship) {
        return ship.getOrPutAttachment(LandingRecord.class, LandingRecord::new);
    }

    /** The record if the ship has one, without creating it. */
    public static LandingRecord peek(LoadedServerShip ship) {
        return ship.getAttachment(LandingRecord.class);
    }

    @JsonGetter("launchPositions")
    private Map<String, Long> launchPositionsJson() {
        Map<String, Long> out = new HashMap<>(launchPositions.size());
        launchPositions.forEach((dim, pos) -> out.put(dim.m_135782_().toString(), pos.m_45588_()));
        return out;
    }

    @JsonSetter("launchPositions")
    private void launchPositionsJson(Map<String, Long> in) {
        launchPositions.clear();
        if (in == null) {
            return;
        }
        in.forEach((dim, pos) -> {
            ResourceLocation rl = ResourceLocation.m_135820_(dim);
            if (rl != null && pos != null) {
                launchPositions.put(ResourceKey.m_135785_(Registries.f_256858_, rl), new ChunkPos(pos));
            }
        });
    }

    public ChunkPos launchPosition(ResourceKey<Level> dimension) {
        return guided && dimension.equals(aimWorld) ? aimChunk : launchPositions.get(dimension);
    }

    public Map<ResourceKey<Level>, ChunkPos> launchPositions() {
        return Map.copyOf(launchPositions);
    }

    /**
     * 2.10.0 (the Navigator): this ship is being taken down by its helm, so it lands where the record says and no landing
     * menu opens (not saved).
     */
    public transient boolean guided;
    private transient ResourceKey<Level> aimWorld;
    private transient ChunkPos aimChunk;

    /**
     * 2.10.0 (the Navigator): the next descent into {@code planet} arrives above {@code chunk} while the helm guides it. Where
     * the ship last left that planet stays on record for a landing by hand.
     */
    public void comeDownAt(ResourceKey<Level> planet, ChunkPos chunk) {
        aimWorld = planet;
        aimChunk = chunk;
    }

    /** The order that guided the ship is over. */
    public void letGo() {
        guided = false;
        aimWorld = null;
        aimChunk = null;
    }

    /** The ship has just left {@code planet} from {@code chunk}. */
    public void launched(ResourceKey<Level> planet, ChunkPos chunk) {
        clearJump();
        landing = false;
        launching = true;
        launchPositions.put(planet, chunk);
    }

    /** The ship has just come down onto a planet. */
    public void landed() {
        clearJump();
        launching = false;
        landing = true;
    }

    /**
     * The ship has just jumped through Cosmic Horizons' planet selector (2.1.0). As after a launch, the planet beside its
     * arrival point (Cosmic Horizons' travel points lie about 100 blocks off a planet's surface) catches it only once it
     * has been more than 128 blocks clear or touches the planet, so the pilot decides when to land.
     */
    public void jumpedAcross() {
        clearJump();
        landing = false;
        launching = true;
    }

    private void clearJump() {
        frozen = false;
        teleporting = false;
        frozenVelocity = null;
        frozenOmega = null;
        pending = null;
        waitingWith = 0L;
        letGo();
    }

    /** Hold the ship still while its commander picks a landing spot; its motion is kept for the jump. */
    public void freeze(LoadedServerShip ship) {
        if (!frozen) {
            Vector3dc v = ship.getVelocity();
            Vector3dc w = ship.getAngularVelocity();
            frozenVelocity = new double[] {v.x(), v.y(), v.z()};
            frozenOmega = new double[] {w.x(), w.y(), w.z()};
        }
        frozen = true;
        ship.setStatic(true);
    }

    /** Release a frozen ship without a jump (its commander left or the ship drifted away). */
    public void unfreeze(LoadedServerShip ship) {
        if (frozen) {
            ship.setStatic(false);
        }
        clearJump();
    }

    /**
     * 2.4.0: held after a jump (ArrivalHold); {@code velocity} / {@code omega} = the motion it arrives with. 2.5.1: and the
     * players aboard.
     */
    public void settle(Vector3dc velocity, Vector3dc omega, java.util.Collection<java.util.UUID> crew) {
        settling = Boolean.TRUE;
        frozenVelocity = new double[] {velocity.x(), velocity.y(), velocity.z()};
        frozenOmega = new double[] {omega.x(), omega.y(), omega.z()};
        settlingCrew = crew.stream().map(java.util.UUID::toString).toArray(String[]::new);
    }

    public boolean settling() {
        return Boolean.TRUE.equals(settling);
    }

    /** 2.5.1: the players aboard when the hold began (empty for a hold saved by 2.4.x). */
    public java.util.Set<java.util.UUID> settlingCrew() {
        java.util.Set<java.util.UUID> out = new java.util.HashSet<>();
        if (settlingCrew != null) {
            for (String s : settlingCrew) {
                try {
                    out.add(java.util.UUID.fromString(s));
                } catch (IllegalArgumentException ignored) {
                    // not a player id: ignored
                }
            }
        }
        return out;
    }

    /** The hold is over (the caller gives the ship its motion back). */
    public void settled() {
        settling = null;
        frozenVelocity = null;
        frozenOmega = null;
        settlingCrew = null;
    }

    public Vector3dc frozenVelocity() {
        return frozenVelocity == null ? new Vector3d() : new Vector3d(frozenVelocity[0], frozenVelocity[1], frozenVelocity[2]);
    }

    public Vector3dc frozenOmega() {
        return frozenOmega == null ? new Vector3d() : new Vector3d(frozenOmega[0], frozenOmega[1], frozenOmega[2]);
    }
}
