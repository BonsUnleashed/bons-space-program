package bons.spaceprogram.ships.space;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * One body in a star system (a Cosmic Horizons collision entry with collision true): where it is, how big (CH's
 * {@code scale} = edge of its cube = diameter of its sphere), how it is turned (yaw/pitch/roll in degrees, YXZ), and the
 * dimension a ship enters through it. Immutable; vectors are never handed out mutable.
 */
public final class Planet {
    private final ResourceKey<Level> dimension;
    private final String name;
    private final Vector3dc position;
    private final double size;
    private final Quaterniondc rotation;

    private Planet(ResourceKey<Level> dimension, String name, Vector3dc position, double size, Quaterniondc rotation) {
        this.dimension = dimension;
        this.name = name;
        this.position = position;
        this.size = size;
        this.rotation = rotation;
    }

    static Planet of(ResourceKey<Level> dimension, CompoundTag c) {
        Quaterniond rotation = new Quaterniond().rotationYXZ(Math.toRadians(c.m_128459_("yaw")), Math.toRadians(c.m_128459_("pitch")),
                Math.toRadians(c.m_128459_("roll")));
        return new Planet(dimension, c.m_128461_("object_name"), new Vector3d(c.m_128459_("x"), c.m_128459_("y"), c.m_128459_("z")),
                c.m_128459_("scale"), rotation);
    }

    public ResourceKey<Level> dimension() {
        return dimension;
    }

    public String name() {
        return name;
    }

    public Vector3dc position() {
        return position;
    }

    /** Cosmic Horizons' scale: the cube's edge, the sphere's diameter. */
    public double size() {
        return size;
    }

    public double radius() {
        return size / 2.0;
    }

    public Quaterniondc rotation() {
        return rotation;
    }

    /** Distance from (x, y, z) to the surface (0 inside), round or as Starlance's cube. */
    public double surfaceDistance(double x, double y, double z, boolean sphere) {
        double dx = x - position.x();
        double dy = y - position.y();
        double dz = z - position.z();
        if (sphere) {
            return Math.max(Math.sqrt(dx * dx + dy * dy + dz * dz) - size / 2.0, 0.0);
        }
        Vector3d local = rotation.transformInverse(new Vector3d(dx, dy, dz));
        double far = Math.max(Math.abs(local.x), Math.max(Math.abs(local.y), Math.abs(local.z)));
        return Math.max(far - size / 2.0, 0.0);
    }

    /**
     * The cube face a ship at (x, y, z) approaches (the planet's local axis with the largest offset; ties go to Y, then X,
     * as in Starlance). The face decides how the ship is turned on arrival so that face's side is up.
     */
    public Direction approachFace(double x, double y, double z) {
        Vector3d local = rotation.transformInverse(new Vector3d(x - position.x(), y - position.y(), z - position.z()));
        double ax = Math.abs(local.x);
        double ay = Math.abs(local.y);
        double az = Math.abs(local.z);
        Direction dir = local.y < 0.0 ? Direction.DOWN : Direction.UP;
        double far = ay;
        if (ax > far) {
            far = ax;
            dir = local.x < 0.0 ? Direction.WEST : Direction.EAST;
        }
        if (az > far) {
            dir = local.z < 0.0 ? Direction.NORTH : Direction.SOUTH;
        }
        return dir;
    }

    @Override
    public String toString() {
        return name + " -> " + dimension.m_135782_() + " at " + position + " size " + size;
    }
}
