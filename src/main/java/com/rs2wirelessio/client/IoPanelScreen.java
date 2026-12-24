package com.rs2wirelessio.client;

import com.rs2wirelessio.data.PanelStatus;
import com.rs2wirelessio.data.RedstoneMode;
import com.rs2wirelessio.menu.IoPanelMenu;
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

import java.util.List;

/**
 * 无线输入 / 输出面板配置界面（对称三栏 RS2 风格，纯程序化绘制高质感面板）
 */
public class IoPanelScreen extends AbstractContainerScreen<IoPanelMenu> {
    private String selectedChannel;
    private boolean paused;
    private RedstoneMode redstoneMode;
    private boolean whitelist;
    private boolean fuzzy;

    private boolean dropdownOpen = false;
    private EditBox nameBox;
    private EditBox minKeepBox;
    private EditBox maxTargetBox;

    private Button channelBtn;
    private Button redstoneBtn;
    private Button pauseBtn;
    private Button fuzzyBtn;
    private Button listModeBtn;

    public IoPanelScreen(IoPanelMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 236;
        this.imageHeight = 188;
        this.inventoryLabelX = IoPanelMenu.INV_X;
        this.inventoryLabelY = IoPanelMenu.INV_Y - 11;

        this.selectedChannel = menu.getChannelName();
        this.paused = menu.isPaused();
        this.redstoneMode = menu.getRedstoneMode();
        this.whitelist = menu.isWhitelist();
        this.fuzzy = menu.isFuzzy();
    }

    @Override
    protected void init() {
        super.init();
        int x = leftPos;
        int y = topPos;

        // 顶部：频道下拉按钮
        channelBtn = addRenderableWidget(Button.builder(getChannelButtonText(), b -> dropdownOpen = !dropdownOpen)
                .bounds(x + 8, y + 20, 82, 18).build());

        // 顶部：备注名输入框
        nameBox = new EditBox(font, x + 94, y + 20, 86, 18, Component.translatable("gui.rs2wirelessio.name"));
        nameBox.setMaxLength(32);
        nameBox.setValue(menu.getCustomName());
        nameBox.setResponder(v -> sendUpdate());
        addRenderableWidget(nameBox);

        // 右上角：总览快捷切换按钮
        addRenderableWidget(Button.builder(Component.translatable("gui.rs2wirelessio.overview"), b -> {
            sendUpdate();
            PacketDistributor.sendToServer(new ModPayloads.OverviewActionPayload(
                    ModPayloads.OverviewActionPayload.ACTION_OPEN_OVERVIEW, Level.OVERWORLD, BlockPos.ZERO));
        }).bounds(x + 184, y + 20, 44, 18).build());

        // 左侧功能按钮列
        redstoneBtn = addRenderableWidget(Button.builder(getRedstoneText(), b -> {
            redstoneMode = redstoneMode.next();
            b.setMessage(getRedstoneText());
            sendUpdate();
        }).bounds(x + 8, y + 44, 42, 16).build());

        pauseBtn = addRenderableWidget(Button.builder(getPauseText(), b -> {
            paused = !paused;
            b.setMessage(getPauseText());
            sendUpdate();
        }).bounds(x + 8, y + 62, 42, 16).build());

        fuzzyBtn = addRenderableWidget(Button.builder(getFuzzyText(), b -> {
            fuzzy = !fuzzy;
            b.setMessage(getFuzzyText());
            sendUpdate();
        }).bounds(x + 8, y + 80, 42, 16).build());

        if (menu.isImporter()) {
            listModeBtn = addRenderableWidget(Button.builder(getListModeText(), b -> {
                whitelist = !whitelist;
                b.setMessage(getListModeText());
                sendUpdate();
            }).bounds(x + 154, y + 66, 74, 18).build());
        } else {
            // 输出面板右侧：防抽空双数字框（替代原 RS2 升级槽）
            minKeepBox = new EditBox(font, x + 156, y + 54, 70, 14, Component.translatable("gui.rs2wirelessio.min_keep"));
            minKeepBox.setFilter(s -> s.isEmpty() || s.matches("\\d+"));
            minKeepBox.setMaxLength(8);
            minKeepBox.setValue(String.valueOf(menu.getMinKeep()));
            minKeepBox.setResponder(v -> sendUpdate());
            addRenderableWidget(minKeepBox);

            maxTargetBox = new EditBox(font, x + 156, y + 80, 70, 14, Component.translatable("gui.rs2wirelessio.max_target"));
            maxTargetBox.setFilter(s -> s.isEmpty() || s.matches("\\d+"));
            maxTargetBox.setMaxLength(8);
            maxTargetBox.setValue(String.valueOf(menu.getMaxTarget()));
            maxTargetBox.setResponder(v -> sendUpdate());
            addRenderableWidget(maxTargetBox);
        }
    }

    private Component getChannelButtonText() {
        String label = selectedChannel.isBlank() ? "选择频道" : selectedChannel;
        if (label.length() > 7) {
            label = label.substring(0, 7) + "..";
        }
        return Component.literal(label + " ▼");
    }

    private Component getRedstoneText() {
        return switch (redstoneMode) {
            case IGNORE -> Component.literal("红石:无");
            case HIGH -> Component.literal("红石:高");
            case LOW -> Component.literal("红石:低");
        };
    }

    private Component getPauseText() {
        return Component.literal(paused ? "已暂停" : "运行中");
    }

    private Component getFuzzyText() {
        return Component.literal(fuzzy ? "模糊:开" : "模糊:关");
    }

    private Component getListModeText() {
        return Component.literal(whitelist ? "白名单" : "黑名单");
    }

    private int parseBox(EditBox box) {
        if (box == null || box.getValue().isBlank()) {
            return 0;
        }
        try {
            return Math.max(0, Integer.parseInt(box.getValue()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void sendUpdate() {
        PacketDistributor.sendToServer(new ModPayloads.UpdateIoPanelPayload(
                selectedChannel,
                nameBox != null ? nameBox.getValue() : "",
                paused,
                redstoneMode.ordinal(),
                whitelist,
                fuzzy,
                parseBox(minKeepBox),
                parseBox(maxTargetBox)
        ));
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        // 输入框聚焦时不让 E 键意外关掉界面
        if ((nameBox != null && nameBox.isFocused())
                || (minKeepBox != null && minKeepBox.isFocused())
                || (maxTargetBox != null && maxTargetBox.isFocused())) {
            if (keyCode == 256) { // ESC
                return super.keyPressed(keyCode, scanCode, modifiers);
            }
            if (nameBox != null && nameBox.isFocused() && nameBox.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
            if (minKeepBox != null && minKeepBox.isFocused() && minKeepBox.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
            if (maxTargetBox != null && maxTargetBox.isFocused() && maxTargetBox.keyPressed(keyCode, scanCode, modifiers)) {
                return true;
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // 处理频道下拉菜单点击
        if (dropdownOpen) {
            List<String> channels = menu.getAvailableChannels();
            int dx = leftPos + 8;
            int dy = topPos + 38;
            int dw = 82;
            int itemH = 15;
            if (!channels.isEmpty() && mouseX >= dx && mouseX <= dx + dw
                    && mouseY >= dy && mouseY <= dy + channels.size() * itemH) {
                int idx = (int) ((mouseY - dy) / itemH);
                if (idx >= 0 && idx < channels.size()) {
                    selectedChannel = channels.get(idx);
                    channelBtn.setMessage(getChannelButtonText());
                    dropdownOpen = false;
                    sendUpdate();
                    return true;
                }
            }
            dropdownOpen = false;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;

        // 主面板底框（精致 RS2 浅灰金属风）
        g.fill(x, y, x + imageWidth, y + imageHeight, 0xFFC6C6C6);
        g.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, 0xFFD2D2D2);
        // 高光与暗边
        g.fill(x, y, x + imageWidth - 1, y + 1, 0xFFFFFFFF);
        g.fill(x, y, x + 1, y + imageHeight - 1, 0xFFFFFFFF);
        g.fill(x + 1, y + imageHeight - 1, x + imageWidth, y + imageHeight, 0xFF555555);
        g.fill(x + imageWidth - 1, y + 1, x + imageWidth, y + imageHeight, 0xFF555555);

        // 顶栏深色标题带
        g.fill(x + 4, y + 4, x + imageWidth - 4, y + 17, 0xFF3A3F47);

        // 中间 9 格幽灵过滤槽背景
        for (int i = 0; i < IoPanelMenu.FILTER_COUNT; i++) {
            int row = i / 5;
            int col = i % 5;
            int sx = x + IoPanelMenu.FILTER_X + col * 18 + (row == 1 ? 9 : 0) - 1;
            int sy = y + IoPanelMenu.FILTER_Y + row * 18 - 1;
            drawSlotBg(g, sx, sy);
        }

        // 玩家背包槽位背景
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlotBg(g, x + IoPanelMenu.INV_X + col * 18 - 1, y + IoPanelMenu.INV_Y + row * 18 - 1);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawSlotBg(g, x + IoPanelMenu.INV_X + col * 18 - 1, y + IoPanelMenu.INV_Y + 58 - 1);
        }

        // 右栏状态区域背景框
        g.fill(x + 152, y + 42, x + 230, y + 98, 0xFFB8BCC2);
        g.fill(x + 153, y + 43, x + 229, y + 97, 0xFFE2E4E8);
    }

    private void drawSlotBg(GuiGraphics g, int sx, int sy) {
        g.fill(sx, sy, sx + 18, sy + 18, 0xFF8B8B8B);
        g.fill(sx, sy, sx + 17, sy + 1, 0xFF373737);
        g.fill(sx, sy, sx + 1, sy + 17, 0xFF373737);
        g.fill(sx + 1, sy + 17, sx + 18, sy + 18, 0xFFFFFFFF);
        g.fill(sx + 17, sy + 1, sx + 18, sy + 18, 0xFFFFFFFF);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // 顶部白字标题
        g.drawString(font, title, 8, 7, 0xFFFFFFFF, false);

        // 右上状态灯圆点 + 状态中文
        PanelStatus st = paused ? PanelStatus.PAUSED : menu.getStatus();
        String reason = paused ? "手动暂停" : menu.getStatusReason();
        g.fill(130, 7, 136, 13, st.getColorArgb());
        g.drawString(font, reason, 140, 7, 0xFFEAEAEA, false);

        // 过滤提示小标题
        g.drawString(font, "过滤 (左放右清)", 56, 39, 0xFF404040, false);

        if (!menu.isImporter()) {
            g.drawString(font, "硬盘最少保留:", 156, 44, 0xFF303030, false);
            g.drawString(font, "目标最多存放:", 156, 70, 0xFF303030, false);
        } else {
            g.drawString(font, "留空+黑名单", 156, 46, 0xFF404040, false);
            g.drawString(font, "= 全部吸回", 156, 56, 0xFF404040, false);
        }

        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFF404040, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);

        // 最顶层绘制频道下拉列表
        if (dropdownOpen) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 300);
            List<String> channels = menu.getAvailableChannels();
            int dx = leftPos + 8;
            int dy = topPos + 38;
            int dw = 82;
            int itemH = 15;
            if (channels.isEmpty()) {
                g.fill(dx, dy, dx + dw, dy + itemH, 0xEE22252A);
                g.drawString(font, "暂无主站频道", dx + 4, dy + 4, 0xFFFF7777, false);
            } else {
                int totalH = channels.size() * itemH;
                g.fill(dx - 1, dy - 1, dx + dw + 1, dy + totalH + 1, 0xFF000000);
                for (int i = 0; i < channels.size(); i++) {
                    int iy = dy + i * itemH;
                    boolean hover = mouseX >= dx && mouseX <= dx + dw && mouseY >= iy && mouseY < iy + itemH;
                    g.fill(dx, iy, dx + dw, iy + itemH, hover ? 0xFF4B6EAF : 0xFF2B2F36);
                    g.drawString(font, channels.get(i), dx + 4, iy + 4, 0xFFFFFFFF, false);
                }
            }
            g.pose().popPose();
        }
    }
}
