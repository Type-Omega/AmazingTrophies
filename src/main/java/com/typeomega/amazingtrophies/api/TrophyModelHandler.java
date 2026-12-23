package com.typeomega.amazingtrophies.api;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.AABB;
import javax.annotation.Nullable;

/** Client-side extension. The transform origin is the center of the trophy block. */
public abstract class TrophyModelHandler {
    public void parse(String id, JsonObject json) {}
    public AABB getRenderBoundingBox(double x, double y, double z) {
        return new AABB(x - 4.5, y - 4.5, z - 4.5, x + 4.5, y + 4.5, z + 4.5);
    }
    public abstract void render(PoseStack pose, MultiBufferSource buffers, int light, int overlay,
        int rotation, @Nullable String name, long time, float partialTick);
}
