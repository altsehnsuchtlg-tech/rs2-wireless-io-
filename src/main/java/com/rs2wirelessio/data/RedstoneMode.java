package com.rs2wirelessio.data;

/**
 * 面板红石控制模式（对齐 RS2 原生逻辑）
 */
public enum RedstoneMode {
    IGNORE, // 忽略红石信号
    HIGH,   // 收到红石信号时运行
    LOW;    // 无红石信号时运行

    public RedstoneMode next() {
        RedstoneMode[] vals = values();
        return vals[(this.ordinal() + 1) % vals.length];
    }

    public boolean isActive(boolean hasSignal) {
        return switch (this) {
            case IGNORE -> true;
            case HIGH -> hasSignal;
            case LOW -> !hasSignal;
        };
    }

    public static RedstoneMode byOrdinal(int idx) {
        RedstoneMode[] vals = values();
        return idx >= 0 && idx < vals.length ? vals[idx] : IGNORE;
    }
}
