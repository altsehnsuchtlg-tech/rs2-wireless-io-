package com.rs2wirelessio.client;

import com.rs2wirelessio.data.RedstoneMode;
import com.rs2wirelessio.menu.IoPanelMenu;
import com.rs2wirelessio.network.ModPayloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Create（机械动力）风格无线输入 / 输出面板界面：
 * - 上下分离双框：上方黄铜镶边深青灰机械板（194x96），下方独立浅米灰玩家背包托盘（176x88）
 * - 无冗余标题栏，2x9 = 18 格过滤槽与下方 9 列玩家背包垂直像素对齐
 * - 底部全部采用 18x18 纯像素图标按钮 + 悬停中文说明，输出面板采用无多余汉字的双数字框（支持滚轮调数）
 */
public class IoPanelScreen extends AbstractContainerScreen<IoPanelMenu> {
    private static final int TOP_W = 194;
    private static final int TOP_H = 96;
    private static final int GAP = 5;
    private static final int INV_TRAY_W = 176;
    private static final int INV_TRAY_H = 88;

    private String selectedChannel;
    private RedstoneMode redstoneMode;
    private boolean whitelist;
    private boolean fuzzy;

    private boolean dropdownOpen = false;
    private EditBox nameBox;
    private EditBox minKeepBox;
    private EditBox maxTargetBox;
    private Button channelBtn;

    public IoPanelScreen(IoPanelMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = TOP_W;
        this.imageHeight = TOP_H + GAP + INV_TRAY_H;
        this.selectedChannel = menu.getChannelName();
        this.redstoneMode = menu.getRedstoneMode();
        this.whitelist = menu.isWhitelist();
        this.fuzzy = menu.isFuzzy();
    }

    @Override
    protected void init() {
        super.init();
        int x = leftPos;
        int y = topPos;

        // 顶部控制条（紧凑无废标题行）：频道下拉 + 备注名 + 总览
        channelBtn = addRenderableWidget(Button.builder(getChannelButtonText(), b -> dropdownOpen = !dropdownOpen)
                .bounds(x + 8, y + 8, 62, 16).build());

        nameBox = new EditBox(font, x + 74, y + 8, 76, 16, Component.literal("备注名"));
        nameBox.setMaxLength(32);
        nameBox.setValue(menu.getCustomName());
        nameBox.setResponder(v -> sendUpdate());
        addRenderableWidget(nameBox);

        addRenderableWidget(Button.builder(Component.literal("总览"), b -> {
            sendUpdate();
            PacketDistributor.sendToServer(new ModPayloads.OverviewActionPayload(
                    ModPayloads.OverviewActionPayload.ACTION_OPEN_OVERVIEW, Level.OVERWORLD, BlockPos.ZERO));
        }).bounds(x + 154, y + 8, 32, 16).build());

        // 底部 Create 风格 18x18 纯图标工具条 (y + 71)
        int by = y + 71;

        // 图标 1：红石 / 启停 4 态循环
        addRenderableWidget(new PixelIconButton(
                x + 16, by,
                () -> {
                    redstoneMode = redstoneMode.next();
                    sendUpdate();
                },
                (g, bx, by0) -> drawRedstoneIcon(g, bx, by0, redstoneMode),
                () -> switch (redstoneMode) {
                    case IGNORE -> Component.literal("红石模式：忽略信号（常开运行）");
                    case HIGH -> Component.literal("红石模式：高电平运行（通电开启）");
                    case LOW -> Component.literal("红石模式：低电平运行（通电暂停）");
                    case DISABLED -> Component.literal("状态：手动暂停（黄灯停机）");
                }
        ));

        // 图标 2：精确 / 模糊 NBT 匹配
        addRenderableWidget(new PixelIconButton(
                x + 37, by,
                () -> {
                    fuzzy = !fuzzy;
                    sendUpdate();
                },
                (g, bx, by0) -> drawFuzzyIcon(g, bx, by0, fuzzy),
                () -> Component.literal(fuzzy ? "匹配模式：模糊匹配（忽略耐久/NBT）" : "匹配模式：精确匹配（严格对比NBT）")
        ));

        if (menu.isImporter()) {
            // 输入面板图标 3：白 / 黑名单切换
            addRenderableWidget(new PixelIconButton(
                    x + 58, by,
                    () -> {
                        whitelist = !whitelist;
                        sendUpdate();
                    },
                    (g, bx, by0) -> drawListModeIcon(g, bx, by0, whitelist),
                    () -> Component.literal(whitelist ? "过滤名单：白名单（仅吸取格子内物品）" : "过滤名单：黑名单（留空则全部吸回）")
            ));
        } else {
            // 输出面板：两个干净的纯数字框（不写丑字，悬停显示中文说明，支持鼠标滚轮快速调数！）
            minKeepBox = new EditBox(font, x + 64, by + 1, 44, 16, Component.literal("硬盘保留"));
            minKeepBox.setFilter(s -> s.isEmpty() || s.matches("\\d+"));
            minKeepBox.setMaxLength(7);
            minKeepBox.setValue(String.valueOf(menu.getMinKeep()));
            minKeepBox.setResponder(v -> sendUpdate());
            addRenderableWidget(minKeepBox);

            maxTargetBox = new EditBox(font, x + 112, by + 1, 44, 16, Component.literal("目标上限"));
            maxTargetBox.setFilter(s -> s.isEmpty() || s.matches("\\d+"));
            maxTargetBox.setMaxLength(7);
            maxTargetBox.setValue(String.valueOf(menu.getMaxTarget()));
            maxTargetBox.setResponder(v -> sendUpdate());
            addRenderableWidget(maxTargetBox);
        }

        // 右下角：Create 标志性手绘绿勾确认按钮 [✓]
        addRenderableWidget(new PixelIconButton(
                x + 160, by,
                () -> {
                    sendUpdate();
                    onClose();
                },
                this::drawConfirmIcon,
                () -> Component.literal("保存并关闭"),
                0xFF3E7C4B, 0xFF53A064
        ));
    }

    private Component getChannelButtonText() {
        String label = selectedChannel.isBlank() ? "选频道" : selectedChannel;
        if (label.length() > 5) {
            label = label.substring(0, 5) + "..";
        }
        return Component.literal(label + " ▼");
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
                redstoneMode == RedstoneMode.DISABLED,
                redstoneMode.ordinal(),
                whitelist,
                fuzzy,
                parseBox(minKeepBox),
                parseBox(maxTargetBox)
        ));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        // 鼠标悬停在两个数字框上时支持 Create 手感滚轮调数（普通±1 / Shift±16 / Ctrl±64）
        int step = Screen.hasControlDown() ? 64 : (Screen.hasShiftDown() ? 16 : 1);
        int delta = scrollY > 0 ? step : -step;
        if (adjustBoxOnScroll(minKeepBox, mouseX, mouseY, delta)) {
            return true;
        }
        if (adjustBoxOnScroll(maxTargetBox, mouseX, mouseY, delta)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private boolean adjustBoxOnScroll(EditBox box, double mx, double my, int delta) {
        if (box == null) {
            return false;
        }
        if (mx >= box.getX() && mx <= box.getX() + box.getWidth()
                && my >= box.getY() && my <= box.getY() + box.getHeight()) {
            int next = Math.max(0, parseBox(box) + delta);
            box.setValue(String.valueOf(next));
            sendUpdate();
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((nameBox != null && nameBox.isFocused())
                || (minKeepBox != null && minKeepBox.isFocused())
                || (maxTargetBox != null && maxTargetBox.isFocused())) {
            if (keyCode == 256) {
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
        if (dropdownOpen) {
            List<String> channels = menu.getAvailableChannels();
            int dx = leftPos + 8;
            int dy = topPos + 25;
            int dw = 78;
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

        // 1. 上方 Create 黄铜镶边深青灰机械操作台（194x96）
        drawCreateFrame(g, x, y, TOP_W, TOP_H);

        // 2x9 过滤槽深底衬框与 18 个暗槽位
        int fx = x + IoPanelMenu.FILTER_X - 1;
        int fy = y + IoPanelMenu.FILTER_Y - 1;
        g.fill(fx - 2, fy - 2, fx + 162 + 2, fy + 36 + 2, 0xFF252A32);
        for (int i = 0; i < IoPanelMenu.FILTER_COUNT; i++) {
            int row = i / 9;
            int col = i % 9;
            drawDarkSlot(g, fx + col * 18, fy + row * 18);
        }

        // 输出面板两个数字框的黄铜外高亮边（无文字标签，精致清爽）
        if (!menu.isImporter() && minKeepBox != null && maxTargetBox != null) {
            drawBrassInputFrame(g, minKeepBox);
            drawBrassInputFrame(g, maxTargetBox);
        }

        // 2. 下方独立浅米灰玩家背包托盘（176x88，间隔 5px 透明带）
        int ix = x + 9;
        int iy = y + TOP_H + GAP;
        drawInvTray(g, ix, iy, INV_TRAY_W, INV_TRAY_H);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawLightSlot(g, x + IoPanelMenu.INV_X + col * 18 - 1, y + IoPanelMenu.INV_Y + row * 18 - 1);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawLightSlot(g, x + IoPanelMenu.INV_X + col * 18 - 1, y + IoPanelMenu.INV_Y + 58 - 1);
        }
    }

    private void drawBrassInputFrame(GuiGraphics g, EditBox box) {
        int bx = box.getX() - 1;
        int by = box.getY() - 1;
        int bw = box.getWidth() + 2;
        int bh = box.getHeight() + 2;
        g.fill(bx, by, bx + bw, by + bh, 0xFF9C7B3B);
    }

    public static void drawCreateFrame(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF2B2622);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFB89347);
        g.fill(x + 1, y + 1, x + w - 2, y + 2, 0xFFE2C06D);
        g.fill(x + 1, y + 1, x + 2, y + h - 2, 0xFFE2C06D);
        g.fill(x + 2, y + h - 2, x + w - 1, y + h - 1, 0xFF7A5E2B);
        g.fill(x + w - 2, y + 2, x + w - 1, y + h - 1, 0xFF7A5E2B);
        // 四角黄铜铆钉
        g.fill(x + 2, y + 2, x + 4, y + 4, 0xFFE2C06D);
        g.fill(x + w - 4, y + 2, x + w - 2, y + 4, 0xFFE2C06D);
        g.fill(x + 2, y + h - 4, x + 4, y + h - 2, 0xFFE2C06D);
        g.fill(x + w - 4, y + h - 4, x + w - 2, y + h - 2, 0xFFE2C06D);
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, 0xFF3B424D);
    }

    private void drawInvTray(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xFF3B3630);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xFFC9C2B4);
        g.fill(x + 1, y + 1, x + w - 2, y + 2, 0xFFEFEAE0);
        g.fill(x + 1, y + 1, x + 2, y + h - 2, 0xFFEFEAE0);
        g.fill(x + 2, y + h - 2, x + w - 1, y + h - 1, 0xFF877F72);
        g.fill(x + w - 2, y + 2, x + w - 1, y + h - 1, 0xFF877F72);
    }

    private void drawDarkSlot(GuiGraphics g, int sx, int sy) {
        g.fill(sx, sy, sx + 18, sy + 18, 0xFF2D333C);
        g.fill(sx, sy, sx + 17, sy + 1, 0xFF1E2229);
        g.fill(sx, sy, sx + 1, sy + 17, 0xFF1E2229);
        g.fill(sx + 1, sy + 17, sx + 18, sy + 18, 0xFF5E6877);
        g.fill(sx + 17, sy + 1, sx + 18, sy + 18, 0xFF5E6877);
    }

    private void drawLightSlot(GuiGraphics g, int sx, int sy) {
        g.fill(sx, sy, sx + 18, sy + 18, 0xFFA69E90);
        g.fill(sx, sy, sx + 17, sy + 1, 0xFF756E62);
        g.fill(sx, sy, sx + 1, sy + 17, 0xFF756E62);
        g.fill(sx + 1, sy + 17, sx + 18, sy + 18, 0xFFEFEAE0);
        g.fill(sx + 17, sy + 1, sx + 18, sy + 18, 0xFFEFEAE0);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // 去掉冗余标题与“物品栏”文字，保持 Create 极简纯净观感
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);

        // 为图标按钮与无文字数字框渲染清晰的中文悬浮说明
        if (!dropdownOpen) {
            for (var child : children()) {
                if (child instanceof PixelIconButton pb && pb.isHovered()) {
                    g.renderTooltip(font, pb.tooltipSupplier.get(), mouseX, mouseY);
                    break;
                }
            }
            if (minKeepBox != null && minKeepBox.isHovered()) {
                g.renderTooltip(font, List.of(
                        Component.literal("§eRS2 硬盘最少保留数量"),
                        Component.literal("§7硬盘低于此值时停止输出（0=不限）"),
                        Component.literal("§8滚轮微调 · Shift±16 · Ctrl±64")
                ), java.util.Optional.empty(), mouseX, mouseY);
            } else if (maxTargetBox != null && maxTargetBox.isHovered()) {
                g.renderTooltip(font, List.of(
                        Component.literal("§b目标容器最多存放数量"),
                        Component.literal("§7目标满此数时停止输出（0=不限）"),
                        Component.literal("§8滚轮微调 · Shift±16 · Ctrl±64")
                ), java.util.Optional.empty(), mouseX, mouseY);
            }
        }

        // 最顶层绘制频道下拉列表
        if (dropdownOpen) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 300);
            List<String> channels = menu.getAvailableChannels();
            int dx = leftPos + 8;
            int dy = topPos + 25;
            int dw = 78;
            int itemH = 15;
            if (channels.isEmpty()) {
                g.fill(dx - 1, dy - 1, dx + dw + 1, dy + itemH + 1, 0xFF7A5E2B);
                g.fill(dx, dy, dx + dw, dy + itemH, 0xEE22252A);
                g.drawString(font, "暂无主站", dx + 4, dy + 4, 0xFFFF7777, false);
            } else {
                int totalH = channels.size() * itemH;
                g.fill(dx - 1, dy - 1, dx + dw + 1, dy + totalH + 1, 0xFFB89347);
                for (int i = 0; i < channels.size(); i++) {
                    int iy = dy + i * itemH;
                    boolean hover = mouseX >= dx && mouseX <= dx + dw && mouseY >= iy && mouseY < iy + itemH;
                    g.fill(dx, iy, dx + dw, iy + itemH, hover ? 0xFF4B6EAF : 0xFF2B2F36);
                    g.drawString(font, channels.get(i), dx + 4, iy + 4, 0xFFF5F3EE, false);
                }
            }
            g.pose().popPose();
        }
    }

    // ============================================================
    // 精致像素手绘图标（18x18 Create 风格按钮内芯，0 乱码 0 糊字）
    // ============================================================

    private void drawRedstoneIcon(GuiGraphics g, int x, int y, RedstoneMode mode) {
        switch (mode) {
            case IGNORE -> {
                // 绿色圆点/信号常开标（或淡灰红石环表示忽略红石）
                g.fill(x + 5, y + 6, x + 13, y + 12, 0xFF4E8C5E);
                g.fill(x + 6, y + 5, x + 12, y + 13, 0xFF56B870);
                g.fill(x + 7, y + 7, x + 11, y + 11, 0xFF9AF0AE);
            }
            case HIGH -> {
                // 亮红石火把（高电平工作）
                g.fill(x + 8, y + 8, x + 10, y + 15, 0xFF8B6239);
                g.fill(x + 6, y + 4, x + 12, y + 9, 0xFFD93636);
                g.fill(x + 7, y + 5, x + 11, y + 8, 0xFFFF7A7A);
            }
            case LOW -> {
                // 熄灭暗红石火把（低电平工作）
                g.fill(x + 8, y + 8, x + 10, y + 15, 0xFF8B6239);
                g.fill(x + 7, y + 5, x + 11, y + 9, 0xFF5C2424);
                g.fill(x + 8, y + 6, x + 10, y + 8, 0xFF8A3838);
            }
            case DISABLED -> {
                // 亮黄双竖杠暂停图标（对应黄灯！）
                g.fill(x + 5, y + 4, x + 8, y + 14, 0xFFF2C94C);
                g.fill(x + 10, y + 4, x + 13, y + 14, 0xFFF2C94C);
            }
        }
    }

    private void drawFuzzyIcon(GuiGraphics g, int x, int y, boolean isFuzzy) {
        if (!isFuzzy) {
            // 精确匹配：精致金锁/靶标
            g.fill(x + 6, y + 4, x + 12, y + 8, 0xFFD6B25E);
            g.fill(x + 7, y + 5, x + 11, y + 8, 0xFF566070);
            g.fill(x + 5, y + 8, x + 13, y + 14, 0xFFE2C06D);
            g.fill(x + 8, y + 10, x + 10, y + 12, 0xFF3B424D);
        } else {
            // 模糊匹配：天青近似波浪符（≈）
            g.fill(x + 4, y + 6, x + 8, y + 8, 0xFF64C8FF);
            g.fill(x + 8, y + 7, x + 14, y + 9, 0xFF64C8FF);
            g.fill(x + 4, y + 10, x + 8, y + 12, 0xFF64C8FF);
            g.fill(x + 8, y + 11, x + 14, y + 13, 0xFF64C8FF);
        }
    }

    private void drawListModeIcon(GuiGraphics g, int x, int y, boolean isWhitelist) {
        // 小白纸底 + 绿勾（允许列表）或红叉（拒绝列表）
        g.fill(x + 4, y + 3, x + 14, y + 15, 0xFFEAE6DC);
        g.fill(x + 5, y + 5, x + 13, y + 6, 0xFF8C867B);
        if (isWhitelist) {
            g.fill(x + 6, y + 10, x + 8, y + 12, 0xFF2FB858);
            g.fill(x + 8, y + 11, x + 10, y + 13, 0xFF2FB858);
            g.fill(x + 9, y + 9, x + 11, y + 11, 0xFF2FB858);
            g.fill(x + 11, y + 7, x + 13, y + 9, 0xFF2FB858);
        } else {
            g.fill(x + 6, y + 8, x + 8, y + 10, 0xFFD94444);
            g.fill(x + 10, y + 8, x + 12, y + 10, 0xFFD94444);
            g.fill(x + 8, y + 10, x + 10, y + 12, 0xFFD94444);
            g.fill(x + 6, y + 12, x + 8, y + 14, 0xFFD94444);
            g.fill(x + 10, y + 12, x + 12, y + 14, 0xFFD94444);
        }
    }

    private void drawConfirmIcon(GuiGraphics g, int x, int y) {
        // 像素手绘清晰白对勾（Create 灵魂绿勾键）
        g.fill(x + 4, y + 9, x + 6, y + 11, 0xFFFFFFFF);
        g.fill(x + 6, y + 11, x + 8, y + 13, 0xFFFFFFFF);
        g.fill(x + 8, y + 9, x + 10, y + 11, 0xFFFFFFFF);
        g.fill(x + 10, y + 7, x + 12, y + 9, 0xFFFFFFFF);
        g.fill(x + 12, y + 5, x + 14, y + 7, 0xFFFFFFFF);
    }

    @FunctionalInterface
    private interface IconRenderer {
        void render(GuiGraphics g, int x, int y);
    }

    private static class PixelIconButton extends AbstractButton {
        private final Runnable onPressAction;
        private final IconRenderer iconRenderer;
        final Supplier<Component> tooltipSupplier;
        private final int bgNormal;
        private final int bgHover;

        public PixelIconButton(int x, int y, Runnable onPress, IconRenderer iconRenderer, Supplier<Component> tooltip) {
            this(x, y, onPress, iconRenderer, tooltip, 0xFF525C6B, 0xFF6B778A);
        }

        public PixelIconButton(int x, int y, Runnable onPress, IconRenderer iconRenderer, Supplier<Component> tooltip, int bgNormal, int bgHover) {
            super(x, y, 18, 18, Component.empty());
            this.onPressAction = onPress;
            this.iconRenderer = iconRenderer;
            this.tooltipSupplier = tooltip;
            this.bgNormal = bgNormal;
            this.bgHover = bgHover;
        }

        @Override
        public void onPress() {
            onPressAction.run();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            g.fill(x, y, x + width, y + height, 0xFF232830);
            g.fill(x + 1, y + 1, x + width - 1, y + height - 1, isHovered() ? bgHover : bgNormal);
            g.fill(x + 1, y + 1, x + width - 1, y + 2, 0x33FFFFFF);
            iconRenderer.render(g, x, y);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
