package bons.spaceprogram.wonders;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

/**
 * A wonder (2.11.0): one large hand-designed place, up to 240 x 288 x 240 blocks, turned a random quarter turn and laid on
 * the chunk grid. Everything it needs before its blocks are read (size, tiles, how it is seated, its air and gravity, what
 * a visitor sees and hears) is in its structure file; the blocks are a {@link WonderModel}. At most 15 x 15 chunks, so every
 * piece stays within the 8 chunks around the start chunk that structure references reach.
 */
public final class WonderStructure extends Structure {
    /** size: x, y, z of the unrotated model. tiles: [x, z, y0, y1, 1 when it stands on the ground]. */
    public record Shape(List<Integer> size, int ground, List<List<Integer>> tiles) {
        static final Codec<Shape> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.listOf().fieldOf("size").forGetter(Shape::size),
                Codec.INT.optionalFieldOf("ground", 0).forGetter(Shape::ground),
                Codec.INT.listOf().listOf().fieldOf("tiles").forGetter(Shape::tiles)).apply(i, Shape::new));
    }

    /**
     * How the wonder finds its place. "space": afloat in a star system, planned by WonderEcho. "sky": afloat at a drawn
     * height. "ground": on the flattest spot its start chunk can reach. "ice": hung from the underside of an ice shell.
     */
    public record Seat(String mode, int yMin, int yMax, int maxRelief, int clearBelow) {
        static final Codec<Seat> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("mode").forGetter(Seat::mode),
                Codec.INT.optionalFieldOf("y_min", 0).forGetter(Seat::yMin),
                Codec.INT.optionalFieldOf("y_max", 0).forGetter(Seat::yMax),
                Codec.INT.optionalFieldOf("max_relief", 14).forGetter(Seat::maxRelief),
                Codec.INT.optionalFieldOf("clear_below", 0).forGetter(Seat::clearBelow)).apply(i, Seat::new));
    }

    /** A box of the model (inclusive cells: x0, y0, z0, x1, y1, z1) with breathable air and, if given, its own gravity. */
    public record Zone(List<Integer> box, boolean air, Optional<Float> gravity) {
        static final Codec<Zone> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.listOf().fieldOf("box").forGetter(Zone::box),
                Codec.BOOL.optionalFieldOf("air", true).forGetter(Zone::air),
                Codec.FLOAT.optionalFieldOf("gravity").forGetter(Zone::gravity)).apply(i, Zone::new));
    }

    /** A sound the wonder makes, heard from its heart every {@code period} ticks. */
    public record Voice(String sound, float volume, float pitch, int period) {
        static final Codec<Voice> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("sound").forGetter(Voice::sound),
                Codec.FLOAT.optionalFieldOf("volume", 1.0F).forGetter(Voice::volume),
                Codec.FLOAT.optionalFieldOf("pitch", 1.0F).forGetter(Voice::pitch),
                Codec.intRange(20, 12000).optionalFieldOf("period", 200).forGetter(Voice::period)).apply(i, Voice::new));
    }

    /** colour: of the title. reach: blocks around the model where a visitor counts as arrived. heart: where it sounds from. */
    public record Presence(int colour, int reach, List<Integer> heart, List<Zone> zones, Optional<Voice> voice) {
        static final Codec<Presence> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.optionalFieldOf("colour", 0xFFFFFF).forGetter(Presence::colour),
                Codec.intRange(0, 256).optionalFieldOf("reach", 32).forGetter(Presence::reach),
                Codec.INT.listOf().fieldOf("heart").forGetter(Presence::heart),
                Zone.CODEC.listOf().optionalFieldOf("zones", List.of()).forGetter(Presence::zones),
                Voice.CODEC.optionalFieldOf("voice").forGetter(Presence::voice)).apply(i, Presence::new));
    }

    public static final Codec<WonderStructure> CODEC = RecordCodecBuilder.<WonderStructure>mapCodec(i -> i.group(
            Structure.m_226567_(i),
            Codec.STRING.fieldOf("wonder").forGetter(s -> s.wonder),
            Shape.CODEC.fieldOf("model").forGetter(s -> s.shape),
            Seat.CODEC.fieldOf("seat").forGetter(s -> s.seat),
            Presence.CODEC.fieldOf("presence").forGetter(s -> s.presence)).apply(i, WonderStructure::new)).codec();

    final String wonder;
    final Shape shape;
    final Seat seat;
    final Presence presence;

    public WonderStructure(Structure.StructureSettings settings, String wonder, Shape shape, Seat seat, Presence presence) {
        super(settings);
        this.wonder = wonder;
        this.shape = shape;
        this.seat = seat;
        this.presence = presence;
    }

    int width() {
        return shape.size().get(0);
    }

    int height() {
        return shape.size().get(1);
    }

    int depth() {
        return shape.size().get(2);
    }

    boolean inSpace() {
        return "space".equals(seat.mode());
    }

    /** Hung under an ice shell: nothing of it shows from outside. */
    boolean underground() {
        return "ice".equals(seat.mode());
    }

    /** Where it stands from one start chunk: its quarter turn, its lowest corner, and the point whose biome decides. */
    record Spot(Rotation rotation, BlockPos origin, BlockPos centre) {
    }

    /** The same answer every time for the same chunk: a wonder's place follows from the seed and the terrain alone. */
    Spot spot(Structure.GenerationContext context) {
        Rotation rotation = Rotation.m_221990_(context.f_226626_());
        BlockPos origin = switch (seat.mode()) {
            case "space" -> WonderSeat.space(this, context, rotation);
            case "sky" -> WonderSeat.sky(this, context, rotation);
            case "ice" -> WonderSeat.ice(this, context, rotation);
            default -> WonderSeat.ground(this, context, rotation);
        };
        if (origin == null) {
            return null;
        }
        boolean swap = Turn.swaps(rotation);
        BlockPos centre = new BlockPos(origin.m_123341_() + (swap ? depth() : width()) / 2, origin.m_123342_() + shape.ground(),
                origin.m_123343_() + (swap ? width() : depth()) / 2);
        return new Spot(rotation, origin, centre);
    }

    @Override
    public Optional<Structure.GenerationStub> m_214086_(Structure.GenerationContext context) {
        if (!Wonders.enabled()) {
            return Optional.empty();
        }
        Spot spot = spot(context);
        Wonders.tried(spot != null);
        if (spot == null) {
            return Optional.empty();
        }
        Rotation rotation = spot.rotation();
        BlockPos origin = spot.origin();
        return Optional.of(new Structure.GenerationStub(spot.centre(), builder -> {
            for (List<Integer> t : shape.tiles()) {
                int x = origin.m_123341_() + 16 * Turn.x(rotation, t.get(0), t.get(1), width() / 16, depth() / 16);
                int z = origin.m_123343_() + 16 * Turn.z(rotation, t.get(0), t.get(1), width() / 16, depth() / 16);
                builder.m_142679_(new WonderPiece(wonder, rotation, origin.m_123341_(), origin.m_123342_(), origin.m_123343_(),
                        t.get(0), t.get(1), new BoundingBox(x, origin.m_123342_() + t.get(2), z, x + 15, origin.m_123342_() + t.get(3), z + 15)));
            }
        }));
    }

    @Override
    public StructureType<?> m_213658_() {
        return Wonders.WONDER.get();
    }
}
