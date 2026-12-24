package com.rs2wirelessio.client;

import com.rs2wirelessio.data.PanelStatus;
import com.rs2wirelessio.data.WirelessRegistryData;
import com.rs2wirelessio.menu.OverviewMenu;
import com.rs2wirelessio.network.ModPayloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * 无线主站总览界面：
 * - 顶部支持修改主站频道名、全部暂停/启动、仅看异常筛选
 * - 列表实时显示当前频道下全部输入/输出面板的三色状态灯、过滤摘要与快捷暂停/远程编辑按钮
 */
public class OverviewScreen extends AbstractContainerScreen<OverviewMenu> {
    private static final int ROW_HEIGHT = 24;
    private static final int VISIBLE_ROWS = 6;

    private EditBox channelBox;
    private boolean onlyErrors = false;
    private int scrollOffset = 0;

    public OverviewScreen(OverviewMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 310;
        this.imageHeight = 200;
    }

    @Override
    protected void init() {
        super.init();
        int x = leftPos;
        int y = topPos;

        if (menu.canRenameChannel()) {
            channelBox = new EditBox(font, x + 52, y + 22, 86, 16, Component.literal("频道名"));
            channelBox.setMaxLength(32);
            channelBox.setValue(menu.getChannelName());
            addRenderableWidget(channelBox);

            addRenderableWidget(Button.builder(Component.literal("保存"), b -> {
                if (channelBox != null && !channelBox.getValue().isBlank()) {
                    PacketDistributor.sendToServer(new ModPayloads.UpdateHostChannelPayload(channelBox.getValue().trim()));
                }
            }).bounds(x + 141, y + 21, 32, 18).build());
        }

        // 顶部快捷群控按钮
        addRenderableWidget(Button.builder(Component.literal("全暂停"), b ->
                PacketDistributor.sendToServer(new ModPayloads.OverviewActionPayload(
                        ModPayloads.OverviewActionPayload.ACTION_PAUSE_ALL, Level.OVERWORLD, BlockPos.ZERO))
        ).bounds(x + 178, y + 21, 40, 18).build());

        addRenderableWidget(Button.builder(Component.literal("全启动"), b ->
                PacketDistributor.sendToServer(new ModPayloads.OverviewActionPayload(
                        ModPayloads.OverviewActionPayload.ACTION_RESUME_ALL, Level.OVERWORLD, BlockPos.ZERO))
        ).bounds(x + 220, y + 21, 40, 18).build());

        addRenderableWidget(Button.builder(Component.literal("仅异常"), b -> {
            onlyErrors = !onlyErrors;
            scrollOffset = 0;
            b.setMessage(Component.literal(onlyErrors ? "看全部" : "仅异常"));
        }).bounds(x + 262, y + 21, 40, 18).build());
    }

    private List<WirelessRegistryData.PanelEntry> getFilteredEntries() {
        List<WirelessRegistryData.PanelEntry> all = menu.getEntries();
        if (!onlyErrors) {
            return all;
        }
        List<WirelessRegistryData.PanelEntry> res = new ArrayList<>();
        for (WirelessRegistryData.PanelEntry e : all) {
            if (e.status() == PanelStatus.ERROR) {
                res.add(e);
            }
        }
        return res;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        List<WirelessRegistryData.PanelEntry> list = getFilteredEntries();
        int maxScroll = Math.max(0, list.size() - VISIBLE_ROWS);
        if (scrollY < 0) {
            scrollOffset = Math.min(maxScroll, scrollOffset + 1);
        } else if (scrollY > 0) {
            scrollOffset = Math.max(0, scrollOffset - 1);
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            List<WirelessRegistryData.PanelEntry> list = getFilteredEntries();
            int listX = leftPos + 8;
            int listY = topPos + 45;
            for (int i = 0; i < VISIBLE_ROWS; i++) {
                int idx = scrollOffset + i;
                if (idx >= list.size()) {
                    break;
                }
                int ry = listY + i * ROW_HEIGHT;
                WirelessRegistryData.PanelEntry e = list.get(idx);

                // [暂停/启动] 按钮热区
                int btnPauseX = listX + 224;
                if (mouseX >= btnPauseX && mouseX <= btnPauseX + 32 && mouseY >= ry + 3 && mouseY <= ry + 19) {
                    PacketDistributor.sendToServer(new ModPayloads.OverviewActionPayload(
                            ModPayloads.OverviewActionPayload.ACTION_TOGGLE_ONE,
                            e.pos().dimension(), e.pos().pos()));
                    return true;
                }

                // [编辑] 按钮热区
                int btnEditX = listX + 259;
                if (mouseX >= btnEditX && mouseX <= btnEditX + 32 && mouseY >= ry + 3 && mouseY <= ry + 19) {
                    PacketDistributor.sendToServer(new ModPayloads.OverviewActionPayload(
                            ModPayloads.OverviewActionPayload.ACTION_EDIT_ONE,
                            e.pos().dimension(), e.pos().pos()));
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (channelBox != null && channelBox.isFocused()) {
            if (keyCode == 256) {
                return super.keyPressed(keyCode, scanCode, modifiers);
            }
            return channelBox.keyPressed(keyCode, scanCode, modifiers) || true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;

        // 外框
        g.fill(x, y, x + imageWidth, y + imageHeight, 0xFFC6C6C6);
        g.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, 0xFFD2D2D2);
        g.fill(x, y, x + imageWidth - 1, y + 1, 0xFFFFFFFF);
        g.fill(x, y, x + 1, y + imageHeight - 1, 0xFFFFFFFF);
        g.fill(x + 1, y + imageHeight - 1, x + imageWidth, y + imageHeight, 0xFF555555);
        g.fill(x + imageWidth - 1, y + 1, x + imageWidth, y + imageHeight, 0xFF555555);

        // 顶部深色标题条
        g.fill(x + 4, y + 4, x + imageWidth - 4, y + 17, 0xFF3A3F47);

        // 列表容器背景
        int listX = x + 8;
        int listY = y + 44;
        int listW = imageWidth - 16;
        int listH = VISIBLE_ROWS * ROW_HEIGHT + 2;
        g.fill(listX, listY, listX + listW, listY + listH, 0xFF2B2F36);

        List<WirelessRegistryData.PanelEntry> list = getFilteredEntries();
        if (list.isEmpty()) {
            g.drawCenteredString(font, "当前频道暂无已连接的无线面板", listX + listW / 2, listY + 60, 0xFFAAAAAA);
            return;
        }

        for (int i = 0; i < VISIBLE_ROWS; i++) {
            int idx = scrollOffset + i;
            if (idx >= list.size()) {
                break;
            }
            WirelessRegistryData.PanelEntry e = list.get(idx);
            int ry = listY + 1 + i * ROW_HEIGHT;
            g.fill(listX + 1, ry, listX + listW - 1, ry + ROW_HEIGHT - 1, i % 2 == 0 ? 0xFF343A44 : 0xFF2F353F);

            // 状态圆点（绿/黄/红）
            g.fill(listX + 5, ry + 8, listX + 12, ry + 15, e.status().getColorArgb());

            // [入]/[出] 彩色标签
            int tagColor = e.importer() ? 0xFF2D8CFF : 0xFFE67E22;
            g.fill(listX + 16, ry + 5, listX + 34, ry + 18, tagColor);
            g.drawString(font, e.importer() ? "入" : "出", listX + 21, ry + 8, 0xFFFFFFFF, false);

            // 名称（截断防溢出）
            String name = e.displayName();
            if (name.length() > 12) {
                name = name.substring(0, 12) + "..";
            }
            g.drawString(font, name, listX + 38, ry + 3, 0xFFFFFFFF, false);

            // 第二行：状态或过滤摘要
            String sub;
            int subColor = 0xFFB8C4D4;
            if (e.status() == PanelStatus.ERROR) {
                sub = "异常: " + e.statusReason();
                subColor = 0xFFFF7875;
            } else if (e.status() == PanelStatus.PAUSED) {
                sub = e.statusReason();
                subColor = 0xFFF2C94C;
            } else if (e.importer()) {
                sub = e.filterPreview().isEmpty()
                        ? (e.whitelist() ? "白名单为空" : "全部物品/流体")
                        : (e.whitelist() ? "白:" : "黑:") + String.join(",", e.filterPreview());
            } else {
                String fText = e.filterPreview().isEmpty() ? "未设过滤" : String.join(",", e.filterPreview());
                String lim = (e.minKeep() > 0 || e.maxTarget() > 0)
                        ? (" 留" + e.minKeep() + "/限" + e.maxTarget())
                        : "";
                sub = fText + lim;
            }
            if (sub.length() > 26) {
                sub = sub.substring(0, 26) + "..";
            }
            g.drawString(font, sub, listX + 38, ry + 13, subColor, false);

            // [暂停/启动] 按钮
            int btnPauseX = listX + 224;
            boolean hoverPause = mouseX >= btnPauseX && mouseX <= btnPauseX + 32 && mouseY >= ry + 3 && mouseY <= ry + 19;
            g.fill(btnPauseX, ry + 3, btnPauseX + 32, ry + 19, hoverPause ? 0xFF637694 : 0xFF4A5568);
            g.drawCenteredString(font, e.paused() ? "启动" : "暂停", btnPauseX + 16, ry + 7, 0xFFFFFFFF);

            // [编辑] 按钮
            int btnEditX = listX + 259;
            boolean hoverEdit = mouseX >= btnEditX && mouseX <= btnEditX + 32 && mouseY >= ry + 3 && mouseY <= ry + 19;
            g.fill(btnEditX, ry + 3, btnEditX + 32, ry + 19, hoverEdit ? 0xFF4B83C3 : 0xFF3B6998);
            g.drawCenteredString(font, "编辑", btnEditX + 16, ry + 7, 0xFFFFFFFF);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 8, 7, 0xFFFFFFFF, false);
        g.drawString(font, "频道:", 10, 26, 0xFF303030, false);
        if (!menu.canRenameChannel()) {
            g.drawString(font, menu.getChannelName().isBlank() ? "(未绑定)" : menu.getChannelName(), 44, 26, 0xFF1F4E79, false);
        }
        int total = getFilteredEntries().size();
        g.drawString(font, "共 " + total + " 块面板（滚轮翻页）", 10, 190 - 2, 0xFF404040, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}
