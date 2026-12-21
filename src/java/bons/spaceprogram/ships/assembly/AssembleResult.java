package bons.spaceprogram.ships.assembly;

import net.minecraft.util.StringRepresentable;

/** Outcome of an assembly; the message id is what a computer gets, the LED shows the colour group. */
public enum AssembleResult {
    SUCCESS("success", Led.GREEN),
    WORKING("working", Led.BLACK),
    ASSEMBLING_SELF("assembling_self", Led.RED),
    CHUNK_UNLOADED("chunk_unloaded", Led.YELLOW),
    NO_BLOCK("no_block", Led.RED),
    NO_ENERGY("no_energy", Led.YELLOW),
    OTHER_ASSEMBLING("other_assembling", Led.YELLOW),
    SIZE_OVERFLOW("size_overflow", Led.RED),
    TOO_MANY_BLOCKS("too_many_blocks", Led.RED),
    UNABLE_ASSEMBLE("unable_assemble", Led.RED);

    public final String id;
    public final Led led;

    AssembleResult(String id, Led led) {
        this.id = id;
        this.led = led;
    }

    /** The side lamp: green = ready / last assembly worked, black = working, red = the structure, yellow = the surroundings. */
    public enum Led implements StringRepresentable {
        GREEN, BLACK, RED, YELLOW;

        @Override
        public String m_7912_() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }
}
