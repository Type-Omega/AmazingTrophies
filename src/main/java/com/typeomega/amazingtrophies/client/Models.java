package com.typeomega.amazingtrophies.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.typeomega.amazingtrophies.api.ItemDefinition;
import com.typeomega.amazingtrophies.api.TrophyModelHandler;
import com.typeomega.amazingtrophies.condition.LegacyNames;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.registries.ForgeRegistries;
import javax.annotation.Nullable;
import java.time.Instant;
import java.time.ZoneId;

final class Models {
    private Models(){}
    static double number(JsonObject json,String key,double defaultValue) {
        double val=json.has(key)?json.get(key).getAsDouble():defaultValue;
        if(!Double.isFinite(val)) throw new IllegalArgumentException("Non-finite "+key);
        return val;
    }
    static class Pedestal extends TrophyModelHandler {
        private static final ResourceLocation BASE=ClientTrophies.resource("trophy_pedestal.obj","models/");
        private static final ResourceLocation TEX=ClientTrophies.resource("trophy_pedestal.png","textures/blocks/");
        @Override public void render(PoseStack p, MultiBufferSource b,int light,int overlay,int rot,@Nullable String name,long time,float dt) {
            p.pushPose();
            try {
                p.mulPose(Axis.YP.rotationDegrees(rot*22.5F));
                ModelGeometry.load(BASE).draw(p,b.getBuffer(RenderType.entityCutout(TEX)),light,overlay);
                if(name==null || name.isEmpty() || time==0) return;
                p.mulPose(Axis.YP.rotationDegrees(180));
                p.translate(0,-.5,.376);
                p.scale(.00625F,-.00625F,.00625F);
                Font font=Minecraft.getInstance().font;
                String date=Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate().toString();
                for(int i=0;i<2;i++) {
                    String text=i==0 ? name:date;
                    font.drawInBatch(text,-(font.width(text)/2),i==0?-34:-24,0xff000000,false,p.last().pose(),b,Font.DisplayMode.NORMAL,0,light);
                }
            } finally {p.popPose();}
        }
    }
    static final class Basic extends Pedestal {
        private ResourceLocation model,texture;
        @Override public void parse(String id,JsonObject json) {
            model=ClientTrophies.resource(json.get("model").getAsString(),"models/");
            texture=ClientTrophies.resource(json.get("texture").getAsString(),"textures/blocks/");
        }
        @Override public void render(PoseStack p,MultiBufferSource b,int light,int overlay,int rot,String name,long time,float dt) {
            super.render(p,b,light,overlay,rot,name,time,dt);
            p.pushPose();
            try {
                p.mulPose(Axis.YP.rotationDegrees(rot*22.5F));
                ModelGeometry.load(model).draw(p,b.getBuffer(RenderType.entityCutout(texture)),light,overlay);
            } finally {p.popPose();}
        }
    }
    static final class ItemFigure extends Pedestal {
        private ItemStack stack; private double dx,dy,dz; private float scale,yaw;
        private boolean block;
        @Override public void parse(String id,JsonObject json) {
            stack=new ItemDefinition(json.get("registryName").getAsString(),json.has("meta")?json.get("meta").getAsInt():0,
                    json.has("nbt")?json.get("nbt").getAsString():null).getAsStack();
            if(stack.isEmpty()) throw new IllegalArgumentException("Unknown trophy item");
            block=stack.getItem() instanceof BlockItem;
            scale=(float)number(json,"scale",block?1.375:.6875);
            dx=number(json,"xOffset",0);dz=number(json,"zOffset",0);dy=number(json,"yOffset",scale*.125-.1875);
            yaw=(float)number(json,"yawOffset",0);
        }
        @Override public void render(PoseStack p,MultiBufferSource b,int light,int overlay,int rot,String name,long time,float dt) {
            super.render(p,b,light,overlay,rot,name,time,dt);
            p.pushPose();
            try {
                p.translate(dx,dy,dz);
                p.mulPose(Axis.YP.rotationDegrees(22.5F*rot+yaw));
                float itemScale=scale*(block?.25F:.5F);
                p.scale(itemScale,itemScale,itemScale);
                // The old dropped sprite starts at -1/4, not -1/2 like a centered baked model.
                if(!block) p.translate(0,.25,.0109375);
                var mc=Minecraft.getInstance();
                mc.getItemRenderer().renderStatic(stack,ItemDisplayContext.NONE,light,overlay,p,b,mc.level,0);
            } finally {p.popPose();}
        }
        @Override public AABB getRenderBoundingBox(double x,double y,double z) {
            double r=Math.abs(scale);
            return new AABB(x-.5,y-.5,z-.5,x+.5,y+.5,z+.5).minmax(new AABB(x+dx-r,y+dy-r,z+dz-r,x+dx+r,y+dy+r,z+dz+r));
        }
    }
    static final class EntityFigure extends Pedestal {
        private String entityName;
        private ResourceLocation typeId;
        private CompoundTag extra;
        private double dy;
        private float scale,yaw;
        private Entity entity;
        private boolean failed;
        @Override public void parse(String id,JsonObject json) {
            entityName=json.get("entity").getAsString();
            typeId=LegacyNames.entityId(entityName);
            dy=number(json,"yOffset",-.1875);scale=(float)number(json,"scale",.34375);
            yaw=(float)number(json,"yawOffset",180);
            try {extra=TagParser.parseTag(json.has("nbt")?json.get("nbt").getAsString():"{}");}
            catch(Exception ex){throw new IllegalArgumentException("Invalid figure SNBT",ex);}
        }
        private Entity entity() {
            ClientLevel level=Minecraft.getInstance().level;
            if(level==null||failed) return null;
            if(entity!=null && entity.level()==level) return entity;
            try {
                if(typeId!=null && ForgeRegistries.ENTITY_TYPES.containsKey(typeId)) entity=ForgeRegistries.ENTITY_TYPES.getValue(typeId).create(level);
                else {
                    Class<?> target=Class.forName(entityName,false,EntityFigure.class.getClassLoader());
                    if(!Entity.class.isAssignableFrom(target)) throw new IllegalArgumentException("Not an Entity class");
                    for(var type:ForgeRegistries.ENTITY_TYPES) {
                        Entity candidate;
                        try {candidate=type.create(level);} catch(RuntimeException ignored){continue;}
                        if(candidate!=null && candidate.getClass()==target){entity=candidate;break;}
                    }
                }
                if(entity==null) throw new IllegalArgumentException("Entity cannot be constructed for display");
                if(!extra.isEmpty()) {
                    CompoundTag base=entity.saveWithoutId(new CompoundTag());
                    base.merge(extra);
                    entity.load(base);
                }
            } catch(Exception ex){failed=true;ClientTrophies.LOG.warn("Cannot instantiate trophy entity {}: {}",entityName,ex.toString());return null;}
            return entity;
        }
        @Override public void render(PoseStack p,MultiBufferSource b,int light,int overlay,int rot,String name,long time,float dt) {
            super.render(p,b,light,overlay,rot,name,time,dt);
            var e=entity();
            if(e==null) return;
            p.pushPose();
            try {
                float angle=yaw-22.5F*rot;
                p.translate(0,dy,0); p.scale(scale,scale,scale);
                e.setYRot(angle);e.yRotO=angle;
                if(e instanceof LivingEntity living){living.yBodyRot=angle;living.yBodyRotO=angle;living.yHeadRot=angle;living.yHeadRotO=angle;}
                if(e instanceof EnderDragon dragon) {
                    dragon.posPointer=0;
                    for(double[] hist:dragon.positions){hist[0]=angle-180.;hist[1]=0;hist[2]=0;}
                }
                var dispatch=Minecraft.getInstance().getEntityRenderDispatcher();
                if(e instanceof FishingHook) {
                    // Vanilla skips the bobber without a live angler; render its sprite, never a world-spanning line.
                    p.mulPose(dispatch.cameraOrientation());
                    p.mulPose(Axis.YP.rotationDegrees(180));
                    var out=b.getBuffer(RenderType.entityCutoutNoCull(new ResourceLocation("minecraft","textures/entity/fishing_hook.png")));
                    var last=p.last();
                    int[][] coords={{0,0},{1,0},{1,1},{0,1}};
                    for(int[] uv:coords) out.vertex(last.pose(),(uv[0]-.5F)*.5F,(uv[1]-.5F)*.5F,0).color(255,255,255,255)
                        .uv(uv[0],1-uv[1]).overlayCoords(overlay).uv2(light).normal(last.normal(),0,1,0).endVertex();
                } else {
                    var renderer=dispatch.getRenderer(e);
                    renderer.render(e,angle,dt,p,b,light);
                }
            } catch(RuntimeException ex) {
                failed=true;ClientTrophies.LOG.warn("Entity renderer failed for {}: {}",entityName,ex.toString());
            } finally {p.popPose();}
        }
        @Override public AABB getRenderBoundingBox(double x,double y,double z) {
            var e=entity();
            if(e==null) return super.getRenderBoundingBox(x,y,z);
            double r=Math.abs(scale)*Math.max(e.getBbWidth(),e.getBbHeight());
            return new AABB(x-.5,y-.5,z-.5,x+.5,y+.5,z+.5).minmax(new AABB(x-r,y+dy-r,z-r,x+r,y+dy+r,z+r));
        }
    }
}
