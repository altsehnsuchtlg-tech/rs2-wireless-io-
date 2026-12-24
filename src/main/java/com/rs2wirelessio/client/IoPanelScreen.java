package com.rs2wirelessio.client;

import com.rs2wirelessio.data.RedstoneMode;
import com.rs2wirelessio.menu.IoPanelMenu;
import com.rs2wirelessio.network.ModPayloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.function.Supplier;

/**
 * 无线输入 / 输出面板配置界面（逻辑完整版：统一 4 图标、无确认键、离开自动保存；周末可替换为精绘 PNG 贴图）
 */
public class IoPanelScreen extends AbstractContainerScreen<IoPanelMenu> {
    private static final int TOP_W = 194;
    private static final int TOP_H = 98;
    private static final int GAP = 5;
    private static final int INV_TRAY_W = 176;
    private static final int INV_TRAY_H = 88;

    private String selectedChannel;
    private RedstoneMode redstoneMode;
    private boolean whitelist;
    private boolean fuzzy;

    private boolean dropdownOpen = false;
    private EditBox nameBox;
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

        // 顶部左右严格对齐 2x9 过滤槽 (x+16 .. x+178)：频道下拉 + 备注名
        channelBtn = addRenderableWidget(Button.builder(getChannelButtonText(), b -> dropdownOpen = !dropdownOpen)
                .bounds(x + 16, y + 6, 72, 16).build());

        nameBox = new EditBox(font, x + 92, y + 6, 86, 16, Component.literal("备注名"));
        nameBox.setMaxLength(32);
        nameBox.setValue(menu.getCustomName());
        nameBox.setResponder(v -> sendUpdate());
        addRenderableWidget(nameBox);

        // 底部统一 4 个等距图标（无确认键，离开即自动保存）
        int by = y + 73;

        // 1) 垃圾桶：一键清空 18 格过滤槽
        addRenderableWidget(new GlyphButton(
                x + 16, by,
                () -> {
                    menu.clearAllFilters();
                    PacketDistributor.sendToServer(new ModPayloads.ClearFiltersPayload());
                },
                () -> GLYPH_TRASH,
                () -> Component.literal("清空全部过滤槽")
        ));

        // 2) 红石 2 态：接收红石信号停止 / 忽略红石
        addRenderableWidget(new GlyphButton(
                x + 64, by,
                () -> {
                    redstoneMode = redstoneMode.next();
                    sendUpdate();
                },
                () -> redstoneMode == RedstoneMode.IGNORE ? GLYPH_RS_IGNORE : GLYPH_RS_LISTEN,
                () -> Component.literal(redstoneMode == RedstoneMode.IGNORE
                        ? "红石模式：忽略红石信号（持续运行）"
                        : "红石模式：接收红石信号（收到信号时停止并亮黄灯）")
        ));

        // 3) 精确 / 模糊匹配
        addRenderableWidget(new GlyphButton(
                x + 112, by,
                () -> {
                    fuzzy = !fuzzy;
                    sendUpdate();
                },
                () -> fuzzy ? GLYPH_FUZZY : GLYPH_EXACT,
                () -> Component.literal(fuzzy ? "匹配模式：模糊匹配（忽略耐久/NBT）" : "匹配模式：精确匹配（严格对比NBT）")
        ));

        // 4) 白名单 / 黑名单（输入与输出面板完全统一）
        addRenderableWidget(new GlyphButton(
                x + 160, by,
                () -> {
                    whitelist = !whitelist;
                    sendUpdate();
                },
                () -> whitelist ? GLYPH_WHITELIST : GLYPH_BLACKLIST,
                () -> Component.literal(whitelist
                        ? (menu.isImporter() ? "过滤名单：白名单（仅吸取格子内物品）" : "过滤名单：白名单（仅输出格子内物品）")
                        : (menu.isImporter() ? "过滤名单：黑名单（留空则全部吸回）" : "过滤名单：黑名单（排除格子内物品，其余全部输出）"))
        ));
    }

    @Override
    public void onClose() {
        sendUpdate();
        super.onClose();
    }

    private Component getChannelButtonText() {
        String label = selectedChannel.isBlank() ? "选择频道" : selectedChannel;
        if (label.length() > 6) {
            label = label.substring(0, 6) + "..";
        }
        return Component.literal(label + " ▼");
    }

    private void sendUpdate() {
        PacketDistributor.sendToServer(new ModPayloads.UpdateIoPanelPayload(
                selectedChannel,
                nameBox != null ? nameBox.getValue() : "",
                redstoneMode.ordinal(),
                whitelist,
                fuzzy
        ));
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (nameBox != null && nameBox.isFocused()) {
            if (keyCode == 256) {
                return super.keyPressed(keyCode, scanCode, modifiers);
            }
            return nameBox.keyPressed(keyCode, scanCode, modifiers) || true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (dropdownOpen) {
            List<String> channels = menu.getAvailableChannels();
            int dx = leftPos + 16;
            int dy = topPos + 23;
            int dw = 72;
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

        // 上方 Create 过滤器 3 段式临时占位底图（周末替换为精绘 PNG）
        g.fill(x, y, x + TOP_W, y + TOP_H, 0xFF232220);
        int hBg = menu.isImporter() ? 0xFF73889C : 0xFFD9AC54;
        g.fill(x + 1, y + 1, x + TOP_W - 1, y + 24, hBg);
        g.fill(x + 1, y + 24, x + TOP_W - 1, y + 70, 0xFFB5A188);
        g.fill(x + 1, y + 70, x + TOP_W - 1, y + TOP_H - 1, 0xFFC6C6C6);

        // 2x9 过滤槽
        int fx = x + IoPanelMenu.FILTER_X - 1;
        int fy = y + IoPanelMenu.FILTER_Y - 1;
        for (int i = 0; i < IoPanelMenu.FILTER_COUNT; i++) {
            drawCreateSlot(g, fx + (i % 9) * 18, fy + (i / 9) * 18);
        }

        // 下方独立玩家背包托盘
        int ix = x + 9;
        int iy = y + TOP_H + GAP;
        g.fill(ix, iy, ix + INV_TRAY_W, iy + INV_TRAY_H, 0xFF2A2A2D);
        g.fill(ix + 1, iy + 1, ix + INV_TRAY_W - 1, iy + INV_TRAY_H - 1, 0xFFC6C6C6);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawCreateSlot(g, x + IoPanelMenu.INV_X + col * 18 - 1, y + IoPanelMenu.INV_Y + row * 18 - 1);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawCreateSlot(g, x + IoPanelMenu.INV_X + col * 18 - 1, y + IoPanelMenu.INV_Y + 58 - 1);
        }
    }

    private void drawCreateSlot(GuiGraphics g, int sx, int sy) {
        g.fill(sx, sy, sx + 18, sy + 18, 0xFF8A8B8E);
        g.fill(sx, sy, sx + 17, sy + 1, 0xFF555659);
        g.fill(sx, sy, sx + 1, sy + 17, 0xFF555659);
        g.fill(sx + 1, sy + 17, sx + 18, sy + 18, 0xFFF2F0EC);
        g.fill(sx + 17, sy + 1, sx + 18, sy + 18, 0xFFF2F0EC);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);

        if (!dropdownOpen) {
            for (var child : children()) {
                if (child instanceof GlyphButton gb && gb.isHovered()) {
                    g.renderTooltip(font, gb.tooltipSupplier.get(), mouseX, mouseY);
                    break;
                }
            }
        }

        if (dropdownOpen) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 300);
            List<String> channels = menu.getAvailableChannels();
            int dx = leftPos + 16;
            int dy = topPos + 23;
            int dw = 72;
            int itemH = 15;
            if (channels.isEmpty()) {
                g.fill(dx - 1, dy - 1, dx + dw + 1, dy + itemH + 1, 0xFF232220);
                g.fill(dx, dy, dx + dw, dy + itemH, 0xEE2B2F36);
                g.drawString(font, "暂无主站", dx + 4, dy + 4, 0xFFFF7777, false);
            } else {
                int totalH = channels.size() * itemH;
                g.fill(dx - 1, dy - 1, dx + dw + 1, dy + totalH + 1, 0xFF232220);
                for (int i = 0; i < channels.size(); i++) {
                    int iy = dy + i * itemH;
                    boolean hover = mouseX >= dx && mouseX <= dx + dw && mouseY >= iy && mouseY < iy + itemH;
                    g.fill(dx, iy, dx + dw, iy + itemH, hover ? 0xFF5A7CA0 : 0xFF343A44);
                    g.drawString(font, channels.get(i), dx + 4, iy + 4, 0xFFF5F3EE, false);
                }
            }
            g.pose().popPose();
        }
    }

    // ============================================================
    // Create 风格纯白+1px投影剪影点阵
    // ============================================================
    private static final String[] GLYPH_TRASH = {
            "....####....", "..########..", "............", "..########..",
            "..#.#..#.#..", "..#.#..#.#..", "..#.#..#.#..", "..#.#..#.#..",
            "..#.#..#.#..", "..########..", "............", "............"
    };
    private static final String[] GLYPH_RS_LISTEN = {
            "....####....", "...######...", "...######...", "....####....",
            ".....##.....", "..#..##..#..", ".#...##...#.", ".....##.....",
            ".....##.....", "....####....", "............", "............"
    };
    private static final String[] GLYPH_RS_IGNORE = {
            "............", "...##.......", "...####.....", "...######...",
            "...########.", "...########.", "...######...", "...####.....",
            "...##.......", "............", "............", "............"
    };
    private static final String[] GLYPH_EXACT = {
            ".........##.", "........###.", ".......###..", "......###...",
            "..#..###....", "...####.....", "....##..####", "...###..#..#",
            "..##.#..#..#", ".##.....####", "............", "............"
    };
    private static final String[] GLYPH_FUZZY = {
            ".........##.", "........###.", ".......###..", "......###...",
            "..#..###....", "...####.....", "....##......", "...###......",
            "..##.#......", ".##.........", "............", "............"
    };
    private static final String[] GLYPH_WHITELIST = {
            "..########..", ".#........#.", ".#.......##.", ".#......##..",
            ".#.##..##...", ".#..####....", ".#...##.....", ".#..........",
            "..########..", "............", "............", "............"
    };
    private static final String[] GLYPH_BLACKLIST = {
            "..########..", ".#........#.", ".#..#..#..#.", ".#...##...#.",
            ".#...##...#.", ".#..#..#..#.", ".#........#.", ".#........#.",
            "..########..", "............", "............", "............"
    };

    private static class GlyphButton extends AbstractButton {
        private final Runnable onPressAction;
        private final Supplier<String[]> glyphSupplier;
        final Supplier<Component> tooltipSupplier;

        public GlyphButton(int x, int y, Runnable onPress, Supplier<String[]> glyphSupplier, Supplier<Component> tooltip) {
            super(x, y, 18, 18, Component.empty());
            this.onPressAction = onPress;
            this.glyphSupplier = glyphSupplier;
            this.tooltipSupplier = tooltip;
        }

        @Override
        public void onPress() {
            onPressAction.run();
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            int x = getX();
            int y = getY();
            g.fill(x, y, x + width, y + height, 0xFF2C2E33);
            int bg = isHovered() ? 0xFF8C94A0 : 0xFF78808C;
            g.fill(x + 1, y + 1, x + width - 1, y + height - 1, bg);
            g.fill(x + 1, y + 1, x + width - 2, y + 2, 0xFFADB5C2);
            g.fill(x + 1, y + 1, x + 2, y + height - 2, 0xFFADB5C2);
            g.fill(x + 2, y + height - 2, x + width - 1, y + height - 1, 0xFF525862);
            g.fill(x + width - 2, y + 2, x + width - 1, y + height - 1, 0xFF525862);

            String[] pat = glyphSupplier.get();
            int ox = x + 3;
            int oy = y + 3;
            for (int r = 0; r < pat.length; r++) {
                String row = pat[r];
                for (int c = 0; c < row.length(); c++) {
                    if (row.charAt(c) == '#') {
                        g.fill(ox + c + 1, oy + r + 1, ox + c + 2, oy + r + 2, 0xFF42464E);
                    }
                }
            }
            for (int r = 0; r < pat.length; r++) {
                String row = pat[r];
                for (int c = 0; c < row.length(); c++) {
                    if (row.charAt(c) == '#') {
                        g.fill(ox + c, oy + r, ox + c + 1, oy + r + 1, 0xFFF5F5F5);
                    }
                }
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
