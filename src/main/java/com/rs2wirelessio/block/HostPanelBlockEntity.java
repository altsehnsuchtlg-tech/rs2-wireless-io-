package com.rs2wirelessio.block;

import com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent;
import com.rs2wirelessio.ModRegistries;
import com.rs2wirelessio.data.PanelStatus;
import com.rs2wirelessio.data.WirelessRegistryData;
import com.rs2wirelessio.menu.OverviewMenu;
import com.rs2wirelessio.rs2.Rs2NetworkBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 无线主站面板实体：
 * - 维护本主站的文字频道名，并向全局 WirelessRegistryData 注册
 * - 实时检测是否已附着在有效 RS2 控制器/线缆上，更新绿/红状态灯
 * - 提供向总览界面打开的入口
 */
public class HostPanelBlockEntity extends BlockEntity implements MenuProvider {
    private String channelName = "";
    private boolean registered = false;
    private int tickCounter = 0;

    public HostPanelBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistries.HOST_PANEL_BE.get(), pos, state);
    }

    public String getChannelName() {
        return channelName;
    }

    public boolean setChannelName(String newName) {
        String trimmed = newName == null ? "" : newName.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        if (level instanceof ServerLevel sl) {
            WirelessRegistryData reg = WirelessRegistryData.get(sl.getServer());
            GlobalPos gp = GlobalPos.of(sl.dimension(), worldPosition);
            if (!reg.registerHost(this.channelName, trimmed, gp)) {
                return false;
            }
            this.channelName = trimmed;
            this.registered = true;
            setChanged();
            return true;
        }
        this.channelName = trimmed;
        setChanged();
        return true;
    }

    @Nullable
    public StorageNetworkComponent getRs2Storage() {
        if (!(level instanceof ServerLevel sl)) {
            return null;
        }
        Direction facing = getBlockState().getValue(AbstractPanelBlock.FACING);
        return Rs2NetworkBridge.findStorage(sl, worldPosition, facing);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, HostPanelBlockEntity be) {
        if (!(level instanceof ServerLevel sl)) {
            return;
        }
        if (!be.registered && !be.channelName.isBlank()) {
            WirelessRegistryData.get(sl.getServer())
                    .registerHost("", be.channelName, GlobalPos.of(sl.dimension(), pos));
            be.registered = true;
        }
        be.tickCounter++;
        if (be.tickCounter % 10 != 0) {
            return;
        }
        StorageNetworkComponent storage = be.getRs2Storage();
        PanelStatus newStatus = (storage != null && !be.channelName.isBlank()) ? PanelStatus.WORKING : PanelStatus.ERROR;
        if (state.getValue(AbstractPanelBlock.STATUS) != newStatus) {
            sl.setBlock(pos, state.setValue(AbstractPanelBlock.STATUS, newStatus), Block.UPDATE_ALL);
        }
    }

    public void openOverviewFor(ServerPlayer player) {
        if (!(level instanceof ServerLevel sl)) {
            return;
        }
        GlobalPos hostGp = GlobalPos.of(sl.dimension(), worldPosition);
        player.openMenu(this, buf -> {
            buf.writeBoolean(true); // 是否允许修改频道名（从主站打开=true）
            buf.writeUtf(channelName, 64);
            buf.writeResourceKey(hostGp.dimension());
            buf.writeBlockPos(hostGp.pos());
            OverviewMenu.writeInitialSnapshot(buf, sl.getServer(), channelName);
        });
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("screen.rs2wirelessio.overview.title");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        if (level instanceof ServerLevel sl) {
            return new OverviewMenu(containerId, playerInventory, true, channelName,
                    GlobalPos.of(sl.dimension(), worldPosition), sl.getServer());
        }
        return null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("channelName", channelName);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.channelName = tag.getString("channelName");
        this.registered = false;
    }
}
