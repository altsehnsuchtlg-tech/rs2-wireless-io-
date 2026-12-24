package com.rs2wirelessio.network;

import com.rs2wirelessio.Rs2WirelessIoMod;
import com.rs2wirelessio.block.HostPanelBlockEntity;
import com.rs2wirelessio.block.IoPanelBlockEntity;
import com.rs2wirelessio.data.RedstoneMode;
import com.rs2wirelessio.data.WirelessRegistryData;
import com.rs2wirelessio.menu.IoPanelMenu;
import com.rs2wirelessio.menu.OverviewMenu;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.List;

/**
 * NeoForge 1.21.1 极简网络同步数据包集合
 */
public final class ModPayloads {
    private ModPayloads() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("2");
        registrar.playToServer(UpdateIoPanelPayload.TYPE, UpdateIoPanelPayload.STREAM_CODEC, UpdateIoPanelPayload::handle);
        registrar.playToServer(ClearFiltersPayload.TYPE, ClearFiltersPayload.STREAM_CODEC, ClearFiltersPayload::handle);
        registrar.playToServer(UpdateHostChannelPayload.TYPE, UpdateHostChannelPayload.STREAM_CODEC, UpdateHostChannelPayload::handle);
        registrar.playToClient(SyncOverviewPayload.TYPE, SyncOverviewPayload.STREAM_CODEC, SyncOverviewPayload::handle);
    }

    /**
     * 1. 客户端 -> 服务端：实时保存输入/输出面板配置（频道、备注、红石 2 态、白/黑名单、精确/模糊）
     */
    public record UpdateIoPanelPayload(
            String channelName,
            String customName,
            int redstoneOrdinal,
            boolean whitelist,
            boolean fuzzy
    ) implements CustomPacketPayload {
        public static final Type<UpdateIoPanelPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Rs2WirelessIoMod.MOD_ID, "update_io_panel"));

        public static final StreamCodec<RegistryFriendlyByteBuf, UpdateIoPanelPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeUtf(p.channelName, 64);
                            buf.writeUtf(p.customName, 64);
                            buf.writeInt(p.redstoneOrdinal);
                            buf.writeBoolean(p.whitelist);
                            buf.writeBoolean(p.fuzzy);
                        },
                        buf -> new UpdateIoPanelPayload(
                                buf.readUtf(64),
                                buf.readUtf(64),
                                buf.readInt(),
                                buf.readBoolean(),
                                buf.readBoolean()
                        )
                );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(UpdateIoPanelPayload payload, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof IoPanelMenu menu) {
                    menu.applyClientUpdate(
                            payload.channelName,
                            payload.customName,
                            RedstoneMode.byOrdinal(payload.redstoneOrdinal),
                            payload.whitelist,
                            payload.fuzzy
                    );
                }
            });
        }
    }

    /**
     * 2. 客户端 -> 服务端：垃圾桶一键清空 18 格幽灵过滤槽
     */
    public record ClearFiltersPayload() implements CustomPacketPayload {
        public static final Type<ClearFiltersPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Rs2WirelessIoMod.MOD_ID, "clear_filters"));

        public static final StreamCodec<RegistryFriendlyByteBuf, ClearFiltersPayload> STREAM_CODEC =
                StreamCodec.of((buf, p) -> {}, buf -> new ClearFiltersPayload());

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(ClearFiltersPayload payload, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof IoPanelMenu menu) {
                    menu.clearAllFilters();
                    menu.broadcastChanges();
                }
            });
        }
    }

    /**
     * 3. 客户端 -> 服务端：主站面板离开界面时自动保存频道名，并平滑迁移已连面板不掉线
     */
    public record UpdateHostChannelPayload(String newChannel) implements CustomPacketPayload {
        public static final Type<UpdateHostChannelPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Rs2WirelessIoMod.MOD_ID, "update_host_channel"));

        public static final StreamCodec<RegistryFriendlyByteBuf, UpdateHostChannelPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> buf.writeUtf(p.newChannel, 64),
                        buf -> new UpdateHostChannelPayload(buf.readUtf(64))
                );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(UpdateHostChannelPayload payload, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer sp) || !(sp.containerMenu instanceof OverviewMenu menu)) {
                    return;
                }
                if (!menu.canRenameChannel() || menu.getHostPos() == null) {
                    return;
                }
                String trimmed = payload.newChannel == null ? "" : payload.newChannel.trim();
                if (trimmed.isEmpty() || trimmed.equals(menu.getChannelName())) {
                    return;
                }
                MinecraftServer server = sp.server;
                GlobalPos hp = menu.getHostPos();
                ServerLevel level = server.getLevel(hp.dimension());
                if (level != null && level.getBlockEntity(hp.pos()) instanceof HostPanelBlockEntity host) {
                    String oldName = host.getChannelName();
                    if (host.setChannelName(trimmed)) {
                        String updated = host.getChannelName();
                        List<WirelessRegistryData.PanelEntry> oldPanels =
                                WirelessRegistryData.get(server).getPanelsForChannel(oldName, server);
                        for (WirelessRegistryData.PanelEntry e : oldPanels) {
                            ServerLevel pl = server.getLevel(e.pos().dimension());
                            if (pl != null && pl.isLoaded(e.pos().pos())
                                    && pl.getBlockEntity(e.pos().pos()) instanceof IoPanelBlockEntity ioBe) {
                                ioBe.setChannelName(updated);
                                ioBe.forceSyncRegistry(pl);
                            }
                        }
                        menu.setChannelName(updated);
                        sendOverviewSync(sp, server, updated);
                        sp.displayClientMessage(Component.translatable("message.rs2wirelessio.channel_renamed", updated), true);
                    } else {
                        sp.displayClientMessage(Component.translatable("message.rs2wirelessio.channel_rename_failed"), true);
                    }
                }
            });
        }
    }

    /**
     * 4. 服务端 -> 客户端：同步主站总览快照列表
     */
    public record SyncOverviewPayload(
            String channelName,
            List<WirelessRegistryData.PanelEntry> entries
    ) implements CustomPacketPayload {
        public static final Type<SyncOverviewPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Rs2WirelessIoMod.MOD_ID, "sync_overview"));

        public static final StreamCodec<RegistryFriendlyByteBuf, SyncOverviewPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeUtf(p.channelName, 64);
                            OverviewMenu.writeSnapshot(buf, p.entries);
                        },
                        buf -> new SyncOverviewPayload(buf.readUtf(64), OverviewMenu.readSnapshot(buf))
                );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(SyncOverviewPayload payload, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (ctx.player().containerMenu instanceof OverviewMenu menu) {
                    menu.updateEntries(payload.channelName, payload.entries);
                }
            });
        }
    }

    public static void sendOverviewSync(ServerPlayer player, MinecraftServer server, String channel) {
        List<WirelessRegistryData.PanelEntry> list = WirelessRegistryData.get(server).getPanelsForChannel(channel, server);
        PacketDistributor.sendToPlayer(player, new SyncOverviewPayload(channel, list));
    }
}
