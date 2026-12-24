package com.rs2wirelessio.block;

import com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent;
import com.rs2wirelessio.ModRegistries;
import com.rs2wirelessio.data.PanelStatus;
import com.rs2wirelessio.data.RedstoneMode;
import com.rs2wirelessio.data.WirelessRegistryData;
import com.rs2wirelessio.menu.IoPanelMenu;
import com.rs2wirelessio.rs2.Rs2NetworkBridge;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 无线输入/输出面板实体：
 * - 统一管理频道、备注名、9 格过滤、白/黑名单、模糊匹配、红石模式、暂停开关与防抽空上下限
 * - 每 5 tick（0.25s）向 RS2 网络搬运最多 64 物品 / 4000mB 流体，自动维护绿/黄/红三色状态灯
 */
public class IoPanelBlockEntity extends BlockEntity implements MenuProvider {
    public static final int FILTER_SLOTS = 18;

    private String channelName = "";
    private String customName = "";
    private RedstoneMode redstoneMode = RedstoneMode.IGNORE;
    private boolean whitelist = false; // 仅输入面板生效（默认 false=黑名单，留空即全部吸回）
    private boolean fuzzy = false;
    private int minKeepInRs = 0;       // 输出面板防抽空：RS2 硬盘最少保留
    private int maxInTarget = 0;       // 输出面板防塞爆：目标容器最多存放（0=不限）
    private final NonNullList<ItemStack> filters = NonNullList.withSize(FILTER_SLOTS, ItemStack.EMPTY);

    private PanelStatus currentStatus = PanelStatus.ERROR;
    private String statusReason = "未选择频道";
    private int tickCounter = 0;

    public IoPanelBlockEntity(BlockPos pos, BlockState state) {
        super(ModRegistries.IO_PANEL_BE.get(), pos, state);
    }

    public boolean isImporter() {
        return getBlockState().getBlock() instanceof IoPanelBlock b && b.isImporter();
    }

    public String getChannelName() {
        return channelName;
    }

    public void setChannelName(String channelName) {
        this.channelName = channelName == null ? "" : channelName.trim();
        setChanged();
    }

    public String getCustomName() {
        return customName;
    }

    public void setCustomName(String customName) {
        this.customName = customName == null ? "" : customName.trim();
        setChanged();
    }

    public boolean isPaused() {
        return redstoneMode == RedstoneMode.DISABLED;
    }

    public void setPaused(boolean paused) {
        this.redstoneMode = paused ? RedstoneMode.DISABLED : RedstoneMode.IGNORE;
        setChanged();
    }

    public RedstoneMode getRedstoneMode() {
        return redstoneMode;
    }

    public void setRedstoneMode(RedstoneMode redstoneMode) {
        this.redstoneMode = redstoneMode == null ? RedstoneMode.IGNORE : redstoneMode;
        setChanged();
    }

    public boolean isWhitelist() {
        return whitelist;
    }

    public void setWhitelist(boolean whitelist) {
        this.whitelist = whitelist;
        setChanged();
    }

    public boolean isFuzzy() {
        return fuzzy;
    }

    public void setFuzzy(boolean fuzzy) {
        this.fuzzy = fuzzy;
        setChanged();
    }

    public int getMinKeepInRs() {
        return minKeepInRs;
    }

    public void setMinKeepInRs(int minKeepInRs) {
        this.minKeepInRs = Math.max(0, minKeepInRs);
        setChanged();
    }

    public int getMaxInTarget() {
        return maxInTarget;
    }

    public void setMaxInTarget(int maxInTarget) {
        this.maxInTarget = Math.max(0, maxInTarget);
        setChanged();
    }

    public ItemStack getFilter(int index) {
        return index >= 0 && index < FILTER_SLOTS ? filters.get(index) : ItemStack.EMPTY;
    }

    public void setFilter(int index, ItemStack stack) {
        if (index >= 0 && index < FILTER_SLOTS) {
            filters.set(index, stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
            setChanged();
        }
    }

    public NonNullList<ItemStack> getFilters() {
        return filters;
    }

    public PanelStatus getCurrentStatus() {
        return currentStatus;
    }

    public String getStatusReason() {
        return statusReason;
    }

    /**
     * 供输入面板检查某物品是否满足当前白/黑名单与模糊匹配规则
     */
    public boolean matchesItemFilter(ItemStack stack) {
        boolean matched = false;
        for (ItemStack f : filters) {
            if (f.isEmpty()) {
                continue;
            }
            if (Rs2NetworkBridge.matchesItem(stack, f, fuzzy)) {
                matched = true;
                break;
            }
        }
        return whitelist == matched;
    }

    /**
     * 供输入面板检查某流体是否满足当前过滤规则（过滤格放对应流体桶/容器即可匹配）
     */
    public boolean matchesFluidFilter(FluidStack fluid) {
        boolean matched = false;
        for (ItemStack f : filters) {
            if (f.isEmpty()) {
                continue;
            }
            Optional<FluidStack> contained = FluidUtil.getFluidContained(f);
            if (contained.isPresent() && !contained.get().isEmpty()
                    && Rs2NetworkBridge.matchesFluid(fluid, contained.get(), fuzzy)) {
                matched = true;
                break;
            }
        }
        return whitelist == matched;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, IoPanelBlockEntity be) {
        if (!(level instanceof ServerLevel sl)) {
            return;
        }
        be.tickCounter++;
        if (be.tickCounter % 5 != 0) {
            return;
        }
        be.evaluateAndTransfer(sl, pos, state);
    }

    public void forceSyncRegistry(ServerLevel sl) {
        evaluateAndTransfer(sl, worldPosition, getBlockState());
    }

    private void evaluateAndTransfer(ServerLevel sl, BlockPos pos, BlockState state) {
        Direction facing = state.getValue(AbstractPanelBlock.FACING);
        BlockPos targetPos = pos.relative(facing.getOpposite());
        Direction accessSide = facing;

        PanelStatus nextStatus;
        String nextReason;

        // 1. 优先判断禁用暂停与红石模式
        boolean hasRedstone = sl.hasNeighborSignal(pos);
        if (redstoneMode == RedstoneMode.DISABLED) {
            nextStatus = PanelStatus.PAUSED;
            nextReason = "已暂停";
        } else if (!redstoneMode.isActive(hasRedstone)) {
            nextStatus = PanelStatus.PAUSED;
            nextReason = "红石暂停";
        } else if (channelName.isBlank()) {
            nextStatus = PanelStatus.ERROR;
            nextReason = "未选择频道";
        } else if (!Rs2NetworkBridge.hasValidContainer(sl, targetPos, accessSide)) {
            nextStatus = PanelStatus.ERROR;
            nextReason = "贴合面无容器";
        } else {
            // 2. 查找主站与 RS2 存储网络
            WirelessRegistryData reg = WirelessRegistryData.get(sl.getServer());
            GlobalPos hostGp = reg.getHostPos(channelName);
            if (hostGp == null) {
                nextStatus = PanelStatus.ERROR;
                nextReason = "频道无主站";
            } else {
                ServerLevel hostLevel = sl.getServer().getLevel(hostGp.dimension());
                if (hostLevel == null || !hostLevel.isLoaded(hostGp.pos())) {
                    nextStatus = PanelStatus.ERROR;
                    nextReason = "主站区块未加载";
                } else if (!(hostLevel.getBlockEntity(hostGp.pos()) instanceof HostPanelBlockEntity hostBe)) {
                    nextStatus = PanelStatus.ERROR;
                    nextReason = "主站已失效";
                } else {
                    StorageNetworkComponent storage = hostBe.getRs2Storage();
                    if (storage == null) {
                        nextStatus = PanelStatus.ERROR;
                        nextReason = "主站未连RS2";
                    } else {
                        // 一切就绪：亮绿灯并执行高速搬运！
                        nextStatus = PanelStatus.WORKING;
                        nextReason = "正常工作中";
                        if (isImporter()) {
                            Rs2NetworkBridge.performImport(storage, sl, targetPos, accessSide, this);
                        } else {
                            Rs2NetworkBridge.performExport(storage, sl, targetPos, accessSide, this);
                        }
                    }
                }
            }
        }

        this.currentStatus = nextStatus;
        this.statusReason = nextReason;

        // 更新方块三色状态灯
        if (state.getValue(AbstractPanelBlock.STATUS) != nextStatus) {
            sl.setBlock(pos, state.setValue(AbstractPanelBlock.STATUS, nextStatus), Block.UPDATE_ALL);
        }

        // 定期或状态变更时同步到全局总览注册表
        syncToRegistry(sl);
    }

    public void syncToRegistry(ServerLevel sl) {
        List<String> preview = new ArrayList<>();
        for (ItemStack f : filters) {
            if (!f.isEmpty()) {
                preview.add(f.getHoverName().getString());
                if (preview.size() >= 4) {
                    break;
                }
            }
        }
        String nameToShow = customName.isBlank()
                ? "(" + worldPosition.getX() + "," + worldPosition.getY() + "," + worldPosition.getZ() + ")"
                : customName;
        WirelessRegistryData.PanelEntry entry = new WirelessRegistryData.PanelEntry(
                GlobalPos.of(sl.dimension(), worldPosition),
                isImporter(),
                channelName,
                nameToShow,
                currentStatus,
                statusReason,
                isPaused(),
                whitelist,
                minKeepInRs,
                maxInTarget,
                preview
        );
        WirelessRegistryData.get(sl.getServer()).updatePanel(entry);
    }

    public void openConfigFor(ServerPlayer player, boolean remoteFromOverview) {
        if (!(level instanceof ServerLevel sl)) {
            return;
        }
        GlobalPos gp = GlobalPos.of(sl.dimension(), worldPosition);
        List<String> channels = WirelessRegistryData.get(sl.getServer()).getAllChannelNames();
        player.openMenu(new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return Component.translatable(isImporter()
                        ? "block.rs2wirelessio.wireless_importer_panel"
                        : "block.rs2wirelessio.wireless_exporter_panel");
            }

            @Override
            public AbstractContainerMenu createMenu(int cid, Inventory inv, Player p) {
                return new IoPanelMenu(cid, inv, IoPanelBlockEntity.this, gp, remoteFromOverview, channels);
            }
        }, buf -> IoPanelMenu.writeOpenData(buf, this, gp, remoteFromOverview, channels));
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable(isImporter()
                ? "block.rs2wirelessio.wireless_importer_panel"
                : "block.rs2wirelessio.wireless_exporter_panel");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        if (level instanceof ServerLevel sl) {
            return new IoPanelMenu(
                    containerId, playerInventory, this,
                    GlobalPos.of(sl.dimension(), worldPosition),
                    false,
                    WirelessRegistryData.get(sl.getServer()).getAllChannelNames()
            );
        }
        return null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("channelName", channelName);
        tag.putString("customName", customName);
        tag.putInt("redstoneMode", redstoneMode.ordinal());
        tag.putBoolean("whitelist", whitelist);
        tag.putBoolean("fuzzy", fuzzy);
        tag.putInt("minKeep", minKeepInRs);
        tag.putInt("maxTarget", maxInTarget);
        ContainerHelper.saveAllItems(tag, filters, registries);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.channelName = tag.getString("channelName");
        this.customName = tag.getString("customName");
        this.redstoneMode = RedstoneMode.byOrdinal(tag.getInt("redstoneMode"));
        if (tag.getBoolean("paused")) {
            this.redstoneMode = RedstoneMode.DISABLED;
        }
        this.whitelist = tag.getBoolean("whitelist");
        this.fuzzy = tag.getBoolean("fuzzy");
        this.minKeepInRs = tag.getInt("minKeep");
        this.maxInTarget = tag.getInt("maxTarget");
        for (int i = 0; i < FILTER_SLOTS; i++) {
            filters.set(i, ItemStack.EMPTY);
        }
        ContainerHelper.loadAllItems(tag, filters, registries);
    }
}
