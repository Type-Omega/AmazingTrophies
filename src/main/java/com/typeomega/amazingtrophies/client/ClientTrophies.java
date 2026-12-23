package com.typeomega.amazingtrophies.client;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.logging.LogUtils;
import com.typeomega.amazingtrophies.AmazingTrophies;
import com.typeomega.amazingtrophies.api.AmazingTrophiesAPI;
import com.typeomega.amazingtrophies.api.TrophyModelHandler;
import com.typeomega.amazingtrophies.api.TrophyProperties;
import com.typeomega.amazingtrophies.trophy.BlockTrophy;
import com.typeomega.amazingtrophies.trophy.TileEntityTrophy;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import javax.annotation.Nullable;
import java.util.*;
import java.util.function.Consumer;
import java.util.function.Supplier;

@Mod.EventBusSubscriber(modid=AmazingTrophies.MOD_ID, bus=Mod.EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class ClientTrophies {
    static final Logger LOG=LogUtils.getLogger();
    private static final Map<String,Supplier<? extends TrophyModelHandler>> TYPES=new LinkedHashMap<>();
    private static final Map<String,Entry> HANDLERS=new HashMap<>();
    private static final Models.Pedestal PEDESTAL=new Models.Pedestal();
    private static boolean rendering;
    static {
        registerTrophyModelHandlerProvider("pedestal",Models.Pedestal::new);
        registerTrophyModelHandlerProvider("basic",Models.Basic::new);
        registerTrophyModelHandlerProvider("entity",Models.EntityFigure::new);
        registerTrophyModelHandlerProvider("item",Models.ItemFigure::new);
        registerTrophyModelHandlerProvider("complex",ComplexFigure::new);
    }
    private record Entry(TrophyProperties source, @Nullable TrophyModelHandler handler){}
    private ClientTrophies(){}
    public static void registerTrophyModelHandlerProvider(String id, Supplier<? extends TrophyModelHandler> factory) {
        if(TYPES.putIfAbsent(id,factory)!=null) LOG.warn("Duplicate trophy model handler {}",id);
    }
    public static Set<String> getTrophyModelHandlerProviderIDs(){return Collections.unmodifiableSet(TYPES.keySet());}
    @Nullable public static Supplier<? extends TrophyModelHandler> getTrophyModelHandlerProvider(String id){return TYPES.get(id);}
    public static Collection<Supplier<? extends TrophyModelHandler>> getTrophyModelHandlerProviders(){return Collections.unmodifiableCollection(TYPES.values());}
    static ResourceLocation resource(String value,String prefix) {
        return new ResourceLocation(value.contains(":") ? value : AmazingTrophies.MOD_ID+":"+prefix+value);
    }
    @Nullable private static TrophyModelHandler resolve(@Nullable String id) {
        TrophyProperties def=id==null?null:AmazingTrophiesAPI.getTrophyProperties(id);
        if(def==null) return PEDESTAL;
        Entry cached=HANDLERS.get(id);
        if(cached!=null && cached.source==def) return cached.handler;
        TrophyModelHandler handler=null;
        try {
            JsonObject json=def.getModel();
            if(json!=null && json.size()>0) {
                String type=json.get("type").getAsString();
                Supplier<? extends TrophyModelHandler> factory=TYPES.get(type);
                if(factory==null) throw new IllegalArgumentException("Unknown model type: "+type);
                handler=factory.get();
                handler.parse(id,json);
            }
        } catch(RuntimeException ex) {
            LOG.warn("Invalid model for trophy {}: {}",id,ex.toString());
            handler=PEDESTAL;
        }
        HANDLERS.put(id,new Entry(def,handler));
        return handler;
    }
    public static AABB bounds(TileEntityTrophy tile) {
        if(tile.getTrophyId()==null||AmazingTrophiesAPI.getTrophyProperties(tile.getTrophyId())==null) return new AABB(tile.getBlockPos());
        TrophyModelHandler h=resolve(tile.getTrophyId());
        Vec3 center=Vec3.atCenterOf(tile.getBlockPos());
        return h==null ? new AABB(tile.getBlockPos()):h.getRenderBoundingBox(center.x,center.y,center.z);
    }
    private static void draw(@Nullable String id, String name,long time,int rotation,float partialTick,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
        // A data-defined item can itself be a trophy, and entity equipment can hold one.
        if(rendering) return;
        TrophyModelHandler h=resolve(id);
        if(h==null) return;
        rendering=true;
        pose.pushPose();
        try {
            pose.translate(.5,.5,.5);
            h.render(pose,buffers,light,overlay,rotation,name,time,partialTick);
        } finally {pose.popPose();rendering=false;}
    }
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(AmazingTrophies.TROPHY_ENTITY.get(),context -> (tile,pt,pose,buffers,light,overlay)->{
            boolean label=Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceToSqr(Vec3.atCenterOf(tile.getBlockPos()))<=1024;
            draw(tile.getTrophyId(),label?tile.getPlayerName():null,label?tile.getTime():0L,tile.getBlockState().getValue(BlockTrophy.ROTATION),pt,pose,buffers,light,overlay);
        });
    }
    @SubscribeEvent public static void packs(AddPackFindersEvent event) {ConfigAssets.discover(event);}
    @SubscribeEvent public static void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> {ModelGeometry.CACHE.clear();HANDLERS.clear();});
    }
    @Mod.EventBusSubscriber(modid=AmazingTrophies.MOD_ID, value=Dist.CLIENT)
    public static final class Sessions {
        @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut ignored){HANDLERS.clear();com.typeomega.amazingtrophies.Definitions.resetClient();}
    }
    public static void initializeItem(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;
            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if(renderer==null) {
                    var mc=Minecraft.getInstance();
                    renderer=new BlockEntityWithoutLevelRenderer(mc.getBlockEntityRenderDispatcher(),mc.getEntityModels()) {
                        @Override public void renderByItem(ItemStack stack,ItemDisplayContext context,PoseStack pose,MultiBufferSource buffers,int light,int overlay) {
                            var tag=stack.getTag();
                            draw(tag==null?null:tag.getString("trophyID"),tag==null?null:tag.getString("name"),tag==null?0L:tag.getLong("time"),12,0F,pose,buffers,light,overlay);
                        }
                    };
                }
                return renderer;
            }
        });
    }
}
