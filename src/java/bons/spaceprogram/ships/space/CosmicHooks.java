package bons.spaceprogram.ships.space;

import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.helm.HelmSeat;
import bons.spaceprogram.ships.item.MagnetBootItem;
import java.util.Iterator;
import net.lointain.cosmos.entity.RocketSeatEntity;
import net.lointain.cosmos.item.NickelSuitItem;
import net.lointain.cosmos.item.SteelSuitItem;
import net.lointain.cosmos.item.TitaniumSuitItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3i;
import org.joml.primitives.AABBd;
import org.valkyrienskies.core.api.ships.LoadedServerShip;
import org.valkyrienskies.core.api.ships.ServerShip;
import org.valkyrienskies.core.internal.world.VsiServerShipWorld;
import org.valkyrienskies.mod.common.VSGameUtilsKt;
import org.valkyrienskies.mod.common.ValkyrienSkiesMod;
import org.valkyrienskies.mod.common.util.IEntityDraggingInformationProvider;

/** Bodies of the Cosmic Horizons hooks (the mixins stay thin). Only loaded when Cosmic Horizons is installed. */
public final class CosmicHooks {
    private static final EquipmentSlot[] SUIT_SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private CosmicHooks() {
    }

    /**
     * Cosmic Horizons' "wearing a space suit" check, which drives its zero-gravity suit thrust: only in its "space" worlds,
     * never while sitting in its rocket seat or at a helm (2.10.0), and every armour slot must hold a Cosmic Horizons steel, titanium or nickel
     * suit piece, magnetic boots counting as suit boots (Starlance's rule; Bons Space Life Support adds Ad Astra's suits
     * ahead of this hook).
     */
    public static boolean suitWorn(LevelAccessor world, Entity entity) {
        if (!(entity instanceof LivingEntity living) || !(world instanceof Level level)) {
            return false;
        }
        if (!SpaceWorlds.of(level).isSpace() || living.m_20202_() instanceof RocketSeatEntity || living.m_20202_() instanceof HelmSeat) {
            return false;
        }
        for (EquipmentSlot slot : SUIT_SLOTS) {
            ItemStack stack = living.m_6844_(slot);
            if (stack.m_41619_() || !isSuitPiece(stack.m_41720_())) {
                return false;
            }
        }
        return true;
    }

    private static boolean isSuitPiece(Item item) {
        return item instanceof SteelSuitItem || item instanceof TitaniumSuitItem || item instanceof NickelSuitItem || item instanceof MagnetBootItem;
    }

    /**
     * Cosmic Horizons' platform key (N) put the held block 3 below the player, for free, anywhere. With
     * enable_place_ship_platform the held block is instead placed (and used up, as a normal placement) as a new one-block
     * Valkyrien Skies ship just in front of the player's eyes, unless a ship is already there. Returns whether Cosmic
     * Horizons' own placement must be skipped. At a helm the key does nothing: there N opens the navigator (2.10.0).
     */
    public static boolean platformKey(LevelAccessor world, Entity entity) {
        if (!(world instanceof ServerLevel level)) {
            return true;
        }
        if (entity != null && entity.m_20202_() instanceof HelmSeat) {
            return true;
        }
        if (!ShipsConfig.on(ShipsConfig.PLACE_SHIP_PLATFORM)) {
            return ShipsConfig.on(ShipsConfig.EMPTY_SPACE_CHUNKS);
        }
        if (!(entity instanceof Player player)) {
            return true;
        }
        ItemStack held = player.m_21205_();
        if (!(held.m_41720_() instanceof BlockItem)) {
            return true;
        }
        VsiServerShipWorld ships = VSGameUtilsKt.getShipObjectWorld(level);
        String dim = VSGameUtilsKt.getDimensionId(level);
        Vec3 look = entity.m_20252_(0.0F);
        Vec3 target = entity.m_20299_(0.0F).m_82549_(look.m_82490_(entity.m_6095_().m_20678_() + 1.2));
        Iterator<LoadedServerShip> near = ships.getLoadedShips().getIntersecting(
                new AABBd(target.f_82479_ - 1.5, target.f_82480_ - 1.5, target.f_82481_ - 1.5, target.f_82479_ + 1.5, target.f_82480_ + 1.5,
                        target.f_82481_ + 1.5), dim).iterator();
        if (near.hasNext()) {
            return true;
        }
        ServerShip ship = ships.createNewShipAtBlock(new Vector3i((int) target.f_82479_, (int) target.f_82480_, (int) target.f_82481_), false, 1.0, dim);
        Vector3i centre = ship.getChunkClaim().getCenterBlockCoordinates(VSGameUtilsKt.getYRange(level), new Vector3i());
        ship.setSlug(player.m_36316_().getName() + "-" + ship.getId());
        // UseOnContext's full constructor is protected (Forge makes it public at run time); an anonymous subclass reaches it
        UseOnContext use = new UseOnContext(level, player, InteractionHand.MAIN_HAND, held,
                BlockHitResult.m_82426_(target, Direction.m_122366_(look.f_82479_, look.f_82480_, look.f_82481_).m_122424_(),
                        new BlockPos(centre.x, centre.y, centre.z))) {
        };
        InteractionResult result = held.m_41661_(use);
        if (!result.m_19077_()) {
            ships.deleteShip(ship);
            return true;
        }
        player.m_6674_(InteractionHand.MAIN_HAND);
        ships.teleportShip(ship, ValkyrienSkiesMod.getVsCore().newShipTeleportData(new Vector3d(target.f_82479_, target.f_82480_, target.f_82481_),
                new Quaterniond(), new Vector3d(), new Vector3d(), dim, 1.0, ship.getTransform().getPositionInShip()));
        return true;
    }

    /** Cosmic Horizons' planet-collision check for players and rockets: skipped for anything riding in a ship's shipyard. */
    public static boolean riderInShipyard(LevelAccessor world, Entity entity) {
        return entity != null && world instanceof Level level && VSGameUtilsKt.isBlockInShipyard(level, entity.m_20201_().m_20183_());
    }

    /**
     * A right-click among Valkyrien Skies ships (CosmicShipSpawnMixin's guard): the clicked position or what the entity
     * rides is in a shipyard, or the entity sits on a ship or stands on one (Valkyrien Skies' own "dragged by a ship" state).
     */
    public static boolean shipContext(LevelAccessor world, double x, double y, double z, Entity entity) {
        if (!(world instanceof Level level)) {
            return false;
        }
        if (VSGameUtilsKt.isBlockInShipyard(level, x, y, z)) {
            return true;
        }
        if (entity == null) {
            return false;
        }
        if (VSGameUtilsKt.isBlockInShipyard(level, entity.m_20201_().m_20183_()) || VSGameUtilsKt.getShipMountedTo(entity) != null) {
            return true;
        }
        return entity instanceof IEntityDraggingInformationProvider p && p.getDraggingInformation().isEntityBeingDraggedByAShip();
    }
}
