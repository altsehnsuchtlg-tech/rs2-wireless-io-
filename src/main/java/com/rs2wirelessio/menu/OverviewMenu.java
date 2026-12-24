package com.rs2wirelessio.menu;

import com.rs2wirelessio.ModRegistries;
import com.rs2wirelessio.data.PanelStatus;
import com.rs2wirelessio.data.WirelessRegistryData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 无线主站与全局总览菜单：
 * - 展示当前频道下全部已放置输入/输出面板的实时状态快照
 * - 支持改主站频道名、全部暂停/启动、单块暂停/启动与远程打开编辑
 */
public class OverviewMenu extends AbstractContainerMenu {
    private final boolean canRenameChannel;
    private String channelName;
    @Nullable
    private final GlobalPos hostPos;
    private List<WirelessRegistryData.PanelEntry> entries;

    /**
     * 服务端构造
     */
    public OverviewMenu(
            int containerId,
            Inventory playerInv,
            boolean canRenameChannel,
            String channelName,
            @Nullable GlobalPos hostPos,
            MinecraftServer server
    ) {
        super(ModRegistries.OVERVIEW_MENU.get(), containerId);
        this.canRenameChannel = canRenameChannel;
        this.channelName = channelName == null ? "" : channelName;
        this.hostPos = hostPos;
        this.entries = WirelessRegistryData.get(server).getPanelsForChannel(this.channelName, server);
    }

    /**
     * 客户端网络反序列化构造
     */
    public static OverviewMenu fromNetwork(int containerId, Inventory playerInv, RegistryFriendlyByteBuf buf) {
        boolean canRename = buf.readBoolean();
        String channel = buf.readUtf(64);
        ResourceKey<Level> dim = buf.readResourceKey(Registries.DIMENSION);
        BlockPos pos = buf.readBlockPos();
        List<WirelessRegistryData.PanelEntry> snapshot = readSnapshot(buf);
        return new OverviewMenu(containerId, canRename, channel, GlobalPos.of(dim, pos), snapshot);
    }

    private OverviewMenu(
            int containerId,
            boolean canRenameChannel,
            String channelName,
            GlobalPos hostPos,
            List<WirelessRegistryData.PanelEntry> entries
    ) {
        super(ModRegistries.OVERVIEW_MENU.get(), containerId);
        this.canRenameChannel = canRenameChannel;
        this.channelName = channelName;
        this.hostPos = hostPos;
        this.entries = new ArrayList<>(entries);
    }

    public static void writeInitialSnapshot(RegistryFriendlyByteBuf buf, MinecraftServer server, String channel) {
        List<WirelessRegistryData.PanelEntry> list = WirelessRegistryData.get(server).getPanelsForChannel(channel, server);
        writeSnapshot(buf, list);
    }

    public static void writeSnapshot(RegistryFriendlyByteBuf buf, List<WirelessRegistryData.PanelEntry> list) {
        buf.writeVarInt(list.size());
        for (WirelessRegistryData.PanelEntry e : list) {
            buf.writeResourceKey(e.pos().dimension());
            buf.writeBlockPos(e.pos().pos());
            buf.writeBoolean(e.importer());
            buf.writeUtf(e.channel(), 64);
            buf.writeUtf(e.displayName(), 64);
            buf.writeInt(e.status().ordinal());
            buf.writeUtf(e.statusReason(), 64);
            buf.writeBoolean(e.paused());
            buf.writeBoolean(e.whitelist());
            buf.writeInt(e.minKeep());
            buf.writeInt(e.maxTarget());
            buf.writeVarInt(e.filterPreview().size());
            for (String s : e.filterPreview()) {
                buf.writeUtf(s, 64);
            }
        }
    }

    public static List<WirelessRegistryData.PanelEntry> readSnapshot(RegistryFriendlyByteBuf buf) {
        int count = buf.readVarInt();
        List<WirelessRegistryData.PanelEntry> list = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ResourceKey<Level> dim = buf.readResourceKey(Registries.DIMENSION);
            BlockPos pos = buf.readBlockPos();
            boolean imp = buf.readBoolean();
            String ch = buf.readUtf(64);
            String name = buf.readUtf(64);
            PanelStatus st = PanelStatus.byOrdinal(buf.readInt());
            String reason = buf.readUtf(64);
            boolean paused = buf.readBoolean();
            boolean wl = buf.readBoolean();
            int minKeep = buf.readInt();
            int maxTarget = buf.readInt();
            int pCount = buf.readVarInt();
            List<String> preview = new ArrayList<>(pCount);
            for (int j = 0; j < pCount; j++) {
                preview.add(buf.readUtf(64));
            }
            list.add(new WirelessRegistryData.PanelEntry(
                    GlobalPos.of(dim, pos), imp, ch, name, st, reason, paused, wl, minKeep, maxTarget, preview
            ));
        }
        return list;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    public boolean canRenameChannel() {
        return canRenameChannel;
    }

    public String getChannelName() {
        return channelName;
    }

    public void setChannelName(String channelName) {
        this.channelName = channelName;
    }

    @Nullable
    public GlobalPos getHostPos() {
        return hostPos;
    }

    public List<WirelessRegistryData.PanelEntry> getEntries() {
        return entries;
    }

    public void updateEntries(String channel, List<WirelessRegistryData.PanelEntry> newEntries) {
        this.channelName = channel;
        this.entries = new ArrayList<>(newEntries);
    }
}
