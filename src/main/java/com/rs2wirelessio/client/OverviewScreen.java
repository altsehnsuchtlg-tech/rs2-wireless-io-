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
 * Create 黄铜工业风无线主站总览界面（无多余黑标题行，统一配色与呼吸间距）
 */
public class OverviewScreen extends AbstractContainerScreen<OverviewMenu> {
    private static final int ROW_HEIGHT = 24;
    private static final int VISIBLE_ROWS = 6;

    private EditBox channelBox;
    private boolean onlyErrors = false;
    private int scrollOffset = 0;

    public OverviewScreen(OverviewMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 296;
        this.imageHeight = 192;
    }

    @Override
    protected void init() {
        super.init();
        int x = leftPos;
        int y = topPos;

        if (menu.canRenameChannel()) {
            channelBox = new EditBox(font, x + 10, y + 8, 98, 16, Component.literal("频道名"));
            channelBox.setMaxLength(32);
            channelBox.setValue(menu.getChannelName());
            addRenderableWidget(channelBox);

            addRenderableWidget(Button.builder(Component.literal("保存"), b -> {
                if (channelBox != null && !channelBox.getValue().isBlank()) {
                    PacketDistributor.sendToServer(new ModPayloads.UpdateHostChannelPayload(channelBox.getValue().trim()));
                }
            }).bounds(x + 112, y + 8, 34, 16).build());
        }

        // 顶部快捷群控按钮
        addRenderableWidget(Button.builder(Component.literal("全暂停"), b ->
                PacketDistributor.sendToServer(new ModPayloads.OverviewActionPayload(
                        ModPayloads.OverviewActionPayload.ACTION_PAUSE_ALL, Level.OVERWORLD, BlockPos.ZERO))
        ).bounds(x + 154, y + 8, 42, 16).build());

        addRenderableWidget(Button.builder(Component.literal("全启动"), b ->
                PacketDistributor.sendToServer(new ModPayloads.OverviewActionPayload(
                        ModPayloads.OverviewActionPayload.ACTION_RESUME_ALL, Level.OVERWORLD, BlockPos.ZERO))
        ).bounds(x + 198, y + 8, 42, 16).build());

        addRenderableWidget(Button.builder(Component.literal("仅异常"), b -> {
            onlyErrors = !onlyErrors;
            scrollOffset = 0;
            b.setMessage(Component.literal(onlyErrors ? "看全部" : "仅异常"));
        }).bounds(x + 242, y + 8, 44, 16).build());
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
            int listY = topPos + 30;
            for (int i = 0; i < VISIBLE_ROWS; i++) {
                int idx = scrollOffset + i;
                if (idx >= list.size()) {
                    break;
                }
                int ry = listY + 2 + i * ROW_HEIGHT;
                WirelessRegistryData.PanelEntry e = list.get(idx);

                int btnPauseX = listX + 210;
                if (mouseX >= btnPauseX && mouseX <= btnPauseX + 30 && mouseY >= ry + 3 && mouseY <= ry + 19) {
                    PacketDistributor.sendToServer(new ModPayloads.OverviewActionPayload(
                            ModPayloads.OverviewActionPayload.ACTION_TOGGLE_ONE,
                            e.pos().dimension(), e.pos().pos()));
                    return true;
                }

                int btnEditX = listX + 243;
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

        IoPanelScreen.drawCreateFrame(g, x, y, imageWidth, imageHeight);

        int listX = x + 8;
        int listY = y + 30;
        int listW = imageWidth - 16;
        int listH = VISIBLE_ROWS * ROW_HEIGHT + 4;
        g.fill(listX, listY, listX + listW, listY + listH, 0xFF252A32);
        g.fill(listX + 1, listY + 1, listX + listW - 1, listY + listH - 1, 0xFF2C323B);

        List<WirelessRegistryData.PanelEntry> list = getFilteredEntries();
        if (list.isEmpty()) {
            g.drawCenteredString(font, "当前频道暂无已连接的无线面板", listX + listW / 2, listY + 62, 0xFFA8B0BC);
            return;
        }

        for (int i = 0; i < VISIBLE_ROWS; i++) {
            int idx = scrollOffset + i;
            if (idx >= list.size()) {
                break;
            }
            WirelessRegistryData.PanelEntry e = list.get(idx);
            int ry = listY + 2 + i * ROW_HEIGHT;
            g.fill(listX + 2, ry, listX + listW - 2, ry + ROW_HEIGHT - 2, i % 2 == 0 ? 0xFF38404B : 0xFF323943);

            // 状态灯圆点
            g.fill(listX + 6, ry + 8, listX + 12, ry + 14, e.status().getColorArgb());

            // [入]/[出] 标签
            int tagColor = e.importer() ? 0xFF2D8CFF : 0xFFE67E22;
            g.fill(listX + 16, ry + 5, listX + 32, ry + 18, tagColor);
            g.drawString(font, e.importer() ? "入" : "出", listX + 20, ry + 8, 0xFFFFFFFF, false);

            String name = e.displayName();
            if (name.length() > 11) {
                name = name.substring(0, 11) + "..";
            }
            g.drawString(font, name, listX + 37, ry + 3, 0xFFF5F3EE, false);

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
                        ? (" " + e.minKeep() + "/" + e.maxTarget())
                        : "";
                sub = fText + lim;
            }
            if (sub.length() > 24) {
                sub = sub.substring(0, 24) + "..";
            }
            g.drawString(font, sub, listX + 37, ry + 13, subColor, false);

            int btnPauseX = listX + 210;
            boolean hoverPause = mouseX >= btnPauseX && mouseX <= btnPauseX + 30 && mouseY >= ry + 3 && mouseY <= ry + 19;
            g.fill(btnPauseX, ry + 3, btnPauseX + 30, ry + 19, hoverPause ? 0xFF6B778A : 0xFF525C6B);
            g.drawCenteredString(font, e.paused() ? "启" : "停", btnPauseX + 15, ry + 7, 0xFFFFFFFF);

            int btnEditX = listX + 243;
            boolean hoverEdit = mouseX >= btnEditX && mouseX <= btnEditX + 32 && mouseY >= ry + 3 && mouseY <= ry + 19;
            g.fill(btnEditX, ry + 3, btnEditX + 32, ry + 19, hoverEdit ? 0xFF5288C2 : 0xFF3E648C);
            g.drawCenteredString(font, "编辑", btnEditX + 16, ry + 7, 0xFFFFFFFF);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        if (!menu.canRenameChannel()) {
            String ch = menu.getChannelName().isBlank() ? "(未绑定)" : menu.getChannelName();
            g.drawString(font, "频道: " + ch, 10, 12, 0xFFE2C06D, false);
        }
        int total = getFilteredEntries().size();
        g.drawString(font, "共 " + total + " 块面板（滚轮翻页）", 10, 179, 0xFFC9C2B4, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}
