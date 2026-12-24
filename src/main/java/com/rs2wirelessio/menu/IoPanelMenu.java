package com.rs2wirelessio.menu;

import com.rs2wirelessio.ModRegistries;
import com.rs2wirelessio.block.IoPanelBlockEntity;
import com.rs2wirelessio.data.PanelStatus;
import com.rs2wirelessio.data.RedstoneMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 无线输入/输出面板配置菜单：
 * - 管理 9 格幽灵过滤槽（不消耗玩家真实物品）+ 标准玩家背包 36 格
 * - 支持从主站总览界面跨维度远程打开编辑
 */
public class IoPanelMenu extends AbstractContainerMenu {
    public static final int FILTER_COUNT = IoPanelBlockEntity.FILTER_SLOTS;
    // 过滤槽与玩家背包坐标（匹配 IoPanelScreen 236x188 界面）
    public static final int FILTER_X = 56;
    public static final int FILTER_Y = 48;
    public static final int INV_X = 38;
    public static final int INV_Y = 104;

    @Nullable
    private final IoPanelBlockEntity serverBe;
    private final GlobalPos panelPos;
    private final boolean importer;
    private final boolean remoteFromOverview;

    // 客户端同步字段
    private String channelName;
    private String customName;
    private boolean paused;
    private RedstoneMode redstoneMode;
    private boolean whitelist;
    private boolean fuzzy;
    private int minKeep;
    private int maxTarget;
    private PanelStatus status;
    private String statusReason;
    private final List<String> availableChannels;

    private final SimpleContainer ghostContainer = new SimpleContainer(FILTER_COUNT);

    /**
     * 服务端构造
     */
    public IoPanelMenu(
            int containerId,
            Inventory playerInv,
            IoPanelBlockEntity be,
            GlobalPos panelPos,
            boolean remoteFromOverview,
            List<String> availableChannels
    ) {
        super(ModRegistries.IO_PANEL_MENU.get(), containerId);
        this.serverBe = be;
        this.panelPos = panelPos;
        this.importer = be.isImporter();
        this.remoteFromOverview = remoteFromOverview;
        this.channelName = be.getChannelName();
        this.customName = be.getCustomName();
        this.paused = be.isPaused();
        this.redstoneMode = be.getRedstoneMode();
        this.whitelist = be.isWhitelist();
        this.fuzzy = be.isFuzzy();
        this.minKeep = be.getMinKeepInRs();
        this.maxTarget = be.getMaxInTarget();
        this.status = be.getCurrentStatus();
        this.statusReason = be.getStatusReason();
        this.availableChannels = new ArrayList<>(availableChannels);

        for (int i = 0; i < FILTER_COUNT; i++) {
            ghostContainer.setItem(i, be.getFilter(i).copy());
        }
        setupSlots(playerInv);
    }

    /**
     * 客户端网络反序列化构造
     */
    public static IoPanelMenu fromNetwork(int containerId, Inventory playerInv, RegistryFriendlyByteBuf buf) {
        ResourceKey<Level> dim = buf.readResourceKey(Registries.DIMENSION);
        BlockPos pos = buf.readBlockPos();
        boolean importer = buf.readBoolean();
        boolean remote = buf.readBoolean();
        String ch = buf.readUtf(64);
        String name = buf.readUtf(64);
        boolean paused = buf.readBoolean();
        RedstoneMode rs = RedstoneMode.byOrdinal(buf.readInt());
        boolean wl = buf.readBoolean();
        boolean fuzzy = buf.readBoolean();
        int minKeep = buf.readInt();
        int maxTarget = buf.readInt();
        PanelStatus st = PanelStatus.byOrdinal(buf.readInt());
        String reason = buf.readUtf(64);
        int chSize = buf.readVarInt();
        List<String> channels = new ArrayList<>(chSize);
        for (int i = 0; i < chSize; i++) {
            channels.add(buf.readUtf(64));
        }
        List<ItemStack> filters = new ArrayList<>(FILTER_COUNT);
        for (int i = 0; i < FILTER_COUNT; i++) {
            filters.add(ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
        }
        return new IoPanelMenu(containerId, playerInv, GlobalPos.of(dim, pos), importer, remote,
                ch, name, paused, rs, wl, fuzzy, minKeep, maxTarget, st, reason, channels, filters);
    }

    private IoPanelMenu(
            int containerId,
            Inventory playerInv,
            GlobalPos panelPos,
            boolean importer,
            boolean remoteFromOverview,
            String channelName,
            String customName,
            boolean paused,
            RedstoneMode redstoneMode,
            boolean whitelist,
            boolean fuzzy,
            int minKeep,
            int maxTarget,
            PanelStatus status,
            String statusReason,
            List<String> availableChannels,
            List<ItemStack> initialFilters
    ) {
        super(ModRegistries.IO_PANEL_MENU.get(), containerId);
        this.serverBe = null;
        this.panelPos = panelPos;
        this.importer = importer;
        this.remoteFromOverview = remoteFromOverview;
        this.channelName = channelName;
        this.customName = customName;
        this.paused = paused;
        this.redstoneMode = redstoneMode;
        this.whitelist = whitelist;
        this.fuzzy = fuzzy;
        this.minKeep = minKeep;
        this.maxTarget = maxTarget;
        this.status = status;
        this.statusReason = statusReason;
        this.availableChannels = new ArrayList<>(availableChannels);
        for (int i = 0; i < FILTER_COUNT; i++) {
            ghostContainer.setItem(i, initialFilters.get(i));
        }
        setupSlots(playerInv);
    }

    public static void writeOpenData(
            RegistryFriendlyByteBuf buf,
            IoPanelBlockEntity be,
            GlobalPos pos,
            boolean remote,
            List<String> channels
    ) {
        buf.writeResourceKey(pos.dimension());
        buf.writeBlockPos(pos.pos());
        buf.writeBoolean(be.isImporter());
        buf.writeBoolean(remote);
        buf.writeUtf(be.getChannelName(), 64);
        buf.writeUtf(be.getCustomName(), 64);
        buf.writeBoolean(be.isPaused());
        buf.writeInt(be.getRedstoneMode().ordinal());
        buf.writeBoolean(be.isWhitelist());
        buf.writeBoolean(be.isFuzzy());
        buf.writeInt(be.getMinKeepInRs());
        buf.writeInt(be.getMaxInTarget());
        buf.writeInt(be.getCurrentStatus().ordinal());
        buf.writeUtf(be.getStatusReason(), 64);
        buf.writeVarInt(channels.size());
        for (String c : channels) {
            buf.writeUtf(c, 64);
        }
        for (int i = 0; i < FILTER_COUNT; i++) {
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, be.getFilter(i));
        }
    }

    private void setupSlots(Inventory playerInv) {
        // 9 格幽灵过滤槽（上排 5 格，下排 4 格，美观居中）
        for (int i = 0; i < FILTER_COUNT; i++) {
            int row = i / 5;
            int col = i % 5;
            int x = FILTER_X + col * 18 + (row == 1 ? 9 : 0);
            int y = FILTER_Y + row * 18;
            addSlot(new GhostFilterSlot(ghostContainer, i, x, y));
        }

        // 玩家背包 3x9
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
            }
        }
        // 快捷栏 1x9
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, INV_X + col * 18, INV_Y + 58));
        }
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        // 拦截 0..8 号幽灵过滤槽点击：仅拷贝图标，绝不消耗玩家真实物品
        if (slotId >= 0 && slotId < FILTER_COUNT) {
            ItemStack carried = getCarried();
            if (button == 1 || carried.isEmpty()) {
                setGhostFilter(slotId, ItemStack.EMPTY);
            } else {
                setGhostFilter(slotId, carried.copyWithCount(1));
            }
            return;
        }
        super.clicked(slotId, button, clickType, player);
    }

    private void setGhostFilter(int index, ItemStack stack) {
        ghostContainer.setItem(index, stack);
        if (serverBe != null) {
            serverBe.setFilter(index, stack);
            if (serverBe.getLevel() instanceof ServerLevel sl) {
                serverBe.syncToRegistry(sl);
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        // Shift+点击背包物品时自动填入第一个空的幽灵过滤槽，不消耗原物品
        if (index >= FILTER_COUNT && index < slots.size()) {
            ItemStack source = slots.get(index).getItem();
            if (!source.isEmpty()) {
                // 避免重复添加
                for (int i = 0; i < FILTER_COUNT; i++) {
                    if (ItemStack.isSameItemSameComponents(ghostContainer.getItem(i), source)) {
                        return ItemStack.EMPTY;
                    }
                }
                for (int i = 0; i < FILTER_COUNT; i++) {
                    if (ghostContainer.getItem(i).isEmpty()) {
                        setGhostFilter(i, source.copyWithCount(1));
                        break;
                    }
                }
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        if (serverBe == null) {
            return true;
        }
        if (serverBe.isRemoved()) {
            return false;
        }
        if (remoteFromOverview) {
            return true;
        }
        return player.distanceToSqr(
                panelPos.pos().getX() + 0.5,
                panelPos.pos().getY() + 0.5,
                panelPos.pos().getZ() + 0.5
        ) <= 64.0;
    }

    public void applyClientUpdate(
            String channelName,
            String customName,
            boolean paused,
            RedstoneMode redstoneMode,
            boolean whitelist,
            boolean fuzzy,
            int minKeep,
            int maxTarget
    ) {
        this.channelName = channelName;
        this.customName = customName;
        this.paused = paused;
        this.redstoneMode = redstoneMode;
        this.whitelist = whitelist;
        this.fuzzy = fuzzy;
        this.minKeep = Math.max(0, minKeep);
        this.maxTarget = Math.max(0, maxTarget);

        if (serverBe != null) {
            serverBe.setChannelName(this.channelName);
            serverBe.setCustomName(this.customName);
            serverBe.setPaused(this.paused);
            serverBe.setRedstoneMode(this.redstoneMode);
            serverBe.setWhitelist(this.whitelist);
            serverBe.setFuzzy(this.fuzzy);
            serverBe.setMinKeepInRs(this.minKeep);
            serverBe.setMaxInTarget(this.maxTarget);
            if (serverBe.getLevel() instanceof ServerLevel sl) {
                serverBe.forceSyncRegistry(sl);
            }
        }
    }

    @Nullable
    public IoPanelBlockEntity getServerBe() {
        return serverBe;
    }

    public GlobalPos getPanelPos() {
        return panelPos;
    }

    public boolean isImporter() {
        return importer;
    }

    public String getChannelName() {
        return channelName;
    }

    public String getCustomName() {
        return customName;
    }

    public boolean isPaused() {
        return paused;
    }

    public RedstoneMode getRedstoneMode() {
        return redstoneMode;
    }

    public boolean isWhitelist() {
        return whitelist;
    }

    public boolean isFuzzy() {
        return fuzzy;
    }

    public int getMinKeep() {
        return minKeep;
    }

    public int getMaxTarget() {
        return maxTarget;
    }

    public PanelStatus getStatus() {
        return status;
    }

    public String getStatusReason() {
        return statusReason;
    }

    public List<String> getAvailableChannels() {
        return availableChannels;
    }

    private static class GhostFilterSlot extends Slot {
        public GhostFilterSlot(SimpleContainer container, int slot, int x, int y) {
            super(container, slot, x, y);
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }
}
