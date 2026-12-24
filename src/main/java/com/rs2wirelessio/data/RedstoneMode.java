package com.rs2wirelessio.data;

/**
 * 面板红石控制 2 态模式（对齐原版漏斗直觉）：
 * - IGNORE:         忽略红石信号（始终运行）
 * - STOP_ON_SIGNAL: 接收红石信号（收到红石信号时停止，亮黄灯）
 */
public enum RedstoneMode {
    IGNORE,
    STOP_ON_SIGNAL;

    public RedstoneMode next() {
        return this == IGNORE ? STOP_ON_SIGNAL : IGNORE;
    }

    public boolean isActive(boolean hasSignal) {
        return switch (this) {
            case IGNORE -> true;
            case STOP_ON_SIGNAL -> !hasSignal;
        };
    }

    public static RedstoneMode byOrdinal(int idx) {
        RedstoneMode[] vals = values();
        return idx >= 0 && idx < vals.length ? vals[idx] : IGNORE;
    }
}
