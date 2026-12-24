package com.rs2wirelessio.client;

import com.rs2wirelessio.data.PanelStatus;
import com.rs2wirelessio.data.WirelessRegistryData;
import com.rs2wirelessio.menu.OverviewMenu;
import com.rs2wirelessio.network.ModPayloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/**
 * 无线主站总览界面（纯看板逻辑版：无多余按钮、离开自动保存频道名；周末再替换为精绘 PNG 贴图）
 */
public class OverviewScreen extends AbstractContainerScreen<OverviewMenu> {
    private static final int ROW_HEIGHT = 28;
    private static final int VISIBLE_ROWS = 5;

    private EditBox channelBox;
    private int scrollOffset = 0;

    public OverviewScreen(OverviewMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 240;
        this.imageHeight = 186;
    }

    @Override
    protected void init() {
        super.init();
        int x = leftPos;
        int y = topPos;

        if (menu.canRenameChannel()) {
            channelBox = new EditBox(font, x + 38, y + 6, 190, 15, Component.literal("频道名"));
            channelBox.setMaxLength(32);
            channelBox.setValue(menu.getChannelName());
            addRenderableWidget(channelBox);
        }
    }

    @Override
    public void onClose() {
        // 离开界面即自动保存主站频道名（无需点击保存按钮）
        if (menu.canRenameChannel() && channelBox != null) {
            String trimmed = channelBox.getValue().trim();
            if (!trimmed.isEmpty() && !trimmed.equals(menu.getChannelName())) {
                PacketDistributor.sendToServer(new ModPayloads.UpdateHostChannelPayload(trimmed));
            }
        }
        super.onClose();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int maxScroll = Math.max(0, menu.getEntries().size() - VISIBLE_ROWS);
        if (scrollY < 0) {
            scrollOffset = Math.min(maxScroll, scrollOffset + 1);
        } else if (scrollY > 0) {
            scrollOffset = Math.max(0, scrollOffset - 1);
        }
        return true;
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

        // 临时结构框架（周末替换为精绘 Create 风格 PNG 贴图）
        g.fill(x, y, x + imageWidth, y + imageHeight, 0xFF232220);
        g.fill(x + 1, y + 1, x + imageWidth - 1, y + 26, 0xFF687D96);
        g.fill(x + 1, y + 26, x + imageWidth - 1, y + imageHeight - 1, 0xFFB5A188);

        List<WirelessRegistryData.PanelEntry> list = menu.getEntries();
        if (list.isEmpty()) {
            g.drawCenteredString(font, "当前频道暂无已连接的无线面板", x + imageWidth / 2, y + 96, 0xFF4A4036);
            return;
        }

        int cx = x + 10;
        int cw = imageWidth - 20;
        int cy = y + 34;
        for (int i = 0; i < VISIBLE_ROWS; i++) {
            int idx = scrollOffset + i;
            if (idx >= list.size()) {
                break;
            }
            WirelessRegistryData.PanelEntry e = list.get(idx);
            int ry = cy + i * (ROW_HEIGHT + 2);

            g.fill(cx, ry, cx + cw, ry + ROW_HEIGHT, 0xFF3D342C);
            g.fill(cx + 1, ry + 1, cx + cw - 1, ry + ROW_HEIGHT - 1, 0xFFF4EFE2);

            // 三色状态灯（绿=工作 / 黄=红石停止 / 红=异常）
            g.fill(cx + 6, ry + 10, cx + 14, ry + 18, 0xFF4A4036);
            g.fill(cx + 7, ry + 11, cx + 13, ry + 17, e.status().getColorArgb());

            // [输入] / [输出] 明确徽章
            int badgeBg = e.importer() ? 0xFF5E86AD : 0xFFCC8E35;
            g.fill(cx + 19, ry + 7, cx + 45, ry + 21, 0xFF3A312A);
            g.fill(cx + 20, ry + 8, cx + 44, ry + 20, badgeBg);
            g.drawString(font, e.importer() ? "输入" : "输出", cx + 22, ry + 10, 0xFFFFFFFF, false);

            // 面板名称 + 状态/过滤简明说明
            String name = e.displayName();
            if (name.length() > 14) {
                name = name.substring(0, 14) + "..";
            }
            g.drawString(font, name, cx + 50, ry + 5, 0xFF2E2620, false);

            String sub;
            int subColor = 0xFF5C5248;
            if (e.status() == PanelStatus.ERROR) {
                sub = "异常: " + e.statusReason();
                subColor = 0xFFB83232;
            } else if (e.status() == PanelStatus.PAUSED) {
                sub = e.statusReason();
                subColor = 0xFF9E7412;
            } else if (e.filterPreview().isEmpty()) {
                sub = e.whitelist() ? "白名单为空" : "黑名单留空 · 全部";
            } else {
                sub = (e.whitelist() ? "白: " : "黑: ") + String.join(", ", e.filterPreview());
            }
            if (sub.length() > 22) {
                sub = sub.substring(0, 22) + "..";
            }
            g.drawString(font, sub, cx + 50, ry + 16, subColor, false);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, "频道", 10, 10, 0xFFF2F0EC, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}
