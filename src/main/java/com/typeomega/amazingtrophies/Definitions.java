package com.typeomega.amazingtrophies;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.typeomega.amazingtrophies.api.AmazingTrophiesAPI;
import com.typeomega.amazingtrophies.api.ItemDefinition;
import com.typeomega.amazingtrophies.condition.Conditions;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.advancements.Advancement;
import net.minecraft.advancements.AdvancementList;
import net.minecraft.advancements.FrameType;
import net.minecraft.advancements.critereon.ImpossibleTrigger;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Items;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import net.minecraftforge.fml.util.thread.EffectiveSide;

public final class Definitions {
    private static final String CRITERION = "trigger";
    private static final Map<String, JsonObject> registeredTrophies = new LinkedHashMap<>();
    private static final Map<String, JsonObject> registeredAchievements = new LinkedHashMap<>();
    private static volatile Map<String, JsonObject> trophies = Map.of();
    private static volatile Map<String, JsonObject> achievements = Map.of();
    private record Snapshot(Map<String, JsonObject> trophies, Map<String, JsonObject> achievements) {}
    private static volatile Snapshot local = new Snapshot(Map.of(), Map.of());
    private static volatile Snapshot client;
    private static volatile List<ResourceLocation> pageRoots = List.of();

    private Definitions() {}

    public static Map<String, JsonObject> trophies() { return trophies; }
    public static Map<String, JsonObject> achievements() { return achievements; }
    public static Map<String, JsonObject> visibleTrophies() {
        if (EffectiveSide.get().isClient()) return (client == null ? local : client).trophies();
        return trophies;
    }

    public static Map<String, JsonObject> visibleAchievements() {
        if (EffectiveSide.get().isClient()) return (client == null ? local : client).achievements();
        return achievements;
    }

    public static void resetClient() { client = null; AmazingTrophiesAPI.invalidateCache(); }
    static void receiveClient(Map<String, JsonObject> t, Map<String, JsonObject> a) {
        client = new Snapshot(freeze(t), freeze(a));
        AmazingTrophiesAPI.invalidateCache();
    }

    private static Map<String, JsonObject> freeze(Map<String, JsonObject> map) {
        return Collections.unmodifiableMap(new LinkedHashMap<>(map));
    }

    public static synchronized void registerTrophy(String id, JsonObject definition) {
        register(registeredTrophies, id, definition, "trophy");
    }

    public static synchronized void registerAchievement(String id, JsonObject definition) {
        register(registeredAchievements, id, definition, "achievement");
    }

    private static void register(Map<String, JsonObject> target, String id, JsonObject json, String kind) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Empty " + kind + " ID");
        JsonObject copy = json.deepCopy();
        copy.addProperty("id", id);
        if (target.putIfAbsent(id, copy) != null)
            AmazingTrophies.LOGGER.error("Duplicate {} {}, first definition retained", kind, id);
    }

    public static void loadLocal() {
        var t = new ArrayList<JsonObject>();
        var a = new ArrayList<JsonObject>();
        synchronized (Definitions.class) {
            registeredTrophies.values().forEach(json -> t.add(json.deepCopy()));
            registeredAchievements.values().forEach(json -> a.add(json.deepCopy()));
        }
        readConfig("trophies", t);
        readConfig("achievements", a);
        // The authoritative server validates conditions before syncing the actual definitions.
        local = new Snapshot(freeze(index(t, "trophy", false)), freeze(index(a, "achievement", false)));
        AmazingTrophiesAPI.invalidateCache();
    }

    private static int comparePath(String a, String b) {
        String[] x = a.replace('\\', '/').split("/"), y = b.replace('\\', '/').split("/");
        int i = 0;
        for (; i < Math.min(x.length, y.length); i++) {
            boolean xd = i + 1 < x.length, yd = i + 1 < y.length;
            if (xd != yd) return xd ? -1 : 1;
            int c = x[i].compareToIgnoreCase(y[i]);
            if (c != 0) return c;
        }
        return Integer.compare(x.length, y.length);
    }

    private static void readConfig(String kind, List<JsonObject> result) {
        Path root = AmazingTrophies.CONFIG_DIR.resolve(kind);
        try {
            Files.createDirectories(root);
            try (var paths = Files.walk(root)) {
                for (Path file : paths.filter(p -> Files.isRegularFile(p, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                        .filter(p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".json"))
                        .sorted((a, b) -> comparePath(root.relativize(a).toString(), root.relativize(b).toString())).toList()) {
                    try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                        parse(result, JsonParser.parseReader(reader), kind);
                    } catch (Exception error) {
                        AmazingTrophies.LOGGER.error("Invalid {} definition {}", kind, file, error);
                    }
                }
            }
        } catch (Exception error) {
            AmazingTrophies.LOGGER.error("Cannot read config {}", root, error);
        }
    }

    private static void readData(ResourceManager resources, String kind, List<JsonObject> result) {
        resources.listResources("amazingtrophies/" + kind, p -> p.getPath().endsWith(".json"))
                .entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
                    try (var reader = entry.getValue().openAsReader()) {
                        parse(result, JsonParser.parseReader(reader), kind);
                    } catch (Exception error) {
                        AmazingTrophies.LOGGER.error("Invalid {} datapack definition {}", kind, entry.getKey(), error);
                    }
                });
    }

    private static void parse(List<JsonObject> result, JsonElement element, String kind) {
        JsonObject json = element.getAsJsonObject();
        String id = json.get("id").getAsString();
        if (id.isBlank()) throw new IllegalArgumentException("Empty " + kind + " ID");
        result.add(json);
    }

    private record Loaded(List<JsonObject> trophies, List<JsonObject> achievements) {}

    public static void addReloadListener(AddReloadListenerEvent event) {
        event.addListener(new SimplePreparableReloadListener<Loaded>() {
            @Override protected Loaded prepare(ResourceManager resources, ProfilerFiller profiler) {
                var t = new ArrayList<JsonObject>();
                var a = new ArrayList<JsonObject>();
                synchronized (Definitions.class) {
                    registeredTrophies.values().forEach(json -> t.add(json.deepCopy()));
                    registeredAchievements.values().forEach(json -> a.add(json.deepCopy()));
                }
                readConfig("trophies", t);
                readConfig("achievements", a);
                readData(resources, "trophies", t);
                readData(resources, "achievements", a);
                return new Loaded(t, a);
            }

            @Override protected void apply(Loaded loaded, ResourceManager resources, ProfilerFiller profiler) {
                Conditions.reload();
                var t = index(loaded.trophies(), "trophy", true);
                var a = index(loaded.achievements(), "achievement", true);
                installAdvancements(event.getServerResources().getAdvancements(), a);
                trophies = freeze(t);
                achievements = freeze(a);
                AmazingTrophiesAPI.invalidateCache();
                Conditions.bindCustom(trophies, achievements,
                        (id, player) -> AmazingTrophiesAPI.awardTrophy(id, player), Definitions::grantAchievement);
                AmazingTrophies.LOGGER.info("Amazing Trophies: loaded {} trophies and {} achievements", trophies.size(), achievements.size());
            }
        });
    }

    private static Map<String, JsonObject> index(List<JsonObject> values, String kind, boolean validateConditions) {
        var result = new LinkedHashMap<String, JsonObject>();
        for (JsonObject json : values) {
            String id = json.get("id").getAsString();
            if (result.containsKey(id)) {
                AmazingTrophies.LOGGER.error("Duplicate {} {}, first valid definition retained", kind, id);
                continue;
            }
            try {
                JsonElement condition = json.get("condition");
                if (validateConditions && condition != null && !condition.isJsonNull()
                        && !condition.getAsJsonObject().entrySet().isEmpty())
                    Conditions.validate(id, condition.getAsJsonObject());
                if (kind.equals("achievement")) {
                    json.get("x").getAsInt();
                    json.get("y").getAsInt();
                    icon(json);
                } else if (json.has("model") && !json.get("model").isJsonNull()) {
                    JsonObject model = json.getAsJsonObject("model");
                    if (!model.entrySet().isEmpty()) model.get("type").getAsString();
                }
                result.put(id, json);
            } catch (Exception error) {
                AmazingTrophies.LOGGER.error("Invalid {} {}", kind, id, error);
            }
        }
        return result;
    }

    private static net.minecraft.world.item.ItemStack icon(JsonObject json) {
        JsonObject item = json.getAsJsonObject("icon");
        return new ItemDefinition(item.get("registryName").getAsString(),
                item.has("meta") ? item.get("meta").getAsInt() : 0,
                optional(item, "nbt")).getAsStack();
    }

    private static String optional(JsonObject json, String key) {
        JsonElement value = json.get(key);
        return value == null || value.isJsonNull() ? null : value.getAsString();
    }

    private static String path(String id) {
        return id.matches("[a-z0-9_.\\-/]+") && !id.startsWith("_encoded/")
                ? id : "_encoded/" + HexFormat.of().formatHex(id.getBytes(StandardCharsets.UTF_8));
    }

    public static ResourceLocation advancementId(String id) {
        return new ResourceLocation(AmazingTrophies.MOD_ID, "achievement/" + path(id));
    }

    private static ResourceLocation pageId(String page) {
        return new ResourceLocation(AmazingTrophies.MOD_ID, "page/" + (page == null ? "default" : "named/" + path(page)));
    }

    private static final Map<String, String> LEGACY_ADVANCEMENTS = Map.ofEntries(
        Map.entry("achievement.acquireIron", "minecraft:story/smelt_iron"),
        Map.entry("achievement.diamonds", "minecraft:story/mine_diamond"),
        Map.entry("achievement.portal", "minecraft:story/enter_the_nether"),
        Map.entry("achievement.theEnd", "minecraft:story/enter_the_end"),
        Map.entry("achievement.theEnd2", "minecraft:end/kill_dragon"),
        Map.entry("achievement.fullBeacon", "minecraft:nether/create_full_beacon"),
        Map.entry("achievement.enchantments", "minecraft:story/enchant_item"),
        Map.entry("achievement.returnToSender", "minecraft:nether/return_to_sender"),
        Map.entry("achievement.blazeRod", "minecraft:nether/obtain_blaze_rod"),
        Map.entry("achievement.potion", "minecraft:nether/brew_potion"),
        Map.entry("achievement.spawnWither", "minecraft:nether/summon_wither"),
        Map.entry("achievement.snipeSkeleton", "minecraft:adventure/sniper_duel")
    );

    public static boolean matchesAchievement(String configured, String observed) {
        if (configured.equals(observed)) return true;
        if (achievements.containsKey(configured)) return advancementId(configured).toString().equals(observed);
        return observed.equals(LEGACY_ADVANCEMENTS.get(configured));
    }

    private static ResourceLocation parent(String raw, Map<String, JsonObject> definitions) {
        if (definitions.containsKey(raw)) return advancementId(raw);
        return ResourceLocation.tryParse(LEGACY_ADVANCEMENTS.getOrDefault(raw, raw));
    }

    private static void installAdvancements(ServerAdvancementManager manager, Map<String, JsonObject> definitions) {
        AdvancementList list = ObfuscationReflectionHelper.getPrivateValue(ServerAdvancementManager.class, manager, "f_136023_");
        if (list == null) throw new IllegalStateException("Missing advancement list");
        Map<ResourceLocation, Advancement.Builder> builders = new LinkedHashMap<>();
        List<ResourceLocation> roots = new ArrayList<>();
        for (var entry : definitions.entrySet()) {
            String id = entry.getKey();
            JsonObject json = entry.getValue();
            try {
                var page = pageId(optional(json, "page"));
                var customId = advancementId(id);
                if (list.get(customId) != null) throw new IllegalArgumentException("Advancement ID already exists: " + customId);
                String parent = optional(json, "parent");
                boolean inventoryParent = "achievement.openInventory".equals(parent) && !definitions.containsKey(parent);
                ResourceLocation parentId = parent == null || parent.isBlank() || inventoryParent ? page : parent(parent, definitions);
                if (parentId == null) throw new IllegalArgumentException("Invalid parent " + parent);
                if (parentId.equals(page) && !builders.containsKey(page) && list.get(page) == null) {
                    String title = optional(json, "page");
                    builders.put(page, Advancement.Builder.advancement().display(Items.BOOK,
                            Component.literal(title == null ? AmazingTrophies.MODNAME : title), Component.empty(),
                            new ResourceLocation("minecraft:textures/block/stone.png"), FrameType.TASK, false, false, false)
                            .addCriterion(CRITERION, new ImpossibleTrigger.TriggerInstance()));
                    roots.add(page);
                }
                builders.put(customId, Advancement.Builder.advancement().parent(parentId)
                        .display(icon(json), Component.translatable("achievement." + id),
                                Component.translatable("achievement." + id + ".desc"), null,
                                json.has("isSpecial") && json.get("isSpecial").getAsBoolean() ? FrameType.CHALLENGE : FrameType.TASK,
                                true, true, false)
                        .addCriterion(CRITERION, new ImpossibleTrigger.TriggerInstance()));
            } catch (Exception error) {
                AmazingTrophies.LOGGER.error("Cannot register achievement {}", id, error);
            }
        }
        list.add(builders);
        for (var root : roots) {
            Advancement advancement = list.get(root);
            if (advancement != null) advancement.getDisplay().setLocation(-1, 0);
        }
        definitions.entrySet().removeIf(entry -> {
            Advancement advancement = list.get(advancementId(entry.getKey()));
            if (advancement == null || !builders.containsKey(advancementId(entry.getKey()))) return true;
            JsonObject json = entry.getValue();
            advancement.getDisplay().setLocation(json.get("x").getAsFloat(), json.get("y").getAsFloat());
            return false;
        });
        pageRoots = List.copyOf(roots);
    }

    public static void grantAchievement(String id, ServerPlayer player) {
        if (player.getServer() == null) return;
        Advancement advancement = player.getServer().getAdvancements().getAdvancement(advancementId(id));
        if (advancement == null) return;
        JsonObject definition = achievements.get(id);
        if (definition != null && "achievement.openInventory".equals(optional(definition,"parent"))
                && !achievements.containsKey("achievement.openInventory")
                && !player.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG)
                        .getBoolean("amazingtrophies:opened_inventory")) return;
        var tracker = player.getAdvancements();
        var parent = advancement.getParent();
        if (parent == null || tracker.getOrStartProgress(parent).isDone())
            tracker.award(advancement, CRITERION);
    }

    public static void trigger(String type, ServerPlayer player, Predicate<JsonObject> matcher) {
        triggerMap(trophies, type, player, matcher, true);
        triggerMap(achievements, type, player, matcher, false);
    }

    private static void triggerMap(Map<String, JsonObject> definitions, String type, ServerPlayer player,
                                   Predicate<JsonObject> matcher, boolean trophy) {
        for (var entry : definitions.entrySet()) {
            JsonElement element = entry.getValue().get("condition");
            if (element == null || !element.isJsonObject()) continue;
            JsonObject condition = element.getAsJsonObject();
            if (!type.equals(optional(condition, "type"))) continue;
            if (matcher.test(condition)) {
                if (trophy) AmazingTrophiesAPI.awardTrophy(entry.getKey(), player);
                else grantAchievement(entry.getKey(), player);
            }
        }
    }

    public static void serverStopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        Conditions.reload();
        trophies = Map.of(); achievements = Map.of(); pageRoots = List.of();
        AmazingTrophiesAPI.invalidateCache();
    }

    public static void sync(OnDatapackSyncEvent event) {
        var players = event.getPlayer() == null ? event.getPlayerList().getPlayers() : List.of(event.getPlayer());
        for (ServerPlayer player : players) {
            for (ResourceLocation id : pageRoots) {
                Advancement root = player.getServer().getAdvancements().getAdvancement(id);
                if (root != null) player.getAdvancements().award(root, CRITERION);
            }
            TrophyNetwork.send(player, trophies, achievements);
        }
    }
}
