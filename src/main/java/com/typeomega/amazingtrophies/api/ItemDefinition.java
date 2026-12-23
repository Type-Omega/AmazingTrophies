package com.typeomega.amazingtrophies.api;

import com.mojang.serialization.Dynamic;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.ItemStackTheFlatteningFix;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.Objects;

/** Registry ID, legacy damage and optional SNBT as used by the original public API. */
public final class ItemDefinition {
    public static final int WILDCARD = 32767;
    private final String registryName;
    private final int meta;
    private final String nbt;
    public ItemDefinition(String name) { this(name, 0, null); }
    public ItemDefinition(String name, int meta) { this(name, meta, null); }
    public ItemDefinition(String name, String nbt) { this(name, 0, nbt); }
    public ItemDefinition(String name, int meta, String nbt) {
        if (meta < 0 || meta > WILDCARD) throw new IllegalArgumentException("Invalid legacy meta: " + meta);
        this.registryName = name; this.meta = meta; this.nbt = nbt;
    }
    public String getRegistryName() { return registryName; }
    public int getMeta() { return meta; }
    public String getNbt() { return nbt; }
    public ItemStack getAsStack() { return getAsStack(1); }
    public ItemStack getAsStack(int count) {
        ResourceLocation id = new ResourceLocation(registryName);
        int damage = meta == WILDCARD ? 0 : meta;
        CompoundTag tag = null;
        if (nbt != null && !nbt.isEmpty()) {
            try { tag = TagParser.parseTag(nbt); }
            catch (Exception e) { throw new IllegalArgumentException("Invalid item SNBT: " + registryName, e); }
        }
        String flat = ItemStackTheFlatteningFix.updateItem(id.toString(), damage);
        boolean oldPotion = id.toString().equals("minecraft:potion") && damage != 0;
        boolean oldEnchantments = tag != null && tag.contains("ench", net.minecraft.nbt.Tag.TAG_LIST) && id.getNamespace().equals("minecraft");
        if (!ForgeRegistries.ITEMS.containsKey(id) || oldPotion || oldEnchantments || (flat != null && !id.toString().equals(flat))) {
            // Use the same conversion path as Minecraft for legacy dye, potion bits, renamed items, etc.
            CompoundTag legacy = new CompoundTag();
            legacy.putString("id", id.toString()); legacy.putByte("Count", (byte)1); legacy.putShort("Damage", (short)damage);
            // Mojang’s 1.9 potion fixer only visits stacks with a tag, even when their entire variant lives in Damage.
            if (tag != null || oldPotion) legacy.put("tag", tag == null ? new CompoundTag() : tag);
            if (!id.getNamespace().equals("minecraft")) throw new IllegalArgumentException("Unknown item: " + id);
            var fixed = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, legacy),
                99, SharedConstants.getCurrentVersion().getDataVersion().getVersion());
            if (fixed.getValue() instanceof CompoundTag modern) {
                ItemStack result = ItemStack.of(modern);
                if (!result.isEmpty()) { result.setCount(count); return result; }
            }
            throw new IllegalArgumentException("Unknown item: " + registryName);
        }
        ItemStack stack = new ItemStack(Objects.requireNonNull(ForgeRegistries.ITEMS.getValue(id)), count);
        if (tag != null) stack.setTag(tag.copy());
        if (stack.isDamageableItem() && damage != 0) stack.setDamageValue(damage);
        return stack;
    }
    public boolean matches(ItemDefinition other) {
        return registryName.equals(other.registryName) && (meta == other.meta || meta == WILDCARD || other.meta == WILDCARD)
            && (nbt == null || nbt.isEmpty() || other.nbt == null || other.nbt.isEmpty() || nbt.equals(other.nbt));
    }
    @Override public boolean equals(Object o) { return o instanceof ItemDefinition item && matches(item); }
    @Override public int hashCode() { return registryName.hashCode(); }
    @Override public String toString() { return "ItemDefinition(registryName=\"" + registryName + "\", meta=" + meta + ", nbt=\"" + nbt + "\")"; }
}
