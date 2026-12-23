package com.typeomega.amazingtrophies.qa;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.typeomega.amazingtrophies.Definitions;
import com.typeomega.amazingtrophies.api.ItemDefinition;
import com.typeomega.amazingtrophies.condition.Conditions;
import com.typeomega.amazingtrophies.condition.LegacyNames;
import java.util.List;
import java.util.UUID;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerXpEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.gametest.*;

@GameTestHolder("amazingtrophies")
@PrefixGameTestTemplate(false)
public class ConditionsTest {
    private static ServerPlayer player(GameTestHelper h) {
        return FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"qaConditions"));
    }
    private static int awards(ServerPlayer p,String suffix) {
        int total=0;
        for(var s:p.getInventory().items) if(s.hasTag() && ("qa.condition."+suffix).equals(s.getTag().getString("trophyID")))total+=s.getCount();
        return total;
    }
    @GameTest(template="empty",templateNamespace="amazingtrophies")
    public static void forgeEventFilters(GameTestHelper h) {
        var p=player(h); var level=h.getLevel();
        h.assertTrue(Definitions.trophies().containsKey("qa.condition.xp"),"QA datapack failed to load");
        for(int n:new int[]{4,5,6})MinecraftForge.EVENT_BUS.post(new PlayerXpEvent.PickupXp(p,new ExperienceOrb(level,0,0,0,n)));
        h.assertTrue(awards(p,"xp")==2,"XP is per orb; threshold inclusive and trophy repeatable");
        for(float r:new float[]{2.99f,3f}) {
            var explosion=new Explosion(level,p,0,0,0,r,List.of());
            MinecraftForge.EVENT_BUS.post(new ExplosionEvent.Detonate(level,explosion,List.of()));
        }
        h.assertTrue(awards(p,"explosion")==1,"detonation did not respect the real radius");
        var pig=EntityType.PIG.create(level); var cow=EntityType.COW.create(level);
        for(var victim:List.of(pig,cow))for(float damage:new float[]{4,5}) {
            MinecraftForge.EVENT_BUS.post(new LivingAttackEvent(victim,p.damageSources().playerAttack(p),damage));
        }
        h.assertTrue(awards(p,"pig")==1,"attack allow list / damage threshold");
        for(Item item:new Item[]{Items.COAL,Items.CHARCOAL})
            MinecraftForge.EVENT_BUS.post(new PlayerEvent.ItemSmeltedEvent(p,new ItemStack(item)));
        h.assertTrue(awards(p,"coal")==1,"coal metadata 1 must match charcoal only");
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.ItemCraftedEvent(p,new ItemStack(Items.DIAMOND),p.getInventory()));
        h.assertTrue(awards(p,"craft")==1,"craft event");
        h.succeed();
    }
    @GameTest(template="empty",templateNamespace="amazingtrophies")
    public static void compareWholeInventory(GameTestHelper h) {
        var p=player(h);p.tickCount=5;Conditions.inventory(new TickEvent.PlayerTickEvent(TickEvent.Phase.END,p));
        p.getInventory().setItem(3,new ItemStack(Items.DIRT,64));
        p.inventoryMenu.getCraftSlots().setItem(0,new ItemStack(Items.DIRT));
        p.tickCount=6;Conditions.inventory(new TickEvent.PlayerTickEvent(TickEvent.Phase.END,p));
        h.assertTrue(awards(p,"inventory_total")==0,"must not scan each tick by default");
        p.tickCount=10;Conditions.inventory(new TickEvent.PlayerTickEvent(TickEvent.Phase.END,p));
        h.assertTrue(awards(p,"inventory_add")==1 && awards(p,"inventory_total")==1,"64 main + 1 crafting did not trigger the same scan");
        p.inventoryMenu.getCraftSlots().removeItemNoUpdate(0);p.containerMenu.setCarried(new ItemStack(Items.DIRT));
        p.tickCount=15;Conditions.inventory(new TickEvent.PlayerTickEvent(TickEvent.Phase.END,p));
        h.assertTrue(awards(p,"inventory_total")==1 && awards(p,"inventory_remove")==0,"moving an item to the cursor counted twice");
        p.getInventory().setItem(3,ItemStack.EMPTY);p.tickCount=20;Conditions.inventory(new TickEvent.PlayerTickEvent(TickEvent.Phase.END,p));
        h.assertTrue(awards(p,"inventory_remove")==1,"64 removed");
        h.succeed();
    }
    @GameTest(template="empty",templateNamespace="amazingtrophies")
    public static void legacyIdsAndRejections(GameTestHelper h) {
        h.assertTrue(new ItemDefinition("minecraft:dye",4).getAsStack().is(Items.LAPIS_LAZULI),"legacy dye 4");
        h.assertTrue(new ItemDefinition("minecraft:diamond_pickaxe",0,"{ench:[{id:0,lvl:1}]}").getAsStack().isEnchanted(), "legacy enchantment/glint");
        h.assertTrue(Definitions.matchesAchievement("achievement.fullBeacon","minecraft:nether/create_full_beacon"), "legacy advancement alias");
        h.assertFalse(Definitions.matchesAchievement("achievement.mineWood","minecraft:story/root"), "non-equivalent milestone must not be substituted");
        var potion=new ItemDefinition("minecraft:potion",16421).getAsStack();
        h.assertTrue(potion.is(Items.SPLASH_POTION) && PotionUtils.getPotion(potion)==Potions.STRONG_HEALING,"legacy potion bits");
        h.assertTrue(LegacyNames.blockState("minecraft:wool",14).is(Blocks.RED_WOOL),"wool 14");
        h.assertTrue(LegacyNames.blockState("minecraft:web",0).is(Blocks.COBWEB),"web");
        h.assertTrue("minecraft:spawner_minecart".equals(String.valueOf(LegacyNames.entityId("MinecartSpawner"))),"minecart alias");
        for (String bad:List.of("{type:'block.interact'}","{type:'dimension.join',id:-1,provider:'net.minecraft.world.WorldProviderHell'}",
              "{type:'attack.entity',entities:['net.minecraft.entity.item.EntityItemFrame']}","{type:'item.drop',item:'minecraft:diamond_sword',nbt:'not-snbt'}")) {
            boolean rejected=false;
            try { Conditions.validate("bad",JsonParser.parseString(bad).getAsJsonObject()); } catch(RuntimeException expected){ rejected=true; }
            h.assertTrue(rejected,"bad config unexpectedly accepted: "+bad);
        }
        h.succeed();
    }
}
