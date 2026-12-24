package com.rs2wirelessio.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.rs2wirelessio.ModRegistries;
import com.rs2wirelessio.data.WirelessRegistryData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * 无线输入面板 / 无线输出面板方块（通过 importer 字段区分两种独立面板）：
 * - 放下时自动读取附着方块名与坐标作为易懂默认名（绝不强制弹窗）
 * - 支持读取 Shift+右键主站预填的频道名与铁砧自定义名称
 */
public class IoPanelBlock extends AbstractPanelBlock {
    public static final MapCodec<IoPanelBlock> CODEC = RecordCodecBuilder.mapCodec(inst ->
            inst.group(
                    propertiesCodec(),
                    Codec.BOOL.fieldOf("importer").forGetter(IoPanelBlock::isImporter)
            ).apply(inst, IoPanelBlock::new)
    );

    private final boolean importer;

    public IoPanelBlock(Properties properties, boolean importer) {
        super(properties);
        this.importer = importer;
    }

    public boolean isImporter() {
        return importer;
    }

    @Override
    protected MapCodec<? extends AbstractPanelBlock> codec() {
        return CODEC;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new IoPanelBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return createTickerHelper(type, ModRegistries.IO_PANEL_BE.get(), IoPanelBlockEntity::serverTick);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level instanceof ServerLevel sl && level.getBlockEntity(pos) instanceof IoPanelBlockEntity be) {
            // 1. 继承预填频道名
            String preset = stack.get(ModRegistries.PRESET_CHANNEL.get());
            if (preset != null && !preset.isBlank()) {
                be.setChannelName(preset);
            } else {
                // 如果存档里目前刚好只有 1 个主站频道，贴心地自动选中它！
                List<String> all = WirelessRegistryData.get(sl.getServer()).getAllChannelNames();
                if (all.size() == 1) {
                    be.setChannelName(all.getFirst());
                }
            }
            // 2. 自动生成默认名称（铁砧自定义名优先，否则“附着方块名 (x,y,z)”）
            if (stack.has(DataComponents.CUSTOM_NAME)) {
                be.setCustomName(stack.getHoverName().getString());
            } else {
                Direction facing = state.getValue(FACING);
                BlockPos targetPos = pos.relative(facing.getOpposite());
                String blockName = level.getBlockState(targetPos).getBlock().getName().getString();
                be.setCustomName(blockName + " (" + targetPos.getX() + "," + targetPos.getY() + "," + targetPos.getZ() + ")");
            }
            be.forceSyncRegistry(sl);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide && player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof IoPanelBlockEntity be) {
            be.openConfigFor(sp, false);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel sl) {
            WirelessRegistryData.get(sl.getServer()).removePanel(GlobalPos.of(sl.dimension(), pos));
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltipComponents, TooltipFlag tooltipFlag) {
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
        String preset = stack.get(ModRegistries.PRESET_CHANNEL.get());
        if (preset != null && !preset.isBlank()) {
            tooltipComponents.add(Component.translatable("tooltip.rs2wirelessio.preset_channel", preset));
        } else {
            tooltipComponents.add(Component.translatable("tooltip.rs2wirelessio.shift_bind_hint"));
        }
    }
}
