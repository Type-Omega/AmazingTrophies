package com.typeomega.amazingtrophies.api;

import com.google.gson.JsonObject;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import java.util.function.BiConsumer;

/** One handler instance per definition family and reload. */
public abstract class ConditionHandler {
    private String owner;
    private BiConsumer<String,ServerPlayer> listener;
    public abstract String getID();
    public abstract void parse(String id, JsonObject json);
    public final String getOwner() { return owner; }
    protected final BiConsumer<String,ServerPlayer> getListener() { return listener; }
    public final void bind(String family, BiConsumer<String,ServerPlayer> callback) { owner=family; listener=callback; }
    protected boolean isFMLEventHandler() { return false; }
    protected boolean isForgeEventHandler() { return false; }
    private boolean registered;
    public void registerAsEventHandler() {
        if (!registered && (isFMLEventHandler() || isForgeEventHandler())) {
            MinecraftForge.EVENT_BUS.register(this); registered = true;
        }
    }
    public void unregisterAsEventHandler() {
        if (registered) MinecraftForge.EVENT_BUS.unregister(this);
        registered = false;
    }
}
