package com.typeomega.amazingtrophies.condition;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

// Since 1.12 the vanilla client no longer reports opening its own inventory to the server.
final class InventoryOpen {
    private static final String PROTOCOL="1";
    static final SimpleChannel CHANNEL=NetworkRegistry.newSimpleChannel(
        new ResourceLocation("amazingtrophies","inventory_open"),()->PROTOCOL,PROTOCOL::equals,PROTOCOL::equals);
    record Opened() {}
    static void register() {
        CHANNEL.messageBuilder(Opened.class,0,NetworkDirection.PLAY_TO_SERVER)
            .encoder((msg,buf)->{}).decoder(buf->new Opened())
            .consumerMainThread((msg,ctx)->{
                var p=ctx.get().getSender();
                if(p!=null && p.containerMenu==p.inventoryMenu && p.isAlive())Conditions.openedInventory(p);
            }).add();
    }
    private InventoryOpen() {}
}
