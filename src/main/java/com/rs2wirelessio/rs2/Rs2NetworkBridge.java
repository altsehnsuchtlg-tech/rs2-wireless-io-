package com.rs2wirelessio.rs2;

import com.refinedmods.refinedstorage.api.core.Action;
import com.refinedmods.refinedstorage.api.network.Network;
import com.refinedmods.refinedstorage.api.network.storage.StorageNetworkComponent;
import com.refinedmods.refinedstorage.api.resource.ResourceAmount;
import com.refinedmods.refinedstorage.api.resource.ResourceKey;
import com.refinedmods.refinedstorage.api.storage.Actor;
import com.refinedmods.refinedstorage.common.api.support.network.InWorldNetworkNodeContainer;
import com.refinedmods.refinedstorage.common.api.support.network.NetworkNodeContainerProvider;
import com.refinedmods.refinedstorage.common.support.resource.FluidResource;
import com.refinedmods.refinedstorage.common.support.resource.ItemResource;
import com.refinedmods.refinedstorage.neoforge.api.RefinedStorageNeoForgeApi;
import com.rs2wirelessio.block.IoPanelBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Refined Storage 2 桥接工具类：
 * - 通过 RS2 官方 NeoForge Capability 从主站附着的控制器/线缆获取 StorageNetworkComponent
 * - 执行严格事务化的物品/流体无线输入（吸回硬盘）与无线输出（按过滤与防抽空发往机器）
 */
public final class Rs2NetworkBridge {
    private static final int MAX_ITEM_TRANSFER = 64;
    private static final int MAX_FLUID_TRANSFER = 4000;

    private Rs2NetworkBridge() {
    }

    /**
     * 获取主站面板贴着的 RS2 方块所属网络的存储组件
     */
    @Nullable
    public static StorageNetworkComponent findStorage(ServerLevel level, BlockPos hostPanelPos, Direction panelFacing) {
        BlockPos attachedPos = hostPanelPos.relative(panelFacing.getOpposite());
        if (!level.isLoaded(attachedPos)) {
            return null;
        }
        var cap = RefinedStorageNeoForgeApi.INSTANCE.getNetworkNodeContainerProviderCapability();
        NetworkNodeContainerProvider provider = level.getCapability(cap, attachedPos, panelFacing);
        if (provider == null) {
            provider = level.getCapability(cap, attachedPos, null);
        }
        if (provider == null) {
            return null;
        }
        for (InWorldNetworkNodeContainer container : provider.getContainers()) {
            Network net = container.getNode().getNetwork();
            if (net != null) {
                return net.getComponent(StorageNetworkComponent.class);
            }
        }
        return null;
    }

    /**
     * 检查目标位置是否存在有效的物品或流体容器能力
     */
    public static boolean hasValidContainer(ServerLevel level, BlockPos targetPos, Direction side) {
        if (!level.isLoaded(targetPos)) {
            return false;
        }
        if (level.getCapability(Capabilities.ItemHandler.BLOCK, targetPos, side) != null) {
            return true;
        }
        return level.getCapability(Capabilities.FluidHandler.BLOCK, targetPos, side) != null;
    }

    /**
     * 无线输入：把目标容器/储罐中的物品或流体吸回 RS2 硬盘
     */
    public static void performImport(
            StorageNetworkComponent storage,
            ServerLevel level,
            BlockPos targetPos,
            Direction accessSide,
            IoPanelBlockEntity panel
    ) {
        // 1. 物品抽取
        IItemHandler itemHandler = level.getCapability(Capabilities.ItemHandler.BLOCK, targetPos, accessSide);
        if (itemHandler != null) {
            int remaining = MAX_ITEM_TRANSFER;
            for (int slot = 0; slot < itemHandler.getSlots() && remaining > 0; slot++) {
                ItemStack inSlot = itemHandler.getStackInSlot(slot);
                if (inSlot.isEmpty()) {
                    continue;
                }
                if (!panel.matchesItemFilter(inSlot)) {
                    continue;
                }
                ItemStack simExtract = itemHandler.extractItem(slot, remaining, true);
                if (simExtract.isEmpty()) {
                    continue;
                }
                ItemResource res = ItemResource.ofItemStack(simExtract);
                long simInserted = storage.insert(res, simExtract.getCount(), Action.SIMULATE, Actor.EMPTY);
                if (simInserted <= 0) {
                    continue;
                }
                int toMove = (int) Math.min(simInserted, simExtract.getCount());
                ItemStack realExtracted = itemHandler.extractItem(slot, toMove, false);
                if (!realExtracted.isEmpty()) {
                    ItemResource realRes = ItemResource.ofItemStack(realExtracted);
                    long actuallyInserted = storage.insert(realRes, realExtracted.getCount(), Action.EXECUTE, Actor.EMPTY);
                    // 极端情况回滚防吞物
                    int leftover = realExtracted.getCount() - (int) actuallyInserted;
                    if (leftover > 0) {
                        ItemStack back = realExtracted.copyWithCount(leftover);
                        itemHandler.insertItem(slot, back, false);
                    }
                    remaining -= (int) actuallyInserted;
                }
            }
        }

        // 2. 流体抽取
        IFluidHandler fluidHandler = level.getCapability(Capabilities.FluidHandler.BLOCK, targetPos, accessSide);
        if (fluidHandler != null) {
            int remainingMb = MAX_FLUID_TRANSFER;
            for (int tank = 0; tank < fluidHandler.getTanks() && remainingMb > 0; tank++) {
                FluidStack inTank = fluidHandler.getFluidInTank(tank);
                if (inTank.isEmpty()) {
                    continue;
                }
                if (!panel.matchesFluidFilter(inTank)) {
                    continue;
                }
                FluidStack req = inTank.copyWithAmount(Math.min(inTank.getAmount(), remainingMb));
                FluidStack simDrained = fluidHandler.drain(req, IFluidHandler.FluidAction.SIMULATE);
                if (simDrained.isEmpty()) {
                    continue;
                }
                FluidResource res = new FluidResource(simDrained.getFluid(), simDrained.getComponentsPatch());
                long simInserted = storage.insert(res, simDrained.getAmount(), Action.SIMULATE, Actor.EMPTY);
                if (simInserted <= 0) {
                    continue;
                }
                FluidStack realDrained = fluidHandler.drain(
                        simDrained.copyWithAmount((int) Math.min(simInserted, simDrained.getAmount())),
                        IFluidHandler.FluidAction.EXECUTE
                );
                if (!realDrained.isEmpty()) {
                    FluidResource realRes = new FluidResource(realDrained.getFluid(), realDrained.getComponentsPatch());
                    long actuallyInserted = storage.insert(realRes, realDrained.getAmount(), Action.EXECUTE, Actor.EMPTY);
                    int leftover = realDrained.getAmount() - (int) actuallyInserted;
                    if (leftover > 0) {
                        fluidHandler.fill(realDrained.copyWithAmount(leftover), IFluidHandler.FluidAction.EXECUTE);
                    }
                    remainingMb -= (int) actuallyInserted;
                }
            }
        }
    }

    /**
     * 无线输出：按过滤槽与防抽空双保险（硬盘最少保留 + 目标最多存放）把 RS2 资源发往目标容器/储罐
     */
    public static void performExport(
            StorageNetworkComponent storage,
            ServerLevel level,
            BlockPos targetPos,
            Direction accessSide,
            IoPanelBlockEntity panel
    ) {
        IItemHandler itemHandler = level.getCapability(Capabilities.ItemHandler.BLOCK, targetPos, accessSide);
        IFluidHandler fluidHandler = level.getCapability(Capabilities.FluidHandler.BLOCK, targetPos, accessSide);
        if (itemHandler == null && fluidHandler == null) {
            return;
        }

        int minKeep = Math.max(0, panel.getMinKeepInRs());
        int maxTarget = Math.max(0, panel.getMaxInTarget());
        boolean fuzzy = panel.isFuzzy();

        int itemBudget = MAX_ITEM_TRANSFER;
        int fluidBudget = MAX_FLUID_TRANSFER;

        for (int i = 0; i < IoPanelBlockEntity.FILTER_SLOTS; i++) {
            ItemStack filterStack = panel.getFilter(i);
            if (filterStack.isEmpty()) {
                continue;
            }

            // 如果过滤格里是装满流体的桶/容器且目标具备流体能力，则按流体输出
            Optional<FluidStack> containedFluid = FluidUtil.getFluidContained(filterStack);
            if (containedFluid.isPresent() && !containedFluid.get().isEmpty() && fluidHandler != null && fluidBudget > 0) {
                FluidStack targetFluid = containedFluid.get();
                fluidBudget -= exportOneFluid(storage, fluidHandler, targetFluid, fluidBudget, minKeep, maxTarget, fuzzy);
                continue;
            }

            // 否则按普通物品输出
            if (itemHandler != null && itemBudget > 0) {
                itemBudget -= exportOneItem(storage, itemHandler, filterStack, itemBudget, minKeep, maxTarget, fuzzy);
            }
        }
    }

    private static int exportOneItem(
            StorageNetworkComponent storage,
            IItemHandler target,
            ItemStack filterStack,
            int budget,
            int minKeep,
            int maxTarget,
            boolean fuzzy
    ) {
        // 1. 收集 RS2 中匹配的资源（精确或模糊）并统计全硬盘总存量
        List<ItemResource> matchedResources = new ArrayList<>();
        long totalInRs = 0;
        if (!fuzzy) {
            ItemResource exact = ItemResource.ofItemStack(filterStack);
            long count = storage.get(exact);
            if (count > 0) {
                matchedResources.add(exact);
                totalInRs = count;
            }
        } else {
            for (ResourceAmount ra : storage.getAll()) {
                if (ra.resource() instanceof ItemResource ir && ir.item() == filterStack.getItem() && ra.amount() > 0) {
                    matchedResources.add(ir);
                    totalInRs += ra.amount();
                }
            }
        }

        // 防抽空检查 1：RS2 硬盘最少保留
        long availableFromRs = totalInRs - minKeep;
        if (availableFromRs <= 0 || matchedResources.isEmpty()) {
            return 0;
        }

        // 防抽空检查 2：目标容器最多存放
        long allowedByTarget = Long.MAX_VALUE;
        if (maxTarget > 0) {
            long currentInTarget = 0;
            for (int s = 0; s < target.getSlots(); s++) {
                ItemStack st = target.getStackInSlot(s);
                if (!st.isEmpty() && matchesItem(st, filterStack, fuzzy)) {
                    currentInTarget += st.getCount();
                }
            }
            allowedByTarget = maxTarget - currentInTarget;
            if (allowedByTarget <= 0) {
                return 0;
            }
        }

        int toTransfer = (int) Math.min(budget, Math.min(availableFromRs, allowedByTarget));
        int moved = 0;

        for (ItemResource res : matchedResources) {
            if (moved >= toTransfer) {
                break;
            }
            int want = toTransfer - moved;
            long simExtracted = storage.extract(res, want, Action.SIMULATE, Actor.EMPTY);
            if (simExtracted <= 0) {
                continue;
            }
            ItemStack stackToInsert = res.toItemStack(simExtracted);
            ItemStack simRemainder = insertIntoHandler(target, stackToInsert, true);
            int canAccept = stackToInsert.getCount() - simRemainder.getCount();
            if (canAccept <= 0) {
                continue;
            }

            long realExtracted = storage.extract(res, canAccept, Action.EXECUTE, Actor.EMPTY);
            if (realExtracted <= 0) {
                continue;
            }
            ItemStack realStack = res.toItemStack(realExtracted);
            ItemStack realRemainder = insertIntoHandler(target, realStack, false);
            int actuallyInserted = realStack.getCount() - realRemainder.getCount();
            if (!realRemainder.isEmpty()) {
                // 极端情况回存 RS2，绝不吞物
                storage.insert(ItemResource.ofItemStack(realRemainder), realRemainder.getCount(), Action.EXECUTE, Actor.EMPTY);
            }
            moved += actuallyInserted;
        }
        return moved;
    }

    private static int exportOneFluid(
            StorageNetworkComponent storage,
            IFluidHandler target,
            FluidStack filterFluid,
            int budgetMb,
            int minKeepMb,
            int maxTargetMb,
            boolean fuzzy
    ) {
        List<FluidResource> matched = new ArrayList<>();
        long totalInRs = 0;
        if (!fuzzy) {
            FluidResource exact = new FluidResource(filterFluid.getFluid(), filterFluid.getComponentsPatch());
            long amount = storage.get(exact);
            if (amount > 0) {
                matched.add(exact);
                totalInRs = amount;
            }
        } else {
            Fluid targetType = filterFluid.getFluid();
            for (ResourceAmount ra : storage.getAll()) {
                if (ra.resource() instanceof FluidResource fr && fr.fluid() == targetType && ra.amount() > 0) {
                    matched.add(fr);
                    totalInRs += ra.amount();
                }
            }
        }

        long availableFromRs = totalInRs - minKeepMb;
        if (availableFromRs <= 0 || matched.isEmpty()) {
            return 0;
        }

        long allowedByTarget = Long.MAX_VALUE;
        if (maxTargetMb > 0) {
            long currentInTarget = 0;
            for (int t = 0; t < target.getTanks(); t++) {
                FluidStack ft = target.getFluidInTank(t);
                if (!ft.isEmpty() && matchesFluid(ft, filterFluid, fuzzy)) {
                    currentInTarget += ft.getAmount();
                }
            }
            allowedByTarget = maxTargetMb - currentInTarget;
            if (allowedByTarget <= 0) {
                return 0;
            }
        }

        int toTransfer = (int) Math.min(budgetMb, Math.min(availableFromRs, allowedByTarget));
        int moved = 0;

        for (FluidResource res : matched) {
            if (moved >= toTransfer) {
                break;
            }
            int want = toTransfer - moved;
            long simExtracted = storage.extract(res, want, Action.SIMULATE, Actor.EMPTY);
            if (simExtracted <= 0) {
                continue;
            }
            FluidStack fluidStack = new FluidStack(res.fluid().builtInRegistryHolder(), (int) simExtracted, res.components());
            int canFill = target.fill(fluidStack, IFluidHandler.FluidAction.SIMULATE);
            if (canFill <= 0) {
                continue;
            }
            long realExtracted = storage.extract(res, canFill, Action.EXECUTE, Actor.EMPTY);
            if (realExtracted <= 0) {
                continue;
            }
            FluidStack realFluid = new FluidStack(res.fluid().builtInRegistryHolder(), (int) realExtracted, res.components());
            int filled = target.fill(realFluid, IFluidHandler.FluidAction.EXECUTE);
            int leftover = (int) realExtracted - filled;
            if (leftover > 0) {
                storage.insert(res, leftover, Action.EXECUTE, Actor.EMPTY);
            }
            moved += filled;
        }
        return moved;
    }

    private static ItemStack insertIntoHandler(IItemHandler handler, ItemStack stack, boolean simulate) {
        ItemStack remaining = stack.copy();
        for (int slot = 0; slot < handler.getSlots() && !remaining.isEmpty(); slot++) {
            remaining = handler.insertItem(slot, remaining, simulate);
        }
        return remaining;
    }

    public static boolean matchesItem(ItemStack a, ItemStack b, boolean fuzzy) {
        if (fuzzy) {
            return a.is(b.getItem());
        }
        return ItemStack.isSameItemSameComponents(a, b);
    }

    public static boolean matchesFluid(FluidStack a, FluidStack b, boolean fuzzy) {
        if (fuzzy) {
            return a.getFluid() == b.getFluid();
        }
        return FluidStack.isSameFluidSameComponents(a, b);
    }
}
