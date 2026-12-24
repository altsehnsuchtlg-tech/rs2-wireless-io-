package com.rs2wirelessio.block;

import com.rs2wirelessio.data.PanelStatus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 薄面板通用基类：
 * - FACING 表示面板正面朝向（即玩家点击的面，面板紧贴于 FACING.getOpposite() 方向的目标方块）
 * - STATUS 表示三色状态灯（working=绿 / paused=黄 / error=红）
 * - 厚度 3 像素（3/16 格），全 6 向贴合，不挡走位与视线
 */
public abstract class AbstractPanelBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final EnumProperty<PanelStatus> STATUS = EnumProperty.create("status", PanelStatus.class);

    // 6 个朝向对应的 2 像素超薄贴平面板碰撞箱
    private static final VoxelShape SHAPE_UP = Block.box(2, 0, 2, 14, 2, 14);
    private static final VoxelShape SHAPE_DOWN = Block.box(2, 14, 2, 14, 16, 14);
    private static final VoxelShape SHAPE_SOUTH = Block.box(2, 2, 0, 14, 14, 2);
    private static final VoxelShape SHAPE_NORTH = Block.box(2, 2, 14, 14, 14, 16);
    private static final VoxelShape SHAPE_EAST = Block.box(0, 2, 2, 2, 14, 14);
    private static final VoxelShape SHAPE_WEST = Block.box(14, 2, 2, 16, 14, 14);

    protected AbstractPanelBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(FACING, Direction.NORTH)
                .setValue(STATUS, PanelStatus.ERROR));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STATUS);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState()
                .setValue(FACING, context.getClickedFace())
                .setValue(STATUS, PanelStatus.ERROR);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACING)) {
            case UP -> SHAPE_UP;
            case DOWN -> SHAPE_DOWN;
            case NORTH -> SHAPE_NORTH;
            case SOUTH -> SHAPE_SOUTH;
            case WEST -> SHAPE_WEST;
            case EAST -> SHAPE_EAST;
        };
    }

    public static int getPanelLightLevel(BlockState state) {
        return switch (state.getValue(STATUS)) {
            case WORKING -> 7;
            case PAUSED, ERROR -> 5;
        };
    }
}
