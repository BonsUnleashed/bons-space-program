package bons.spaceprogram.logistics.compat;

import bons.spaceprogram.logistics.Logistics;
import bons.spaceprogram.logistics.scoop.GasScoopBlock;
import bons.spaceprogram.logistics.scoop.GasScoopBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.registries.ForgeRegistries;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.IServerDataProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;
import snownee.jade.api.config.IPluginConfig;

/**
 * Jade (EXPLAIN, 2.1.0): the gas scoop's status and the gas ahead, the line an empty-hand click prints. Neither is synced
 * to clients (2.6.12 syncs only the tank), so the server sends both words; Jade's own fluid and energy lines show its tank and
 * buffer (the scoop offers both capabilities on the unsided query). Found by Jade's @WailaPlugin scan, so this class
 * loads only with Jade (the ships part has its own plugin, JadeSupport).
 */
@WailaPlugin
public final class ScoopJade implements IWailaPlugin {
    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(Scoop.INSTANCE, GasScoopBlockEntity.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(Scoop.INSTANCE, GasScoopBlock.class);
    }

    enum Scoop implements IBlockComponentProvider, IServerDataProvider<BlockAccessor> {
        INSTANCE;

        private static final ResourceLocation UID = new ResourceLocation(Logistics.MOD_ID, "gas_scoop");
        private static final String STATUS = "BspScoopStatus";
        private static final String GAS = "BspScoopGas";

        @Override
        public void appendServerData(CompoundTag data, BlockAccessor accessor) {
            if (accessor.getBlockEntity() instanceof GasScoopBlockEntity scoop) {
                data.m_128359_(STATUS, scoop.statusName());
                data.m_128359_("Verdict", Component.Serializer.m_130703_(scoop.verdict()));
                data.m_128359_(GAS, scoop.gas());
            }
        }

        @Override
        public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
            CompoundTag data = accessor.getServerData();
            if (!data.m_128425_(STATUS, 8)) {
                return;
            }
            String status = data.m_128461_(STATUS);
            tooltip.add(Component.m_237110_("text.bons_space_program.scoop.jade_status",
                    (data.m_128425_("Verdict",8)?Component.Serializer.m_130701_(data.m_128461_("Verdict")):
                        Component.m_237115_("text.bons_space_program.scoop." + status)).m_130940_(colour(status))));
            String gas = data.m_128461_(GAS);
            if (!gas.isEmpty() && !status.equals("no_gas") && !status.equals("off")) {
                ResourceLocation id = ResourceLocation.m_135820_(gas);
                Block block = id == null ? null : ForgeRegistries.BLOCKS.getValue(id);
                tooltip.add(Component.m_237110_("text.bons_space_program.scoop.jade_gas",
                        block == null || block == Blocks.f_50016_ ? Component.m_237113_(gas) : block.m_49954_()));
            }
        }

        private static ChatFormatting colour(String status) {
            return switch (status) {
                case "working" -> ChatFormatting.GREEN;
                case "idle", "no_gas", "off" -> ChatFormatting.GRAY;
                default -> ChatFormatting.GOLD;
            };
        }

        @Override
        public ResourceLocation getUid() {
            return UID;
        }
    }
}
