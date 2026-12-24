package com.rs2wirelessio;

import com.mojang.serialization.Codec;
import com.rs2wirelessio.block.AbstractPanelBlock;
import com.rs2wirelessio.block.HostPanelBlock;
import com.rs2wirelessio.block.HostPanelBlockEntity;
import com.rs2wirelessio.block.IoPanelBlock;
import com.rs2wirelessio.block.IoPanelBlockEntity;
import com.rs2wirelessio.menu.IoPanelMenu;
import com.rs2wirelessio.menu.OverviewMenu;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 模组全量注册表：3 种薄面板方块/物品、2 种方块实体、2 种菜单、1 个预填频道组件、1 个创造模式标签页
 */
public final class ModRegistries {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Rs2WirelessIoMod.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Rs2WirelessIoMod.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Rs2WirelessIoMod.MOD_ID);
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, Rs2WirelessIoMod.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> CREATIVE_TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Rs2WirelessIoMod.MOD_ID);
    public static final DeferredRegister.DataComponents DATA_COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Rs2WirelessIoMod.MOD_ID);

    private static BlockBehaviour.Properties panelProps() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(1.5F, 6.0F)
                .sound(SoundType.METAL)
                .noOcclusion()
                .lightLevel(AbstractPanelBlock::getPanelLightLevel);
    }

    // 3 种独立面板方块
    public static final DeferredBlock<HostPanelBlock> HOST_PANEL_BLOCK =
            BLOCKS.register("wireless_host_panel", () -> new HostPanelBlock(panelProps()));
    public static final DeferredBlock<IoPanelBlock> IMPORTER_PANEL_BLOCK =
            BLOCKS.register("wireless_importer_panel", () -> new IoPanelBlock(panelProps(), true));
    public static final DeferredBlock<IoPanelBlock> EXPORTER_PANEL_BLOCK =
            BLOCKS.register("wireless_exporter_panel", () -> new IoPanelBlock(panelProps(), false));

    // 对应物品
    public static final DeferredItem<BlockItem> HOST_PANEL_ITEM =
            ITEMS.registerSimpleBlockItem("wireless_host_panel", HOST_PANEL_BLOCK);
    public static final DeferredItem<BlockItem> IMPORTER_PANEL_ITEM =
            ITEMS.registerSimpleBlockItem("wireless_importer_panel", IMPORTER_PANEL_BLOCK);
    public static final DeferredItem<BlockItem> EXPORTER_PANEL_ITEM =
            ITEMS.registerSimpleBlockItem("wireless_exporter_panel", EXPORTER_PANEL_BLOCK);

    // 方块实体
    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HostPanelBlockEntity>> HOST_PANEL_BE =
            BLOCK_ENTITIES.register("wireless_host_panel", () ->
                    BlockEntityType.Builder.of(HostPanelBlockEntity::new, HOST_PANEL_BLOCK.get()).build(null));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<IoPanelBlockEntity>> IO_PANEL_BE =
            BLOCK_ENTITIES.register("wireless_io_panel", () ->
                    BlockEntityType.Builder.of(IoPanelBlockEntity::new,
                            IMPORTER_PANEL_BLOCK.get(), EXPORTER_PANEL_BLOCK.get()).build(null));

    // 菜单
    public static final DeferredHolder<MenuType<?>, MenuType<IoPanelMenu>> IO_PANEL_MENU =
            MENUS.register("io_panel_menu", () -> IMenuTypeExtension.create(IoPanelMenu::fromNetwork));
    public static final DeferredHolder<MenuType<?>, MenuType<OverviewMenu>> OVERVIEW_MENU =
            MENUS.register("overview_menu", () -> IMenuTypeExtension.create(OverviewMenu::fromNetwork));

    // DataComponent：用于 Shift+右键主站预填频道名
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> PRESET_CHANNEL =
            DATA_COMPONENTS.registerComponentType("preset_channel", builder ->
                    builder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    // 创造模式标签页
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB =
            CREATIVE_TABS.register("main", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.rs2wirelessio"))
                    .icon(() -> HOST_PANEL_ITEM.get().getDefaultInstance())
                    .displayItems((params, output) -> {
                        output.accept(HOST_PANEL_ITEM.get());
                        output.accept(IMPORTER_PANEL_ITEM.get());
                        output.accept(EXPORTER_PANEL_ITEM.get());
                    })
                    .build());

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
        CREATIVE_TABS.register(modBus);
        DATA_COMPONENTS.register(modBus);
    }
}
