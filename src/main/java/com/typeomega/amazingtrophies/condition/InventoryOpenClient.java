package com.typeomega.amazingtrophies.condition;

import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid="amazingtrophies",value=Dist.CLIENT)
public final class InventoryOpenClient {
    @SubscribeEvent public static void open(ScreenEvent.Init.Post e) {
        if(e.getScreen() instanceof InventoryScreen || e.getScreen() instanceof CreativeModeInventoryScreen)
            InventoryOpen.CHANNEL.sendToServer(new InventoryOpen.Opened());
    }
    private InventoryOpenClient() {}
}
