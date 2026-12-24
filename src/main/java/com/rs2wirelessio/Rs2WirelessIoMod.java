package com.rs2wirelessio;

import com.rs2wirelessio.client.IoPanelScreen;
import com.rs2wirelessio.client.OverviewScreen;
import com.rs2wirelessio.network.ModPayloads;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * RS2 无线输入输出模组主入口（MC 1.21.1 NeoForge）
 */
@Mod(Rs2WirelessIoMod.MOD_ID)
public class Rs2WirelessIoMod {
    public static final String MOD_ID = "rs2wirelessio";

    public Rs2WirelessIoMod(IEventBus modBus) {
        ModRegistries.register(modBus);
        modBus.addListener(this::registerPayloads);
    }

    private void registerPayloads(RegisterPayloadHandlersEvent event) {
        ModPayloads.register(event);
    }

    @EventBusSubscriber(modid = MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static class ClientEvents {
        @SubscribeEvent
        public static void registerScreens(RegisterMenuScreensEvent event) {
            event.register(ModRegistries.IO_PANEL_MENU.get(), IoPanelScreen::new);
            event.register(ModRegistries.OVERVIEW_MENU.get(), OverviewScreen::new);
        }
    }
}
