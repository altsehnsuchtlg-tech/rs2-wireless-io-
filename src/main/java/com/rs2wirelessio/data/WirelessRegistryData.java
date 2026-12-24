package com.rs2wirelessio.data;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * 存档级无线频道与面板全局注册表（挂在主世界 Overworld SavedData 中）。
 * 负责维护：
 * 1. 频道名 -> 无线主站面板全局位置
 * 2. 所有已放置无线输入/输出面板的摘要快照（供主站总览界面实时展示）
 */
public class WirelessRegistryData extends SavedData {
    private static final String DATA_NAME = "rs2wirelessio_registry";

    public record PanelEntry(
            GlobalPos pos,
            boolean importer,
            String channel,
            String displayName,
            PanelStatus status,
            String statusReason,
            boolean paused,
            boolean whitelist,
            int minKeep,
            int maxTarget,
            List<String> filterPreview
    ) {
        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("dim", pos.dimension().location().toString());
            tag.putLong("pos", pos.pos().asLong());
            tag.putBoolean("importer", importer);
            tag.putString("channel", channel);
            tag.putString("name", displayName);
            tag.putInt("status", status.ordinal());
            tag.putString("reason", statusReason);
            tag.putBoolean("paused", paused);
            tag.putBoolean("whitelist", whitelist);
            tag.putInt("minKeep", minKeep);
            tag.putInt("maxTarget", maxTarget);
            ListTag previewList = new ListTag();
            for (String s : filterPreview) {
                CompoundTag item = new CompoundTag();
                item.putString("v", s);
                previewList.add(item);
            }
            tag.put("preview", previewList);
            return tag;
        }

        public static PanelEntry load(CompoundTag tag) {
            ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(tag.getString("dim")));
            BlockPos bp = BlockPos.of(tag.getLong("pos"));
            List<String> preview = new ArrayList<>();
            ListTag previewList = tag.getList("preview", Tag.TAG_COMPOUND);
            for (int i = 0; i < previewList.size(); i++) {
                preview.add(previewList.getCompound(i).getString("v"));
            }
            return new PanelEntry(
                    GlobalPos.of(dim, bp),
                    tag.getBoolean("importer"),
                    tag.getString("channel"),
                    tag.getString("name"),
                    PanelStatus.byOrdinal(tag.getInt("status")),
                    tag.getString("reason"),
                    tag.getBoolean("paused"),
                    tag.getBoolean("whitelist"),
                    tag.getInt("minKeep"),
                    tag.getInt("maxTarget"),
                    preview
            );
        }
    }

    private final Map<String, GlobalPos> channels = new LinkedHashMap<>();
    private final Map<GlobalPos, PanelEntry> panels = new LinkedHashMap<>();

    public static WirelessRegistryData get(MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        return overworld.getDataStorage().computeIfAbsent(
                new Factory<>(WirelessRegistryData::new, WirelessRegistryData::load),
                DATA_NAME
        );
    }

    public static WirelessRegistryData load(CompoundTag tag, HolderLookup.Provider registries) {
        WirelessRegistryData data = new WirelessRegistryData();
        ListTag chList = tag.getList("channels", Tag.TAG_COMPOUND);
        for (int i = 0; i < chList.size(); i++) {
            CompoundTag c = chList.getCompound(i);
            String name = c.getString("name");
            ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(c.getString("dim")));
            BlockPos bp = BlockPos.of(c.getLong("pos"));
            if (!name.isBlank()) {
                data.channels.put(name, GlobalPos.of(dim, bp));
            }
        }
        ListTag pList = tag.getList("panels", Tag.TAG_COMPOUND);
        for (int i = 0; i < pList.size(); i++) {
            PanelEntry entry = PanelEntry.load(pList.getCompound(i));
            data.panels.put(entry.pos(), entry);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag chList = new ListTag();
        for (Map.Entry<String, GlobalPos> e : channels.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putString("name", e.getKey());
            c.putString("dim", e.getValue().dimension().location().toString());
            c.putLong("pos", e.getValue().pos().asLong());
            chList.add(c);
        }
        tag.put("channels", chList);

        ListTag pList = new ListTag();
        for (PanelEntry entry : panels.values()) {
            pList.add(entry.save());
        }
        tag.put("panels", pList);
        return tag;
    }

    /**
     * 为新放置的主站分配不重名的默认频道名（例如“主仓库”“主仓库-2”）
     */
    public String allocateDefaultChannelName() {
        String base = "主仓库";
        if (!channels.containsKey(base)) {
            return base;
        }
        for (int i = 2; i < 1000; i++) {
            String candidate = base + "-" + i;
            if (!channels.containsKey(candidate)) {
                return candidate;
            }
        }
        return base + "-" + System.currentTimeMillis();
    }

    public boolean registerHost(String oldChannel, String newChannel, GlobalPos pos) {
        String trimmed = newChannel == null ? "" : newChannel.trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        // 若目标频道已被其他位置的主站占用，则拒绝重名覆盖
        GlobalPos existing = channels.get(trimmed);
        if (existing != null && !existing.equals(pos)) {
            return false;
        }
        if (oldChannel != null && !oldChannel.isBlank()) {
            GlobalPos oldPos = channels.get(oldChannel);
            if (pos.equals(oldPos)) {
                channels.remove(oldChannel);
            }
        }
        channels.put(trimmed, pos);
        setDirty();
        return true;
    }

    public void unregisterHost(String channel, GlobalPos pos) {
        if (channel == null || channel.isBlank()) {
            return;
        }
        GlobalPos existing = channels.get(channel);
        if (pos.equals(existing)) {
            channels.remove(channel);
            setDirty();
        }
    }

    @Nullable
    public GlobalPos getHostPos(String channel) {
        if (channel == null || channel.isBlank()) {
            return null;
        }
        return channels.get(channel);
    }

    public List<String> getAllChannelNames() {
        return new ArrayList<>(channels.keySet());
    }

    public void updatePanel(PanelEntry entry) {
        PanelEntry old = panels.get(entry.pos());
        if (!Objects.equals(old, entry)) {
            panels.put(entry.pos(), entry);
            setDirty();
        }
    }

    public void removePanel(GlobalPos pos) {
        if (panels.remove(pos) != null) {
            setDirty();
        }
    }

    /**
     * 返回指定频道下的全部面板（并顺便过滤离线状态标注）
     */
    public List<PanelEntry> getPanelsForChannel(String channel, MinecraftServer server) {
        List<PanelEntry> result = new ArrayList<>();
        if (channel == null || channel.isBlank()) {
            return result;
        }
        for (PanelEntry e : panels.values()) {
            if (!channel.equals(e.channel())) {
                continue;
            }
            ServerLevel targetLevel = server.getLevel(e.pos().dimension());
            boolean loaded = targetLevel != null && targetLevel.isLoaded(e.pos().pos());
            if (!loaded) {
                result.add(new PanelEntry(
                        e.pos(), e.importer(), e.channel(), e.displayName(),
                        PanelStatus.ERROR, "面板区块未加载", e.paused(),
                        e.whitelist(), e.minKeep(), e.maxTarget(), e.filterPreview()
                ));
            } else {
                result.add(e);
            }
        }
        result.sort(Comparator.comparing(PanelEntry::importer).reversed().thenComparing(PanelEntry::displayName));
        return result;
    }
}
