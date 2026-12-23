package com.typeomega.amazingtrophies.condition;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.Locale;
import java.util.Map;

public final class LegacyNames {
    private static final Map<String,String> ENTITIES = Map.ofEntries(
        Map.entry("MinecartRideable","minecart"), Map.entry("MinecartChest","chest_minecart"),
        Map.entry("MinecartFurnace","furnace_minecart"), Map.entry("MinecartTNT","tnt_minecart"),
        Map.entry("MinecartHopper","hopper_minecart"), Map.entry("MinecartSpawner","spawner_minecart"),
        Map.entry("MinecartCommandBlock","command_block_minecart"), Map.entry("PigZombie","zombified_piglin"),
        Map.entry("MushroomCow","mooshroom"), Map.entry("Ozelot","ocelot"), Map.entry("Ocelot","ocelot"),
        Map.entry("VillagerGolem","iron_golem"), Map.entry("IronGolem","iron_golem"), Map.entry("SnowMan","snow_golem"),
        Map.entry("Snowman","snow_golem"), Map.entry("LavaSlime","magma_cube"), Map.entry("WitherBoss","wither"),
        Map.entry("Wither","wither"), Map.entry("XPOrb","experience_orb"), Map.entry("ExpBottle","experience_bottle"),
        Map.entry("ThrownExpBottle","experience_bottle"), Map.entry("ThrownEnderpearl","ender_pearl"),
        Map.entry("ThrownPotion","potion"), Map.entry("ThrownEgg","egg"), Map.entry("PrimedTnt","tnt"),
        Map.entry("TNTPrimed","tnt"), Map.entry("FallingSand","falling_block"), Map.entry("EnderCrystal","end_crystal"),
        Map.entry("EyeOfEnderSignal","eye_of_ender"), Map.entry("EnderEye","eye_of_ender"),
        Map.entry("FireworksRocketEntity","firework_rocket"), Map.entry("EntityHorse","horse"),
        Map.entry("FishHook","fishing_bobber"), Map.entry("LeashKnot","leash_knot"), Map.entry("PlayerMP","player"));
    public static ResourceLocation entityId(String name) {
        ResourceLocation exact = ResourceLocation.tryParse(name);
        if (exact != null && ForgeRegistries.ENTITY_TYPES.containsKey(exact)) return exact;
        if (name.contains(".") && !(name.startsWith("net.minecraft.entity.") || name.startsWith("net.minecraft.world.entity."))) return null;
        String suffix = name.substring(name.lastIndexOf('.')+1);
        String raw = suffix.startsWith("Entity") && !suffix.equals("EntityHorse") ? suffix.substring(6) : suffix;
        String translated = ENTITIES.getOrDefault(raw, raw.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT));
        ResourceLocation id = ResourceLocation.tryParse(translated);
        return id != null && ForgeRegistries.ENTITY_TYPES.containsKey(id) ? id : null;
    }
    private static final class OldBlocks {
        static final Map<String,Integer> IDS = indices();
        private static Map<String,Integer> indices() {
            var result = new java.util.HashMap<String,Integer>();
            for (int i=1; i<256; i++) {
                String id = net.minecraft.util.datafix.fixes.ItemIdFix.getItem(i);
                if (id != null && !"minecraft:air".equals(id)) result.put(id, i);
            }
            return result;
        }
    }
    public static net.minecraft.world.level.block.state.BlockState blockState(String name, int meta) {
        if (meta < 0 || meta > 32767) throw new IllegalArgumentException("Invalid meta: " + meta);
        var id = new ResourceLocation(name);
        Integer numeric = OldBlocks.IDS.get(id.toString());
        if (numeric != null && (meta <= 15 || meta == 32767)) {
            var tag = net.minecraft.util.datafix.fixes.BlockStateData.getTag(numeric*16 + (meta == 32767 ? 0 : meta))
                    .convert(net.minecraft.nbt.NbtOps.INSTANCE).getValue();
            if (tag instanceof net.minecraft.nbt.CompoundTag raw && !"minecraft:air".equals(raw.getString("Name"))) {
                // 1.13 flattening preceded later renames (for example grass_path → dirt_path).
                if (!ForgeRegistries.BLOCKS.containsKey(new ResourceLocation(raw.getString("Name")))) {
                    var fixed = net.minecraft.util.datafix.DataFixers.getDataFixer().update(
                        net.minecraft.util.datafix.fixes.References.BLOCK_STATE,
                        new com.mojang.serialization.Dynamic<>(net.minecraft.nbt.NbtOps.INSTANCE,raw),
                        1519,net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());
                    if (fixed.getValue() instanceof net.minecraft.nbt.CompoundTag compound) raw = compound;
                }
                if (ForgeRegistries.BLOCKS.containsKey(new ResourceLocation(raw.getString("Name"))))
                    return net.minecraft.nbt.NbtUtils.readBlockState(net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(),raw);
            }
        }
        if (!ForgeRegistries.BLOCKS.containsKey(id)) throw new IllegalArgumentException("Unknown block: " + name);
        if (meta != 0 && meta != 32767) throw new IllegalArgumentException("No legacy metadata mapping for " + name + ":" + meta);
        return java.util.Objects.requireNonNull(ForgeRegistries.BLOCKS.getValue(id)).defaultBlockState();
    }
    private LegacyNames() {}
}
