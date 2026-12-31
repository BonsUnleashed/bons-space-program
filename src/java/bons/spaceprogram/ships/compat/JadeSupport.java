package bons.spaceprogram.ships.compat;

import bons.spaceprogram.ships.BonsSpaceShips;
import bons.spaceprogram.ships.ShipsConfig;
import bons.spaceprogram.ships.assembly.AssembleResult;
import bons.spaceprogram.ships.assembly.RocketAssemblerBlock;
import bons.spaceprogram.ships.assembly.RocketAssemblerBlockEntity;
import bons.spaceprogram.ships.block.GyroBlock;
import bons.spaceprogram.ships.block.GyroBlockEntity;
import bons.spaceprogram.ships.block.ThrusterBlock;
import bons.spaceprogram.ships.block.ThrusterBlockEntity;
import bons.spaceprogram.ships.block.ThrusterGroup;
import bons.spaceprogram.ships.block.ThrusterKind;
import bons.spaceprogram.ships.block.ThrusterPartBlock;
import bons.spaceprogram.ships.block.ThrusterPartBlockEntity;
import bons.spaceprogram.ships.block.ThrusterShape;
import bons.spaceprogram.ships.engine.ManeuveringThrusterBlock;
import bons.spaceprogram.ships.engine.ManeuveringThrusterBlockEntity;
import bons.spaceprogram.ships.reactor.SteamRegulatorBlock;
import bons.spaceprogram.ships.reactor.SteamRegulatorBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/**
 * Jade lines from the synced block entities (no server-side Jade needed): a thruster's mode (POSITION / GLOBAL), the
 * power its group reaches against the power asked for and what holds it back (2.1.0: no redstone signal, no energy, no
 * fuel, thin air that needs water), a gyro's strength, and the rocket assembler's last result in words (2.1.0). 2.15.0: a
 * nuclear thruster in Overdrive, what the port one looks at is for, and the reactor behind a Steam Regulator.
 */
@WailaPlugin
public final class JadeSupport implements IWailaPlugin {
    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(Gyro.INSTANCE, GyroBlock.class);
        registration.registerBlockComponent(Thruster.INSTANCE, ThrusterBlock.class);
        registration.registerBlockComponent(Thruster.INSTANCE, ThrusterPartBlock.class);   // 2.6.1 (C8): a big thruster's parts
        registration.registerBlockComponent(Maneuvering.INSTANCE, ManeuveringThrusterBlock.class);   // 2.17.0 (EN2)
        registration.registerBlockComponent(Assembler.INSTANCE, RocketAssemblerBlock.class);
        registration.registerBlockComponent(Regulator.INSTANCE, SteamRegulatorBlock.class);
    }

    static final class Gyro implements IBlockComponentProvider {
        static final Gyro INSTANCE = new Gyro();
        private static final ResourceLocation UID = new ResourceLocation(BonsSpaceShips.MOD_ID, "gyro_component_config");

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            if (accessor.getBlockEntity() instanceof GyroBlockEntity be) {
                tooltip.add(Component.m_237115_("bons_space_program.message.strength").m_130946_(be.percentPower() + "%"));
            }
        }

        @Override
        public ResourceLocation getUid() {
            return UID;
        }
    }

    static final class Thruster implements IBlockComponentProvider {
        static final Thruster INSTANCE = new Thruster();
        private static final ResourceLocation UID = new ResourceLocation(BonsSpaceShips.MOD_ID, "thruster_component_config");

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            ThrusterBlockEntity be = accessor.getBlockEntity() instanceof ThrusterBlockEntity t ? t
                    : accessor.getBlockEntity() instanceof ThrusterPartBlockEntity p ? p.core() : null;
            if (be == null) {
                return;
            }
            ThrusterShape.Port port = be.portAt(accessor.getPosition(), accessor.getSide());
            if (port != null) {
                tooltip.add(Component.m_237115_("bons_space_program.jade.thruster.port." + port.name().toLowerCase(java.util.Locale.ROOT)).m_130940_(switch (port) {
                    case STEAM -> ChatFormatting.WHITE;
                    case RETURN -> ChatFormatting.BLUE;
                    case OXYGEN -> ChatFormatting.AQUA;
                    case FUEL -> ChatFormatting.GOLD;
                }));
            }
            tooltip.add(Component.m_237115_("bons_space_program.message.mode").m_7220_(ThrusterBlockEntity.modeName(be.global())));
            int power = Math.round(be.clientPower * 100.0F);
            int asked = Math.round(be.clientRequested * 100.0F);
            ThrusterGroup.Limit limit = be.clientLimit;
            if (limit == ThrusterGroup.Limit.INCOMPLETE) {
                tooltip.add(Component.m_237115_("bons_space_program.jade.thruster.limit.incomplete").m_130940_(ChatFormatting.RED));
                return;
            }
            if (be.kind() == ThrusterKind.SOLID && be.clientBurn >= 0) {   // 2.17.0 (EN4)
                tooltip.add(Component.m_237110_("bons_space_program.jade.thruster.burn", new Object[] {be.clientBurn}).m_130940_(ChatFormatting.GOLD));
            }
            if (limit == ThrusterGroup.Limit.SPENT) {
                tooltip.add(Component.m_237115_("bons_space_program.jade.thruster.limit.spent").m_130940_(ChatFormatting.RED));
                return;
            }
            if (limit == ThrusterGroup.Limit.NO_SIGNAL || asked <= 0) {
                tooltip.add(Component.m_237115_(be.clientPeripheral ? "bons_space_program.jade.thruster.idle_computer"
                        : "bons_space_program.jade.thruster.idle_redstone").m_130940_(ChatFormatting.GRAY));
                return;
            }
            tooltip.add(Component.m_237110_("bons_space_program.jade.thruster.power", new Object[] {power, asked}));
            if (be.clientOverdrive) {
                tooltip.add(Component.m_237115_("bons_space_program.hud.overdrive").m_130940_(ChatFormatting.GOLD));
            }
            if (limit != ThrusterGroup.Limit.NONE && power < asked) {
                Object[] args = limit == ThrusterGroup.Limit.NO_ENERGY ? new Object[] {be.kind().energyRate()}
                        : limit == ThrusterGroup.Limit.NO_STEAM ? new Object[] {be.kind().steamRate()} : new Object[0];
                tooltip.add(Component.m_237110_("bons_space_program.jade.thruster.limit." + limit.key(), args).m_130940_(ChatFormatting.RED));
            } else if (be.kind() == ThrusterKind.CREATIVE) {
                tooltip.add(Component.m_237110_("bons_space_program.message.creative_throttle", new Object[] {be.creativeMaxForDisplay()})
                        .m_130940_(ChatFormatting.GRAY));
            }
        }

        @Override
        public ResourceLocation getUid() {
            return UID;
        }
    }

    /** 2.17.0 (EN2): what its jets do and what they lack. */
    static final class Maneuvering implements IBlockComponentProvider {
        static final Maneuvering INSTANCE = new Maneuvering();
        private static final ResourceLocation UID = new ResourceLocation(BonsSpaceShips.MOD_ID, "maneuvering_thruster_component_config");

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            if (!(accessor.getBlockEntity() instanceof ManeuveringThrusterBlockEntity be)) {
                return;
            }
            float most = 0.0F;
            for (float p : be.clientPower) {
                most = Math.max(most, p);
            }
            ThrusterGroup.Limit limit = be.clientLimit;
            if (limit == ThrusterGroup.Limit.NO_ENERGY || limit == ThrusterGroup.Limit.NEEDS_WATER) {
                tooltip.add(Component.m_237110_("bons_space_program.jade.maneuvering." + limit.key(), limit == ThrusterGroup.Limit.NO_ENERGY
                        ? new Object[] {ThrusterKind.MANEUVERING.energyRate()} : new Object[0]).m_130940_(ChatFormatting.RED));
            } else if (most > 0.0F) {
                tooltip.add(Component.m_237110_("bons_space_program.jade.maneuvering.firing", new Object[] {Math.round(most * 100.0F)}));
            } else {
                tooltip.add(Component.m_237115_("bons_space_program.jade.maneuvering.idle").m_130940_(ChatFormatting.GRAY));
            }
        }

        @Override
        public ResourceLocation getUid() {
            return UID;
        }
    }

    static final class Regulator implements IBlockComponentProvider {
        static final Regulator INSTANCE = new Regulator();
        private static final ResourceLocation UID = new ResourceLocation(BonsSpaceShips.MOD_ID, "steam_regulator_component_config");

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            if (accessor.getBlockEntity() instanceof SteamRegulatorBlockEntity be && be.clientReading != null) {
                tooltip.add(SteamRegulatorBlockEntity.line(be.clientReading));
            }
        }

        @Override
        public ResourceLocation getUid() {
            return UID;
        }
    }

    static final class Assembler implements IBlockComponentProvider {
        static final Assembler INSTANCE = new Assembler();
        private static final ResourceLocation UID = new ResourceLocation(BonsSpaceShips.MOD_ID, "rocket_assembler_component_config");

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            if (!(accessor.getBlockEntity() instanceof RocketAssemblerBlockEntity be)) {
                return;
            }
            AssembleResult r = be.result();
            Object[] args = switch (r) {
                case NO_ENERGY -> new Object[] {ShipsConfig.get(ShipsConfig.ASSEMBLER_ENERGY)};
                case TOO_MANY_BLOCKS -> new Object[] {ShipsConfig.get(ShipsConfig.ASSEMBLER_MAX_BLOCKS)};
                default -> new Object[0];
            };
            ChatFormatting colour = switch (r.led) {
                case GREEN -> ChatFormatting.GREEN;
                case BLACK -> ChatFormatting.GRAY;
                case RED -> ChatFormatting.RED;
                case YELLOW -> ChatFormatting.YELLOW;
            };
            tooltip.add(Component.m_237110_("bons_space_program.assembler.result." + r.id, args).m_130940_(colour));
        }

        @Override
        public ResourceLocation getUid() {
            return UID;
        }
    }
}
