package bons.spaceprogram.ships.assembly;

import bons.spaceprogram.ships.ModContent;
import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.block.EnergyBuffer;
import bons.spaceprogram.standin.CosmicPower;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.registries.ForgeRegistries;
import org.valkyrienskies.core.api.ships.ServerShip;

/**
 * The rocket assembler's state and its two-step assembly: (1) gather, breadth first from the block on the front face,
 * every block that holds on to its neighbour (Connectivity), at most 65,536 positions or 4 ms per tick; (2) when done,
 * hand the set to Valkyrien Skies' own ship assembler (the one Eureka helms and Clockwork's infuser use), in the
 * structure's own dimension, which keeps block entities, places the ship exactly over the old blocks and lets Create
 * and Clockwork move their parts. Fails (lamp red or yellow) on: nothing to assemble, touching the assembler itself
 * other than through the front block, another assembler at work, an unloaded chunk, a blacklisted block, more than
 * max_assemble_blocks, more than 4,096 blocks along an axis, or not enough energy (energy_consumption FE per assembly,
 * now really taken; Starlance only checked it).
 */
public class RocketAssemblerBlockEntity extends BlockEntity {
    private static final int CHECKS_PER_TICK = 65_536;
    private static final long NANOS_PER_TICK = 4_000_000L;
    private static final int MAX_SPAN = 4096;

    private AssembleResult result = AssembleResult.SUCCESS;
    private boolean powered;
    private boolean redstoneDirty;
    private final EnergyBuffer energy = new EnergyBuffer(() -> ShipsConfig.get(ShipsConfig.ASSEMBLER_ENERGY), this::m_6596_);
    private LazyOptional<IEnergyStorage> energyCap = LazyOptional.of(() -> energy);
    // gathering (not saved: an unload abandons it)
    private volatile boolean assembling;
    private String slug;
    private final Set<BlockPos> blocks = new HashSet<>();
    private final Set<BlockPos> checked = new HashSet<>();
    private final ArrayDeque<BlockPos> queue = new ArrayDeque<>();
    private int minX;
    private int minY;
    private int minZ;
    private int maxX;
    private int maxY;
    private int maxZ;
    private Set<ResourceLocation> blacklist = Set.of();
    private final List<Consumer<AssembleResult>> listeners = new ArrayList<>();
    /** This block's computer peripheral, made once (kept as Object so the class loads without CC). */
    private Object peripheral;

    public RocketAssemblerBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.ROCKET_ASSEMBLER_BE.get(), pos, state);
    }

    public boolean assembling() {
        return assembling;
    }

    public AssembleResult result() {
        return result;
    }

    public IEnergyStorage energy() {
        return energy;
    }

    /** Called with the result of every assembly that ends (computers listen for their events). */
    public void onFinish(Consumer<AssembleResult> listener) {
        listeners.add(listener);
    }

    /** Server thread: this block's peripheral, made by {@code make} the first time. */
    public Object peripheral(java.util.function.Function<RocketAssemblerBlockEntity, Object> make) {
        if (peripheral == null) {
            peripheral = make.apply(this);
        }
        return peripheral;
    }

    void neighborChanged() {
        redstoneDirty = true;
    }

    private Direction front() {
        return m_58900_().m_61143_(DirectionalBlock.f_52588_);
    }

    void serverTick(ServerLevel level) {
        CosmicPower.draw(level, this, energy);
        if (redstoneDirty) {
            redstoneDirty = false;
            Direction front = front();
            boolean signal = false;
            for (Direction d : Direction.values()) {
                if (d != front && level.m_277185_(f_58858_.m_121945_(d), d) > 0) {
                    signal = true;
                    break;
                }
            }
            if (signal != powered) {
                powered = signal;
                m_6596_();
                if (signal) {
                    start(null);
                }
            }
        }
        if (assembling) {
            gather(level);
        }
    }

    /** Start an assembly (redstone: slug null). False if one is already running. */
    public boolean start(String slug) {
        if (assembling) {
            return false;
        }
        int cost = ShipsConfig.get(ShipsConfig.ASSEMBLER_ENERGY);
        if (cost > 0 && energy.stored() < cost) {
            finish(AssembleResult.NO_ENERGY);
            return true;
        }
        this.slug = slug;
        blocks.clear();
        checked.clear();
        queue.clear();
        minX = minY = minZ = Integer.MAX_VALUE;
        maxX = maxY = maxZ = Integer.MIN_VALUE;
        Set<ResourceLocation> bl = new HashSet<>();
        for (String id : ShipsConfig.get(ShipsConfig.ASSEMBLER_BLACKLIST)) {
            ResourceLocation rl = ResourceLocation.m_135820_(id);
            if (rl != null) {
                bl.add(rl);
            }
        }
        blacklist = bl;
        BlockPos seed = f_58858_.m_121945_(front());
        checked.add(seed);
        queue.add(seed);
        assembling = true;
        setResult(AssembleResult.WORKING);
        return true;
    }

    private void gather(ServerLevel level) {
        long until = System.nanoTime() + NANOS_PER_TICK;
        int max = ShipsConfig.get(ShipsConfig.ASSEMBLER_MAX_BLOCKS);
        BlockPos seed = f_58858_.m_121945_(front());
        for (int n = 0; n < CHECKS_PER_TICK; n++) {
            if ((n & 255) == 255 && System.nanoTime() > until) {
                return;
            }
            BlockPos pos = queue.poll();
            if (pos == null) {
                if (blocks.isEmpty()) {
                    finish(AssembleResult.NO_BLOCK);
                } else {
                    build(level);
                }
                return;
            }
            if (!level.m_151577_(pos.m_123341_(), pos.m_123343_())) {
                finish(AssembleResult.CHUNK_UNLOADED);
                return;
            }
            BlockState state = level.m_8055_(pos);
            if (Connectivity.separates(state)) {
                continue;
            }
            ResourceLocation id = ForgeRegistries.BLOCKS.getKey(state.m_60734_());
            if (id != null && blacklist.contains(id)) {
                finish(AssembleResult.UNABLE_ASSEMBLE);
                return;
            }
            minX = Math.min(minX, pos.m_123341_());
            minY = Math.min(minY, pos.m_123342_());
            minZ = Math.min(minZ, pos.m_123343_());
            maxX = Math.max(maxX, pos.m_123341_());
            maxY = Math.max(maxY, pos.m_123342_());
            maxZ = Math.max(maxZ, pos.m_123343_());
            if (maxX - minX > MAX_SPAN || maxY - minY > MAX_SPAN || maxZ - minZ > MAX_SPAN) {
                finish(AssembleResult.SIZE_OVERFLOW);
                return;
            }
            blocks.add(pos);
            if (blocks.size() > max) {
                finish(AssembleResult.TOO_MANY_BLOCKS);
                return;
            }
            for (Direction d : Connectivity.holds(state)) {
                BlockPos next = pos.m_121945_(d);
                if (checked.contains(next)) {
                    continue;
                }
                if (!level.m_151577_(next.m_123341_(), next.m_123343_())) {
                    finish(AssembleResult.CHUNK_UNLOADED);
                    return;
                }
                BlockState ns = level.m_8055_(next);
                if (!Connectivity.joined(state, d, ns)) {
                    continue;
                }
                if (next.equals(f_58858_)) {
                    if (!pos.equals(seed)) {
                        finish(AssembleResult.ASSEMBLING_SELF);
                        return;
                    }
                    continue;
                }
                if (level.m_7702_(next) instanceof RocketAssemblerBlockEntity other) {
                    if (other.assembling) {
                        finish(AssembleResult.OTHER_ASSEMBLING);
                        return;
                    }
                    continue;
                }
                checked.add(next);
                queue.add(next.m_7949_());
            }
        }
    }

    private void build(ServerLevel level) {
        Set<BlockPos> set = Set.copyOf(blocks);
        ServerShip ship;
        try {
            ship = ShipBuilder.assemble(level, set);
        } catch (VirtualMachineError e) {
            throw e;
        } catch (Throwable e) {
            // 2.6.12 (space sweep 6 B7): not only RuntimeException. Valkyrien Skies throws AssertionError("Couldn't move
            // blocks") when its own filter leaves nothing to move (a structure of blacklisted blocks only), and an Error
            // escaping this block entity's tick stops the server.
            ModContent.LOG.error("Bons Space Program [ships]: rocket assembler at {} failed", f_58858_, e);
            ship = null;
        }
        if (ship == null) {
            // there were blocks, Valkyrien Skies refused or failed (2.0.0 said no_block here)
            finish(AssembleResult.UNABLE_ASSEMBLE);
            return;
        }
        if (slug != null && !slug.isBlank()) {
            ship.setSlug(slug);
        }
        int cost = ShipsConfig.get(ShipsConfig.ASSEMBLER_ENERGY);
        if (cost > 0) {
            energy.set(energy.stored() - cost);
        }
        ModContent.LOG.info("Bons Space Program [ships]: rocket assembler at {} built ship {} ({}) from {} blocks", f_58858_, ship.getSlug(), ship.getId(),
                set.size());
        finish(AssembleResult.SUCCESS);
    }

    private void finish(AssembleResult r) {
        assembling = false;
        slug = null;
        blocks.clear();
        checked.clear();
        queue.clear();
        setResult(r);
        for (Consumer<AssembleResult> l : List.copyOf(listeners)) {
            l.accept(r);
        }
    }

    /**
     * The block is broken or its chunk unloads mid-assembly: the gathering is dropped (it is not saved) and listeners hear
     * chunk_unloaded, so a waiting computer is not left hanging. The block is not touched (it may be gone).
     */
    private void abandon() {
        if (!assembling) {
            return;
        }
        assembling = false;
        slug = null;
        blocks.clear();
        checked.clear();
        queue.clear();
        result = AssembleResult.CHUNK_UNLOADED;
        for (Consumer<AssembleResult> l : List.copyOf(listeners)) {
            l.accept(AssembleResult.CHUNK_UNLOADED);
        }
    }

    @Override
    public void m_7651_() {
        super.m_7651_();
        abandon();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        abandon();
    }

    private void setResult(AssembleResult r) {
        AssembleResult before = result;
        result = r;
        m_6596_();
        if (f_58857_ != null && !f_58857_.f_46443_) {
            BlockState state = m_58900_();
            if (state.m_61143_(RocketAssemblerBlock.LED) != r.led) {
                // the block change also sends this block entity's update packet (the result) to the players nearby
                f_58857_.m_7731_(f_58858_, state.m_61124_(RocketAssemblerBlock.LED, r.led), 3);
            } else if (before != r) {
                f_58857_.m_7260_(f_58858_, state, state, 2);
            }
        }
    }

    // ---- client copy of the last result (Jade shows it in words; 2.1.0) -----------------------------------------------

    @Override
    public CompoundTag m_5995_() {
        CompoundTag tag = new CompoundTag();
        tag.m_128359_("Result", result.name());
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> m_58483_() {
        return ClientboundBlockEntityDataPacket.m_195640_(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag) {
        readResult(tag);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt) {
        CompoundTag tag = pkt.m_131708_();
        if (tag != null) {
            readResult(tag);
        }
    }

    private void readResult(CompoundTag tag) {
        try {
            result = AssembleResult.valueOf(tag.m_128461_("Result"));
        } catch (IllegalArgumentException unknown) {
            result = AssembleResult.SUCCESS;
        }
    }

    @Override
    protected void m_183515_(CompoundTag tag) {
        super.m_183515_(tag);
        tag.m_128405_("EnergyStored", energy.stored());
        tag.m_128379_("Powered", powered);
        tag.m_128359_("AssembleResult", (result == AssembleResult.WORKING ? AssembleResult.SUCCESS : result).name());
    }

    @Override
    public void m_142466_(CompoundTag tag) {
        super.m_142466_(tag);
        energy.set(tag.m_128451_("EnergyStored"));
        powered = tag.m_128471_("Powered");
        try {
            result = AssembleResult.valueOf(tag.m_128461_("AssembleResult"));
        } catch (IllegalArgumentException unknown) {
            result = AssembleResult.SUCCESS;
        }
        if (result == AssembleResult.WORKING) {
            result = AssembleResult.SUCCESS;
        }
    }

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        if (cap == ForgeCapabilities.ENERGY) {
            return energyCap.cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        super.invalidateCaps();
        energyCap.invalidate();
    }

    @Override
    public void reviveCaps() {
        super.reviveCaps();
        energyCap = LazyOptional.of(() -> energy);
    }
}
