package com.rs2wirelessio.network;

import com.rs2wirelessio.Rs2WirelessIoMod;
import com.rs2wirelessio.block.HostPanelBlockEntity;
import com.rs2wirelessio.block.IoPanelBlockEntity;
import com.rs2wirelessio.data.RedstoneMode;
import com.rs2wirelessio.data.WirelessRegistryData;
import com.rs2wirelessio.menu.IoPanelMenu;
import com.rs2wirelessio.menu.OverviewMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * NeoForge 1.21.1 网络同步数据包集合
 */
public final class ModPayloads {
    private ModPayloads() {
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(UpdateIoPanelPayload.TYPE, UpdateIoPanelPayload.STREAM_CODEC, UpdateIoPanelPayload::handle);
        registrar.playToServer(UpdateHostChannelPayload.TYPE, UpdateHostChannelPayload.STREAM_CODEC, UpdateHostChannelPayload::handle);
        registrar.playToServer(OverviewActionPayload.TYPE, OverviewActionPayload.STREAM_CODEC, OverviewActionPayload::handle);
        registrar.playToClient(SyncOverviewPayload.TYPE, SyncOverviewPayload.STREAM_CODEC, SyncOverviewPayload::handle);
    }

    /**
     * 1. 客户端 -> 服务端：保存输入/输出面板配置
     */
    public record UpdateIoPanelPayload(
            String channelName,
            String customName,
            boolean paused,
            int redstoneOrdinal,
            boolean whitelist,
            boolean fuzzy,
            int minKeep,
            int maxTarget
    ) implements CustomPacketPayload {
        public static final Type<UpdateIoPanelPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Rs2WirelessIoMod.MOD_ID, "update_io_panel"));

        public static final StreamCodec<RegistryFriendlyByteBuf, UpdateIoPanelPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeUtf(p.channelName, 64);
                            buf.writeUtf(p.customName, 64);
                            buf.writeBoolean(p.paused);
                            buf.writeInt(p.redstoneOrdinal);
                            buf.writeBoolean(p.whitelist);
                            buf.writeBoolean(p.fuzzy);
                            buf.writeInt(p.minKeep);
                            buf.writeInt(p.maxTarget);
                        },
                        buf -> new UpdateIoPanelPayload(
                                buf.readUtf(64),
                                buf.readUtf(64),
                                buf.readBoolean(),
                                buf.readInt(),
                                buf.readBoolean(),
                                buf.readBoolean(),
                                buf.readInt(),
                                buf.readInt()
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
                            payload.paused,
                            RedstoneMode.byOrdinal(payload.redstoneOrdinal),
                            payload.whitelist,
                            payload.fuzzy,
                            payload.minKeep,
                            payload.maxTarget
                    );
                }
            });
        }
    }

    /**
     * 2. 客户端 -> 服务端：在主站总览中修改主站频道名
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
                MinecraftServer server = sp.server;
                GlobalPos hp = menu.getHostPos();
                ServerLevel level = server.getLevel(hp.dimension());
                if (level != null && level.getBlockEntity(hp.pos()) instanceof HostPanelBlockEntity host) {
                    String oldName = host.getChannelName();
                    if (host.setChannelName(payload.newChannel)) {
                        String updated = host.getChannelName();
                        // 同时自动把原本绑定旧频道名的已加载面板迁到新名字，改名不掉线！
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
     * 3. 客户端 -> 服务端：总览操作（打开总览 / 全部暂停 / 全部启动 / 单块切换暂停 / 远程编辑单块）
     */
    public record OverviewActionPayload(
            int action, // 0=从IO面板切到总览, 1=全部暂停, 2=全部启动, 3=单块切换暂停, 4=远程打开编辑, 5=手动刷新列表
            ResourceKey<Level> targetDim,
            BlockPos targetPos
    ) implements CustomPacketPayload {
        public static final int ACTION_OPEN_OVERVIEW = 0;
        public static final int ACTION_PAUSE_ALL = 1;
        public static final int ACTION_RESUME_ALL = 2;
        public static final int ACTION_TOGGLE_ONE = 3;
        public static final int ACTION_EDIT_ONE = 4;
        public static final int ACTION_REFRESH = 5;

        public static final Type<OverviewActionPayload> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(Rs2WirelessIoMod.MOD_ID, "overview_action"));

        public static final StreamCodec<RegistryFriendlyByteBuf, OverviewActionPayload> STREAM_CODEC =
                StreamCodec.of(
                        (buf, p) -> {
                            buf.writeInt(p.action);
                            buf.writeResourceKey(p.targetDim);
                            buf.writeBlockPos(p.targetPos);
                        },
                        buf -> new OverviewActionPayload(
                                buf.readInt(),
                                buf.readResourceKey(Registries.DIMENSION),
                                buf.readBlockPos()
                        )
                );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        public static void handle(OverviewActionPayload payload, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer sp)) {
                    return;
                }
                MinecraftServer server = sp.server;

                // 从任意输入/输出面板右上角切到总览界面
                if (payload.action == ACTION_OPEN_OVERVIEW && sp.containerMenu instanceof IoPanelMenu ioMenu) {
                    String ch = ioMenu.getChannelName();
                    if (ch.isBlank()) {
                        List<String> all = WirelessRegistryData.get(server).getAllChannelNames();
                        if (!all.isEmpty()) {
                            ch = all.getFirst();
                        }
                    }
                    final String targetCh = ch;
                    GlobalPos hostGp = WirelessRegistryData.get(server).getHostPos(targetCh);
                    GlobalPos safeGp = hostGp != null ? hostGp : ioMenu.getPanelPos();
                    sp.openMenu(new MenuProvider() {
                        @Override
                        public Component getDisplayName() {
                            return Component.translatable("screen.rs2wirelessio.overview.title");
                        }

                        @Nullable
                        @Override
                        public AbstractContainerMenu createMenu(int cid, Inventory inv, Player p) {
                            return new OverviewMenu(cid, inv, false, targetCh, hostGp, server);
                        }
                    }, buf -> {
                        buf.writeBoolean(false);
                        buf.writeUtf(targetCh, 64);
                        buf.writeResourceKey(safeGp.dimension());
                        buf.writeBlockPos(safeGp.pos());
                        OverviewMenu.writeInitialSnapshot(buf, server, targetCh);
                    });
                    return;
                }

                if (!(sp.containerMenu instanceof OverviewMenu ovMenu)) {
                    return;
                }
                String ch = ovMenu.getChannelName();

                switch (payload.action) {
                    case ACTION_PAUSE_ALL, ACTION_RESUME_ALL -> {
                        boolean setPaused = (payload.action == ACTION_PAUSE_ALL);
                        List<WirelessRegistryData.PanelEntry> list =
                                WirelessRegistryData.get(server).getPanelsForChannel(ch, server);
                        for (WirelessRegistryData.PanelEntry e : list) {
                            ServerLevel pl = server.getLevel(e.pos().dimension());
                            if (pl != null && pl.isLoaded(e.pos().pos())
                                    && pl.getBlockEntity(e.pos().pos()) instanceof IoPanelBlockEntity ioBe) {
                                ioBe.setPaused(setPaused);
                                ioBe.forceSyncRegistry(pl);
                            }
                        }
                        sendOverviewSync(sp, server, ch);
                    }
                    case ACTION_TOGGLE_ONE -> {
                        ServerLevel pl = server.getLevel(payload.targetDim);
                        if (pl != null && pl.isLoaded(payload.targetPos)
                                && pl.getBlockEntity(payload.targetPos) instanceof IoPanelBlockEntity ioBe) {
                            ioBe.setPaused(!ioBe.isPaused());
                            ioBe.forceSyncRegistry(pl);
                        }
                        sendOverviewSync(sp, server, ch);
                    }
                    case ACTION_EDIT_ONE -> {
                        ServerLevel pl = server.getLevel(payload.targetDim);
                        if (pl != null && pl.isLoaded(payload.targetPos)
                                && pl.getBlockEntity(payload.targetPos) instanceof IoPanelBlockEntity ioBe) {
                            ioBe.openConfigFor(sp, true);
                        } else {
                            sp.displayClientMessage(Component.translatable("message.rs2wirelessio.chunk_unloaded"), true);
                        }
                    }
                    case ACTION_REFRESH -> sendOverviewSync(sp, server, ch);
                }
            });
        }
    }

    /**
     * 4. 服务端 -> 客户端：实时刷新总览快照列表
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
