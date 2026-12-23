package com.typeomega.amazingtrophies.qa;

import com.mojang.authlib.GameProfile;
import com.typeomega.amazingtrophies.AmazingTrophies;
import com.typeomega.amazingtrophies.Definitions;
import com.typeomega.amazingtrophies.api.AmazingTrophiesAPI;
import com.typeomega.amazingtrophies.trophy.BlockTrophy;
import com.typeomega.amazingtrophies.trophy.TileEntityTrophy;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("amazingtrophies")
@PrefixGameTestTemplate(false)
public final class TrophyTest {
    @GameTest(template="empty", timeoutTicks=100)
    public static void placementRotationNbtAndDrops(GameTestHelper h) {
        var level = h.getLevel();
        var p = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "TrophyQA"));
        var pos = h.absolutePos(new BlockPos(2, 1, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        p.setPos(pos.getX()+0.5, pos.getY(), pos.getZ()-2);
        p.setYRot(67.5F);
        ItemStack stack = AmazingTrophiesAPI.getTrophyWithNBT("qa:placement", p);
        var original = stack.getTag().copy();
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos.below()).add(0,.5,0), Direction.UP, pos.below(), false);
        var result = ((BlockItem)stack.getItem()).place(new BlockPlaceContext(p, InteractionHand.MAIN_HAND, stack, hit));
        h.assertTrue(result.consumesAction(), "BlockItem placement failed");
        var state = level.getBlockState(pos);
        h.assertTrue(state.is(AmazingTrophies.TROPHY.get()) && state.getValue(BlockTrophy.ROTATION)==13, "legacy rotation not preserved");
        h.assertTrue(state.getRenderShape()==RenderShape.ENTITYBLOCK_ANIMATED, "BER metadata");
        h.assertTrue(state.getShape(level,pos).bounds().maxY==1.0/16.0, "selection box height");
        h.assertTrue(state.getCollisionShape(level,pos,CollisionContext.empty()).bounds().maxY==5.0/16.0, "collision height");
        var tile = (TileEntityTrophy)level.getBlockEntity(pos);
        h.assertTrue(tile.getNBT().equals(original), "root NBT round-trip from item");
        var deserialized = new TileEntityTrophy(pos,state);
        deserialized.load(tile.saveWithoutMetadata());
        h.assertTrue(deserialized.getNBT().equals(original), "disk serialization");
        h.assertTrue(tile.getUpdateTag().getString("trophyID").equals("qa:placement") && tile.getUpdatePacket()!=null, "network metadata");
        h.assertTrue(state.getBlock().getCloneItemStack(level,pos,state).getTag().equals(original), "pick block");
        var drops = Block.getDrops(state, level, pos,tile);
        h.assertTrue(drops.size()==1 && drops.get(0).getTag().equals(original), "exact single drop");
        h.assertTrue(AmazingTrophiesAPI.getTrophyProperties("qa:placement").getModel().get("yawOffset").getAsInt()==15, "datapack rendering metadata");
        h.succeed();
    }

    @GameTest(template="empty", timeoutTicks=100)
    public static void commandAwardAndAchievement(GameTestHelper h) throws Exception {
        var level = h.getLevel();
        var p = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "TrophyCommandQA"));
        var source = p.createCommandSourceStack().withPermission(4);
        var dispatcher = level.getServer().getCommands().getDispatcher();
        h.assertTrue(dispatcher.execute("trophy list",source)>=3, "list datapack trophies");
        h.assertTrue(Definitions.trophies().get("qa_duplicate").getAsJsonObject("model").get("type").getAsString().equals("pedestal"),"first valid duplicate definition wins");
        h.assertTrue(dispatcher.execute("trophy award qa:placement",source)==1, "quest award");
        var award = p.getInventory().getItem(0);
        h.assertTrue(award.getTag().getString("trophyID").equals("qa:placement") && !award.getTag().contains("uuid"), "command without description");
        h.assertTrue(dispatcher.execute("trophy award qa:placement @s true",source)==1, "award with desc");
        h.assertTrue(p.getInventory().getItem(1).getTag().getString("uuid").equals(p.getUUID().toString()), "description ownership");
        var foot = h.absolutePos(new BlockPos(1,1,1));
        p.setPos(foot.getX()+.5,foot.getY(),foot.getZ()+.5);
        for (int i=0;i<p.getInventory().items.size();i++)
            p.getInventory().items.set(i,new ItemStack(net.minecraft.world.item.Items.STONE,64));
        h.assertTrue(dispatcher.execute("trophy award qa:placement",source)==1,"award with full inventory");
        var dropped=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new net.minecraft.world.phys.AABB(foot).inflate(1),
                e->e.getItem().hasTag() && e.getItem().getTag().getString("trophyID").equals("qa:placement"));
        h.assertTrue(dropped.size()==1 && dropped.get(0).getItem().getCount()==1
                && dropped.get(0).position().equals(p.position()),"full inventory spawns exactly one trophy at player feet");
        dropped.get(0).discard();
        var advancement=level.getServer().getAdvancements().getAdvancement(Definitions.advancementId("qa_achievement"));
        h.assertTrue(advancement!=null && advancement.getDisplay().getX()==2 && advancement.getDisplay().getY()==3, "generated placement metadata");
        var parent=advancement.getParent();
        // Forge explicitly forbids progression for FakePlayer. A non-networked ServerPlayer exercises the real tracker.
        var actual = new net.minecraft.server.level.ServerPlayer(level.getServer(),level,new GameProfile(UUID.randomUUID(),"TrophyAdvancementQA"));
        Definitions.trigger("item.craft",actual,condition -> true);
        h.assertFalse(actual.getAdvancements().getOrStartProgress(advancement).isDone(), "parent required");
        h.assertTrue(actual.getAdvancements().award(parent,"trigger"), "page root granted");
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.PlayerEvent.ItemCraftedEvent(actual,new ItemStack(net.minecraft.world.item.Items.DIAMOND),actual.getInventory()));
        h.assertTrue(actual.getAdvancements().getOrStartProgress(advancement).isDone(), "achievement unlocked");
        h.assertTrue(actual.getInventory().items.stream().anyMatch(s -> s.hasTag() && s.getTag().getString("trophyID").equals("qa_achievement_reward")), "achievement awarded trophy");
        h.succeed();
    }
}
