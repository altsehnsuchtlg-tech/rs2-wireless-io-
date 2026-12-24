package com.rs2wirelessio.block;

import com.mojang.serialization.MapCodec;
import com.rs2wirelessio.ModRegistries;
import com.rs2wirelessio.data.WirelessRegistryData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 无线主站面板（贴在家里 RS2 控制器/线缆上）：
 * - 右键直接打开该频道的总览界面
 * - 手持无线输入/输出面板 Shift+右键点击主站，整叠一键预填主站频道名
 */
public class HostPanelBlock extends AbstractPanelBlock {
    public static final MapCodec<HostPanelBlock> CODEC = simpleCodec(HostPanelBlock::new);

    public HostPanelBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends AbstractPanelBlock> codec() {
        return CODEC;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HostPanelBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide) {
            return null;
        }
        return createTickerHelper(type, ModRegistries.HOST_PANEL_BE.get(), HostPanelBlockEntity::serverTick);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && level instanceof ServerLevel sl) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof HostPanelBlockEntity host) {
                WirelessRegistryData reg = WirelessRegistryData.get(sl.getServer());
                String initialName = stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)
                        ? stack.getHoverName().getString()
                        : reg.allocateDefaultChannelName();
                host.setChannelName(initialName);
            }
        }
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult
    ) {
        // 手持无线输入/输出面板 Shift+右键主站 -> 整叠预填当前频道名
        if (player.isShiftKeyDown() && (stack.is(ModRegistries.IMPORTER_PANEL_ITEM.get()) || stack.is(ModRegistries.EXPORTER_PANEL_ITEM.get()))) {
            if (!level.isClientSide && level.getBlockEntity(pos) instanceof HostPanelBlockEntity host) {
                String ch = host.getChannelName();
                if (!ch.isBlank()) {
                    stack.set(ModRegistries.PRESET_CHANNEL.get(), ch);
                    player.displayClientMessage(Component.translatable("message.rs2wirelessio.channel_bound", ch), true);
                }
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide && player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof HostPanelBlockEntity host) {
            host.openOverviewFor(sp);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level instanceof ServerLevel sl) {
            if (level.getBlockEntity(pos) instanceof HostPanelBlockEntity host) {
                WirelessRegistryData.get(sl.getServer())
                        .unregisterHost(host.getChannelName(), GlobalPos.of(sl.dimension(), pos));
            }
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
