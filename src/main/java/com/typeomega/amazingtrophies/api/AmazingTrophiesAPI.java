package com.typeomega.amazingtrophies.api;

import com.google.gson.JsonObject;
import com.typeomega.amazingtrophies.AmazingTrophies;
import com.typeomega.amazingtrophies.Definitions;
import java.util.Collection;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

public final class AmazingTrophiesAPI {
    public static final String TAGNAME_ID = "trophyID";
    public static final String TAGNAME_TIME = "time";
    public static final String TAGNAME_UUID = "uuid";
    public static final String TAGNAME_NAME = "name";

    private record Cached(JsonObject definition, TrophyProperties properties) {}
    private static final java.util.concurrent.ConcurrentMap<String, Cached> CACHE = new java.util.concurrent.ConcurrentHashMap<>();

    private AmazingTrophiesAPI() {}

    public static void invalidateCache() { CACHE.clear(); }

    public static Block getTrophyBlock() { return AmazingTrophies.TROPHY.get(); }
    @Nullable public static TrophyProperties getTrophyProperties(@Nullable String id) {
        if (id == null) return null;
        JsonObject definition = Definitions.visibleTrophies().get(id);
        if (definition == null) return null;
        return CACHE.compute(id, (key, previous) -> {
            if (previous != null && previous.definition() == definition) return previous;
            var model = definition.get("model");
            TrophyProperties props = new TrophyProperties(model != null && model.isJsonObject() ? model.getAsJsonObject() : null);
            props.setID(key);
            return new Cached(definition, props);
        }).properties();
    }

    public static Set<String> getTrophyIDs() { return Definitions.visibleTrophies().keySet(); }
    public static Collection<TrophyProperties> getTrophies() { return getTrophyIDs().stream().map(AmazingTrophiesAPI::getTrophyProperties).toList(); }

    public static ItemStack getTrophyWithNBT(String trophyID, @Nullable Player player) {
        ItemStack stack = new ItemStack(AmazingTrophies.TROPHY_ITEM.get());
        CompoundTag tag = new CompoundTag();
        tag.putString(TAGNAME_ID, trophyID);
        if (player != null) {
            tag.putLong(TAGNAME_TIME, System.currentTimeMillis());
            tag.putString(TAGNAME_UUID, player.getUUID().toString());
            tag.putString(TAGNAME_NAME, player.getGameProfile().getName());
        }
        stack.setTag(tag);
        return stack;
    }

    public static void awardTrophy(String trophyID, Player player) {
        give(trophyID, player, true);
    }

    public static void give(String trophyID, Player player, boolean withDescription) {
        if (player.level().isClientSide) return;
        ItemStack trophy = getTrophyWithNBT(trophyID, withDescription ? player : null);
        if (!player.getInventory().add(trophy) && !trophy.isEmpty()) {
            player.level().addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(
                    player.level(), player.getX(), player.getY(), player.getZ(), trophy));
        }
    }

    public static void registerTrophy(String id, TrophyProperties props) {
        JsonObject json = new JsonObject();
        json.addProperty("id", id);
        if (props.getModel() != null) json.add("model", props.getModel());
        Definitions.registerTrophy(id, json);
    }

    public static Set<String> getAchievementIDs() { return Definitions.visibleAchievements().keySet(); }
    @Nullable public static AchievementProperties getAchievementProperties(@Nullable String id) {
        if (id == null) return null;
        JsonObject json = Definitions.visibleAchievements().get(id);
        return json == null ? null : AchievementProperties.fromDefinition(json);
    }
    public static Collection<AchievementProperties> getAchievements() {
        return getAchievementIDs().stream().map(AmazingTrophiesAPI::getAchievementProperties).toList();
    }
    public static void registerAchievement(String id, AchievementProperties properties) {
        properties.setID(id);
        Definitions.registerAchievement(id, properties.toDefinition());
    }
    public static void registerAchievement(JsonObject definition) {
        Definitions.registerAchievement(definition.get("id").getAsString(), definition);
    }

    @net.minecraftforge.api.distmarker.OnlyIn(net.minecraftforge.api.distmarker.Dist.CLIENT)
    public static void registerTrophyModelHandlerProvider(String id, java.util.function.Supplier<? extends TrophyModelHandler> provider) {
        com.typeomega.amazingtrophies.client.ClientTrophies.registerTrophyModelHandlerProvider(id, provider);
    }

    public static ConditionHandler getTrophyConditionHandler(String id) {
        return com.typeomega.amazingtrophies.condition.Conditions.getHandler("trophies", id);
    }
    public static ConditionHandler getAchievementConditionHandler(String id) {
        return com.typeomega.amazingtrophies.condition.Conditions.getHandler("achievements", id);
    }
    public static Set<String> getTrophyConditionHandlerIDs() {
        return com.typeomega.amazingtrophies.condition.Conditions.ids();
    }
    public static Set<String> getAchievementConditionHandlerIDs() {
        return com.typeomega.amazingtrophies.condition.Conditions.ids();
    }
    public static Collection<ConditionHandler> getTrophyConditionHandlers() {
        return com.typeomega.amazingtrophies.condition.Conditions.handlers("trophies");
    }
    public static Collection<ConditionHandler> getAchievementConditionHandlers() {
        return com.typeomega.amazingtrophies.condition.Conditions.handlers("achievements");
    }

    public static void registerConditionHandler(java.util.function.Supplier<ConditionHandler> supplier) {
        com.typeomega.amazingtrophies.condition.Conditions.registerConditionHandler(supplier);
    }

    public static void registerTrophy(JsonObject definition) {
        Definitions.registerTrophy(definition.get("id").getAsString(), definition);
    }
}
