package com.rs2wirelessio.data;

/**
 * 面板红石与启停 4 态控制（将“手动暂停”直接整合进红石图标，界面更极简）：
 * - IGNORE:   忽略红石（常开运行）
 * - HIGH:     收到红石信号时运行
 * - LOW:      无红石信号时运行
 * - DISABLED: 手动暂停 / 禁用（面板亮黄灯）
 */
public enum RedstoneMode {
    IGNORE,
    HIGH,
    LOW,
    DISABLED;

    public RedstoneMode next() {
        RedstoneMode[] vals = values();
        return vals[(this.ordinal() + 1) % vals.length];
    }

    public boolean isActive(boolean hasSignal) {
        return switch (this) {
            case IGNORE -> true;
            case HIGH -> hasSignal;
            case LOW -> !hasSignal;
            case DISABLED -> false;
        };
    }

    public static RedstoneMode byOrdinal(int idx) {
        RedstoneMode[] vals = values();
        return idx >= 0 && idx < vals.length ? vals[idx] : IGNORE;
    }
}
