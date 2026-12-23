package com.typeomega.amazingtrophies.condition;

import com.google.gson.*;
import com.typeomega.amazingtrophies.api.ItemDefinition;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.*;
import java.util.function.Predicate;

final class Filters {
    record Hit(DamageSource source, Entity other, float damage) {}
    record StackCount(ItemStack stack, int count) {}
    record Dimension(String level, String provider) {}
    static final Set<String> TYPES = Set.of("achievement", "attack.entity", "attack.player", "block.break", "block.place",
        "death", "explosion", "interact.entity", "fall", "heal", "inventory.add", "inventory.remove", "inventory.total",
        "item.craft", "item.drop", "item.pickup", "item.smelt", "item.use.start", "item.use.stop", "item.use.finish",
        "dimension.join", "kill", "container.open", "xp", "lightning", "enderpearl");
    static String required(JsonObject o, String k) {
        if (!o.has(k) || !o.get(k).isJsonPrimitive()) throw new IllegalArgumentException("Missing or invalid " + k);
        return o.get(k).getAsString();
    }
    private static boolean bool(JsonObject o,String name) { return o.has(name) && o.get(name).getAsBoolean(); }
    private static int integer(JsonObject o,String name,int d) { return o.has(name)?o.get(name).getAsInt():d; }
    private static double number(JsonObject o,String name) {
        double n = o.has(name)?o.get(name).getAsDouble():0;
        if (!Double.isFinite(n)) throw new IllegalArgumentException("Invalid " + name);
        return n;
    }
    private static Set<String> strings(JsonObject o,String key,boolean required) {
        if (!o.has(key)) {
            if (required) throw new IllegalArgumentException("Missing " + key);
            return Set.of();
        }
        var e=o.get(key);
        if (e.isJsonPrimitive()) return Set.of(e.getAsString());
        var result=new HashSet<String>();
        for (var value:e.getAsJsonArray()) result.add(value.getAsString());
        return result;
    }
    private static Predicate<DamageSource> damageMatcher(JsonObject o,String key,String allow) {
        Set<String> entries=strings(o,key,false); boolean list=bool(o,allow);
        return s -> (entries.contains(s.getMsgId()) || s.typeHolder().unwrapKey().map(k->entries.contains(k.location().toString())).orElse(false)) == list;
    }
    private static Predicate<Entity> entityMatcher(JsonObject o,String key,boolean required,boolean allow,boolean livingOnly) {
        var ids=new HashSet<ResourceLocation>(); var classes=new HashSet<Class<?>>();
        for (String value:strings(o,key,required)) {
            var id=LegacyNames.entityId(value);
            if (id!=null) {
                // MISC also includes living entities (e.g. villagers, players); exclude only known non-living IDs.
                if (livingOnly && NON_LIVING.contains(id.toString())) throw new IllegalArgumentException("Expected living entity: "+value);
                ids.add(id); continue;
            }
            try {
                var clazz=Class.forName(value,false,Filters.class.getClassLoader());
                if (!(livingOnly?LivingEntity.class:Entity.class).isAssignableFrom(clazz)) throw new IllegalArgumentException("Invalid entity class: "+value);
                classes.add(clazz);
            } catch (ClassNotFoundException e) { throw new IllegalArgumentException("Unknown entity: "+value,e); }
        }
        return e->(ids.contains(ForgeRegistries.ENTITY_TYPES.getKey(e.getType())) || classes.contains(e.getClass())) == allow;
    }
    private static final Set<String> NON_LIVING=Set.of(("item item_frame glow_item_frame painting experience_orb firework_rocket eye_of_ender end_crystal ender_pearl spectral_arrow arrow snowball egg potion experience_bottle llama_spit trident fishing_bobber fireball small_fireball dragon_fireball shulker_bullet wither_skull evoker_fangs area_effect_cloud lightning_bolt tnt falling_block boat chest_boat minecart chest_minecart hopper_minecart furnace_minecart command_block_minecart tnt_minecart spawner_minecart leash_knot interaction text_display item_display block_display marker").split(" ")).stream().map(id->"minecraft:"+id).collect(java.util.stream.Collectors.toSet());
    private static Predicate<Object> stack(JsonObject o, boolean inventory) {
        String name=required(o,"item"); int meta=integer(o,"meta",ItemDefinition.WILDCARD);
        int count=inventory?integer(o,"count",1):1;
        String nbt=inventory || !o.has("nbt") || o.get("nbt").isJsonNull()?null:required(o,"nbt");
        ItemStack ref=new ItemDefinition(name,meta,nbt).getAsStack();
        var items=new HashSet<Item>(); items.add(ref.getItem());
        if (meta==ItemDefinition.WILDCARD) {
            String id=new ResourceLocation(name).toString();
            if (id.equals("minecraft:potion")) { items.add(Items.SPLASH_POTION); }
            // 1.13 split metadata-backed items such as coal or wool into distinct registry entries.
            for (int i=1;i<16;i++) {
                String part=net.minecraft.util.datafix.fixes.ItemStackTheFlatteningFix.updateItem(id,i);
                if (part!=null && !part.equals(id)) items.add(new ItemDefinition(name,i,nbt).getAsStack().getItem());
            }
        }
        return obj->{
            var in=(StackCount)obj;
            if (in.count()<count || !items.contains(in.stack().getItem())) return false;
            if (meta!=ItemDefinition.WILDCARD && in.stack().isDamageableItem() && ref.getDamageValue()!=in.stack().getDamageValue()) return false;
            if (meta!=ItemDefinition.WILDCARD && name.equals("minecraft:potion") && (meta!=0 || nbt==null)) {
                if (net.minecraft.world.item.alchemy.PotionUtils.getPotion(ref)!=net.minecraft.world.item.alchemy.PotionUtils.getPotion(in.stack())) return false;
            }
            if (nbt==null || nbt.isEmpty()) return true;
            var target=in.stack().getTag(); var wanted=ref.getTag();
            if (!in.stack().isDamageableItem()) return Objects.equals(wanted,target);
            // Damage was stored outside the compound in 1.7.10 and is already compared above.
            var left=wanted==null?new net.minecraft.nbt.CompoundTag():wanted.copy();
            var right=target==null?new net.minecraft.nbt.CompoundTag():target.copy(); left.remove("Damage"); right.remove("Damage");
            return left.equals(right);
        };
    }
    private static Predicate<Object> block(JsonObject o) {
        String id=required(o,"block");int meta=integer(o,"meta",32767);
        var target=LegacyNames.blockState(id,meta);
        if (meta!=32767) {
            // World-dependent flags (e.g. waterlogging) were not part of 1.7 metadata.
            return v->{
                BlockState s=(BlockState)v;
                if (!s.is(target.getBlock())) return false;
                for (var p:target.getProperties()) if (!p.getName().equals("waterlogged") && !s.getValue(p).equals(target.getValue(p))) return false;
                return true;
            };
        }
        var blocks=new HashSet<Block>(); blocks.add(target.getBlock());
        for(int m=0;m<16;m++) try { blocks.add(LegacyNames.blockState(id,m).getBlock()); } catch(IllegalArgumentException ignored) {}
        return v->blocks.contains(((BlockState)v).getBlock());
    }
    private static Predicate<Object> container(JsonObject o) {
        Set<String> ids=new HashSet<>(); var classes=new HashSet<Class<?>>();
        for (String v:strings(o,"containers",true)) {
            if (v.startsWith("net.minecraft.inventory.Container")) {
                String alias=switch(v.substring("net.minecraft.inventory.Container".length())) {
                    case "Beacon" -> "beacon"; case "Workbench" -> "crafting"; case "Repair" -> "anvil"; case "Enchantment" -> "enchantment";
                    case "BrewingStand" -> "brewing_stand"; case "Dispenser" -> "generic_3x3"; case "Furnace" -> "furnace";
                    case "Hopper" -> "hopper"; case "Merchant" -> "merchant"; case "HorseInventory", "Horse" -> "horse";
                    case "Chest" -> "chest"; case "Player" -> "inventory"; default -> null;
                };
                if (alias!=null) { ids.add("minecraft:"+alias); continue; }
            }
            var r=ResourceLocation.tryParse(v);
            if(r!=null && ForgeRegistries.MENU_TYPES.containsKey(r)) { ids.add(r.toString()); continue; }
            try {
                var c=Class.forName(v,false,Filters.class.getClassLoader());
                if(!AbstractContainerMenu.class.isAssignableFrom(c))throw new IllegalArgumentException("Not a menu: "+v);
                classes.add(c);
            } catch(ClassNotFoundException e) { throw new IllegalArgumentException("Unknown menu: "+v,e); }
        }
        return obj->{
            var m=(AbstractContainerMenu)obj;
            if (classes.contains(m.getClass())) return true;
            if (m instanceof net.minecraft.world.inventory.InventoryMenu) return ids.contains("minecraft:inventory");
            if (m instanceof net.minecraft.world.inventory.HorseInventoryMenu) return ids.contains("minecraft:horse");
            if (m instanceof net.minecraft.world.inventory.ChestMenu && ids.contains("minecraft:chest")) return true;
            return ids.contains(String.valueOf(ForgeRegistries.MENU_TYPES.getKey(m.getType())));
        };
    }
    static Predicate<Object> parse(JsonObject o) {
        String type=required(o,"type");
        if(type.startsWith("item."))return stack(o,false);
        if(type.startsWith("inventory."))return stack(o,true);
        return switch(type) {
            case "lightning" -> ignored->true;
            case "explosion","heal","xp","fall","enderpearl" -> {
                String k=type.equals("explosion")?"size":Set.of("heal","xp").contains(type)?"amount":"distance";
                double n=number(o,k), threshold=type.equals("enderpearl")?n*n:n;
                yield v->((Number)v).doubleValue()>=threshold;
            }
            case "block.break","block.place" -> block(o);
            case "achievement" -> {
                String id=required(o,"id");
                yield obj->com.typeomega.amazingtrophies.Definitions.matchesAchievement(id, (String)obj);
            }
            case "kill","interact.entity" -> {
                boolean interact=type.equals("interact.entity");
                var p=entityMatcher(o,"targets",interact,interact||bool(o,"isTargetsAllowList"),!interact); yield obj->p.test((Entity)obj);
            }
            case "attack.player","attack.entity" -> {
                double min=number(o,"damage");
                var d=damageMatcher(o,"damageTypes","isDamageTypesAllowList");
                var e=entityMatcher(o,"entities",false,bool(o,"isEntitiesAllowList"),true);
                yield obj->{ Hit h=(Hit)obj;return h.damage()>=min && d.test(h.source()) && e.test(h.other()); };
            }
            case "death" -> { var d=damageMatcher(o,"sources","isSourcesAllowList"); yield obj->d.test((DamageSource)obj); }
            case "container.open" -> container(o);
            case "dimension.join" -> {
                boolean hasId=o.has("id")&&!o.get("id").isJsonNull(), hasProvider=o.has("provider")&&!o.get("provider").isJsonNull();
                if (hasId==hasProvider) throw new IllegalArgumentException("Specify exactly one dimension id or provider");
                String key=required(o,hasId?"id":"provider");
                String dim=switch(key) { case "-1","net.minecraft.world.WorldProviderHell" -> "minecraft:the_nether"; case "0","net.minecraft.world.WorldProviderSurface" -> "minecraft:overworld"; case "1","net.minecraft.world.WorldProviderEnd" -> "minecraft:the_end"; default -> key; };
                if ((!hasId && (dim.contains(".") || !dim.contains(":"))) || (hasId && dim.matches("-?\\d+"))) throw new IllegalArgumentException("No mapping for legacy dimension or provider: "+key);
                ResourceLocation r=new ResourceLocation(dim); yield obj->(hasId?((Dimension)obj).level():((Dimension)obj).provider()).equals(r.toString());
            }
            default -> throw new IllegalArgumentException("Unknown condition type: "+type);
        };
    }
    private Filters() {}
}
