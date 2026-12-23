package com.typeomega.amazingtrophies.condition;

import com.google.gson.JsonObject;
import com.typeomega.amazingtrophies.Definitions;
import com.typeomega.amazingtrophies.api.ConditionHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.*;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.*;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import java.lang.reflect.Field;
import java.util.*;
import java.util.function.*;

public final class Conditions {
    private static final Map<JsonObject,Predicate<Object>> MATCHERS = Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile Set<String> active=Set.of();
    private static final Map<String,Supplier<ConditionHandler>> custom=new LinkedHashMap<>();
    private static final Map<String,Map<String,ConditionHandler>> bound=new HashMap<>();
    private static final Map<UUID,Map<StackKey,Integer>> inventory=new HashMap<>();
    private static final net.minecraftforge.common.ForgeConfigSpec.IntValue inventoryScanInterval;
    private static final net.minecraftforge.common.ForgeConfigSpec commonConfig;
    static {
        var builder = new net.minecraftforge.common.ForgeConfigSpec.Builder();
        inventoryScanInterval = builder.comment("Ticks between inventory comparisons (legacy GTNHLib default: 5).")
            .defineInRange("inventoryScanInterval",5,1,200);
        commonConfig = builder.build();
    }
    private static final Map<UUID,Class<?>> menus=new HashMap<>();
    private static class Radius {
        // Forge 47 exposes the originating entity on Detonate but not the vanilla explosion radius.
        private static final Field FIELD=ObfuscationReflectionHelper.findField(Explosion.class,"f_46017_");
    }
    public static void register() {
        net.minecraftforge.fml.ModLoadingContext.get().registerConfig(net.minecraftforge.fml.config.ModConfig.Type.COMMON,commonConfig);
        MinecraftForge.EVENT_BUS.register(Conditions.class); InventoryOpen.register();
    }
    public static synchronized void registerConditionHandler(Supplier<ConditionHandler> factory) {
        String type=factory.get().getID();
        if (Filters.TYPES.contains(type) || custom.putIfAbsent(type,factory)!=null)
            com.mojang.logging.LogUtils.getLogger().error("Condition type {} is already registered",type);
    }
    private static final Map<String,Map<String,BuiltinHandler>> builtins=new HashMap<>();
    private static final Map<String,Map<String,ConditionHandler>> previews=new HashMap<>();
    private static final Set<String> manualTypes=new HashSet<>();
    private static final Map<String,BiConsumer<String,ServerPlayer>> callbacks=new HashMap<>();
    private static final class BuiltinHandler extends ConditionHandler {
        private final String type;
        private final Map<String,Predicate<Object>> extra=new LinkedHashMap<>();
        BuiltinHandler(String family,String type) {
            this.type=type;
            bind(family,(key,player)->{
                var callback=callbacks.get(family);
                if(callback!=null)callback.accept(key,player);
            });
        }
        @Override public String getID() { return type; }
        @Override public void parse(String id,JsonObject definition) {
            var c=definition.deepCopy(); c.addProperty("type",type); Conditions.validate(id,c);
            extra.putIfAbsent(id,Filters.parse(c)); manualTypes.add(type);
        }
        void publish(Object value,ServerPlayer p) {
            for (var rule:extra.entrySet()) if(rule.getValue().test(value))getListener().accept(rule.getKey(),p);
        }
    }
    public static synchronized Set<String> ids() {
        var all=new TreeSet<String>(Filters.TYPES);all.addAll(custom.keySet());return Collections.unmodifiableSet(all);
    }
    public static synchronized Collection<ConditionHandler> handlers(String owner) {
        return ids().stream().map(id->getHandler(owner,id)).toList();
    }
    public static synchronized ConditionHandler getHandler(String owner,String type) {
        if (type==null || !Set.of("achievements","trophies").contains(owner))return null;
        if(Filters.TYPES.contains(type))return builtins.computeIfAbsent(owner,f->new HashMap<>())
            .computeIfAbsent(type,t->new BuiltinHandler(owner,t));
        var live=customHandler(owner,type);
        if(live!=null)return live;
        var factory=custom.get(type);if(factory==null)return null;
        return previews.computeIfAbsent(owner,f->new HashMap<>()).computeIfAbsent(type,t->{
            var h=factory.get();h.bind(owner,(id,p)->{
                var callback=callbacks.get(owner);if(callback!=null)callback.accept(id,p);
            });return h;
        });
    }
    public static synchronized ConditionHandler customHandler(String owner,String id) {
        return bound.getOrDefault(owner,Map.of()).get(id);
    }
    public static synchronized Collection<ConditionHandler> customHandlers(String owner) {
        return List.copyOf(bound.getOrDefault(owner,Map.of()).values());
    }
    public static void validate(JsonObject c) { validate("",c); }
    public static void validate(String id,JsonObject c) {
        String type=Filters.required(c,"type");
        if (!Filters.TYPES.contains(type)) {
            var ext=custom.get(type);
            if(ext==null) throw new IllegalArgumentException("Unknown condition type: "+type);
            // Validate in a disposable instance so discarded/duplicate definitions never install listeners.
            var verifier=ext.get(); verifier.bind("validate",(ignored,p)->{}); verifier.parse(id,c); return;
        }
        if (type.equals("achievement") && !c.has("id")) c.addProperty("id",id);
        if ((type.equals("block.place") || type.equals("block.break")) && !c.has("block")) c.addProperty("block",id);
        MATCHERS.put(c, Filters.parse(c));
    }
    private static void unbind() {
        for (var family:bound.values()) for (var h:family.values()) h.unregisterAsEventHandler();
        bound.clear();
    }
    public static synchronized void reload() {
        unbind(); MATCHERS.clear(); active=Set.of(); inventory.clear(); menus.clear();
    }
    public static synchronized void bindCustom(Map<String,JsonObject> trophies,Map<String,JsonObject> achievements,
            BiConsumer<String,ServerPlayer> award,BiConsumer<String,ServerPlayer> grant) {
        unbind(); callbacks.put("trophies",award);callbacks.put("achievements",grant); var types=new HashSet<String>();
        bind("trophies",trophies,award,types); bind("achievements",achievements,grant,types);
        active=Set.copyOf(types); inventory.clear(); menus.clear();
    }
    private static void bind(String family,Map<String,JsonObject> defs,BiConsumer<String,ServerPlayer> callback,Set<String> types) {
        var handlers=new LinkedHashMap<String,ConditionHandler>();
        for(var e:custom.entrySet()) { var h=e.getValue().get();h.bind(family,callback);handlers.put(e.getKey(),h); }
        for(var en:defs.entrySet()) {
            var elem=en.getValue().get("condition"); if(elem==null || !elem.isJsonObject())continue;
            var c=elem.getAsJsonObject(); if(!c.has("type"))continue; String type=Filters.required(c,"type");
            types.add(type); var h=handlers.get(type); if(h!=null) h.parse(en.getKey(),c);
        }
        for(var h:handlers.values())h.registerAsEventHandler();
        bound.put(family,handlers);
    }
    static void fire(String type,ServerPlayer p,Object value) {
        if (active.contains(type)) Definitions.trigger(type,p,c->MATCHERS.computeIfAbsent(c,Filters::parse).test(value));
        if(manualTypes.contains(type))for(var family:builtins.values()) {
            var handler=family.get(type); if(handler!=null)handler.publish(value,p);
        }
    }
    static void openedInventory(ServerPlayer p) {
        var outer=p.getPersistentData();var persisted=outer.getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
        if (persisted.getBoolean("amazingtrophies:opened_inventory"))return;
        persisted.putBoolean("amazingtrophies:opened_inventory",true);
        outer.put(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG,persisted);
        fire("achievement",p,"achievement.openInventory");
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void advancement(AdvancementEvent.AdvancementEarnEvent e) {
        if(e.getEntity() instanceof ServerPlayer p) fire("achievement",p,e.getAdvancement().getId().toString());
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void attack(LivingAttackEvent e) {
        Entity source=e.getSource().getEntity();
        if(source instanceof ServerPlayer p) fire("attack.entity",p,new Filters.Hit(e.getSource(),e.getEntity(),e.getAmount()));
        if(e.getEntity() instanceof ServerPlayer p && source instanceof LivingEntity)
            fire("attack.player",p,new Filters.Hit(e.getSource(),source,e.getAmount()));
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void breakBlock(BlockEvent.BreakEvent e) {
        if(e.getPlayer() instanceof ServerPlayer p && !(p instanceof FakePlayer)) fire("block.break",p,e.getState());
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void place(BlockEvent.EntityPlaceEvent e) {
        if(e.getEntity() instanceof ServerPlayer p && !(p instanceof FakePlayer)) fire("block.place",p,e.getPlacedBlock());
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void death(LivingDeathEvent e) {
        if(e.getSource().getEntity() instanceof ServerPlayer p) fire("kill",p,e.getEntity());
        if(e.getEntity() instanceof ServerPlayer p) fire("death",p,e.getSource());
    }
    @SubscribeEvent public static void explosion(ExplosionEvent.Detonate e) {
        if((active.contains("explosion") || manualTypes.contains("explosion")) && e.getExplosion().getDirectSourceEntity() instanceof ServerPlayer p) {
            try { fire("explosion",p,Radius.FIELD.getFloat(e.getExplosion())); }
            catch(IllegalAccessException ex) { throw new IllegalStateException(ex); }
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void interact(PlayerInteractEvent.EntityInteract e) {
        if(e.getEntity() instanceof ServerPlayer p && e.getHand()==InteractionHand.MAIN_HAND) fire("interact.entity",p,e.getTarget());
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void fall(LivingFallEvent e) {
        if(e.getEntity() instanceof ServerPlayer p) fire("fall",p,e.getDistance());
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void heal(LivingHealEvent e) {
        if(e.getEntity() instanceof ServerPlayer p) fire("heal",p,e.getAmount());
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void pearl(EntityTeleportEvent.EnderPearl e) {
        var p=(ServerPlayer)e.getPlayer();fire("enderpearl",p,p.distanceToSqr(e.getTargetX(),e.getTargetY(),e.getTargetZ()));
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void xp(PlayerXpEvent.PickupXp e) {
        if(e.getEntity() instanceof ServerPlayer p) fire("xp",p,e.getOrb().getValue());
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void lightning(EntityStruckByLightningEvent e) {
        if(e.getEntity() instanceof ServerPlayer p)fire("lightning",p,0);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void join(EntityJoinLevelEvent e) {
        if(e.getEntity() instanceof ServerPlayer p)fire("dimension.join",p,new Filters.Dimension(e.getLevel().dimension().location().toString(),
            e.getLevel().dimensionTypeRegistration().unwrapKey().map(k->k.location().toString()).orElse("")));
    }
    @SubscribeEvent public static void open(PlayerContainerEvent.Open e) {
        if(e.getEntity() instanceof ServerPlayer p && (active.contains("container.open") || manualTypes.contains("container.open"))) {
            var m=e.getContainer(); var prev=menus.put(p.getUUID(),m.getClass());
            if(prev!=m.getClass())fire("container.open",p,m);
        }
    }
    @SubscribeEvent public static void close(PlayerContainerEvent.Close e) { if(e.getEntity() instanceof ServerPlayer p)menus.remove(p.getUUID()); }
    private static void item(String type,Entity e,ItemStack stack) {
        if(e instanceof ServerPlayer p && !stack.isEmpty())fire(type,p,new Filters.StackCount(stack,stack.getCount()));
    }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void drop(ItemTossEvent e) { item("item.drop",e.getPlayer(),e.getEntity().getItem()); }
    @SubscribeEvent public static void pickup(PlayerEvent.ItemPickupEvent e) { item("item.pickup",e.getEntity(),e.getStack()); }
    @SubscribeEvent public static void craft(PlayerEvent.ItemCraftedEvent e) { item("item.craft",e.getEntity(),e.getCrafting()); }
    @SubscribeEvent public static void smelt(PlayerEvent.ItemSmeltedEvent e) { item("item.smelt",e.getEntity(),e.getSmelting()); }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void useStart(LivingEntityUseItemEvent.Start e) { item("item.use.start",e.getEntity(),e.getItem()); }
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void useStop(LivingEntityUseItemEvent.Stop e) { item("item.use.stop",e.getEntity(),e.getItem()); }
    @SubscribeEvent public static void useFinish(LivingEntityUseItemEvent.Finish e) { item("item.use.finish",e.getEntity(),e.getItem()); }
    private record StackKey(Item item,net.minecraft.world.item.alchemy.Potion potion) {
        StackKey(ItemStack s) { this(s.getItem(),s.getItem() instanceof net.minecraft.world.item.PotionItem?net.minecraft.world.item.alchemy.PotionUtils.getPotion(s):null); }
        ItemStack stack() {
            var s=new ItemStack(item);
            if(potion!=null)net.minecraft.world.item.alchemy.PotionUtils.setPotion(s,potion); return s;
        }
    }
    private static Map<StackKey,Integer> count(ServerPlayer p) {
        var counts=new HashMap<StackKey,Integer>();
        for(int i=0;i<p.getInventory().getContainerSize();i++){
            var s=p.getInventory().getItem(i); if(!s.isEmpty())counts.merge(new StackKey(s),s.getCount(),Integer::sum);
        }
        var craft=p.inventoryMenu.getCraftSlots();
        for (int i=0;i<craft.getContainerSize();i++) {
            var stack=craft.getItem(i); if (!stack.isEmpty()) counts.merge(new StackKey(stack),stack.getCount(),Integer::sum);
        }
        var cursor=p.containerMenu.getCarried();
        if (!cursor.isEmpty()) counts.merge(new StackKey(cursor),cursor.getCount(),Integer::sum);
        return counts;
    }
    private static boolean trackInventory() { return active.contains("inventory.add") || active.contains("inventory.remove") || active.contains("inventory.total") || manualTypes.contains("inventory.add") || manualTypes.contains("inventory.remove") || manualTypes.contains("inventory.total"); }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        inventory.remove(e.getEntity().getUUID());menus.remove(e.getEntity().getUUID());
    }
    @SubscribeEvent public static void inventory(TickEvent.PlayerTickEvent e) {
        if(e.phase!=TickEvent.Phase.END || !(e.player instanceof ServerPlayer p) || !trackInventory() || p.tickCount % inventoryScanInterval.get() != 0)return;
        var now=count(p);var prev=inventory.put(p.getUUID(),now);if(prev==null)return;
        var keys=new HashSet<>(prev.keySet());keys.addAll(now.keySet());
        for(var key:keys) {
            int total=now.getOrDefault(key,0), diff=total-prev.getOrDefault(key,0);
            if(diff==0)continue;
            var stack=key.stack();
            if(diff>0) { fire("inventory.add",p,new Filters.StackCount(stack,diff));fire("inventory.total",p,new Filters.StackCount(stack,total)); }
            else fire("inventory.remove",p,new Filters.StackCount(stack,-diff));
        }
    }
    private Conditions() {}
}
