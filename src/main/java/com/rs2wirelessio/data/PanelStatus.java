package com.rs2wirelessio.data;

import net.minecraft.util.StringRepresentable;

/**
 * 面板三色状态灯枚举：
 * - WORKING: 绿灯（正常工作中）
 * - PAUSED:  黄灯（手动暂停或红石暂停）
 * - ERROR:   红灯（未选频道 / 主站未加载 / 贴合面无有效容器）
 */
public enum PanelStatus implements StringRepresentable {
    WORKING("working", 0xFF3CE05C),
    PAUSED("paused", 0xFFF2C94C),
    ERROR("error", 0xFFEB5757);

    private final String serializedName;
    private final int colorArgb;

    PanelStatus(String serializedName, int colorArgb) {
        this.serializedName = serializedName;
        this.colorArgb = colorArgb;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public int getColorArgb() {
        return colorArgb;
    }

    public static PanelStatus byOrdinal(int idx) {
        PanelStatus[] vals = values();
        return idx >= 0 && idx < vals.length ? vals[idx] : ERROR;
    }
}
