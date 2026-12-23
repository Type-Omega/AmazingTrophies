package com.typeomega.amazingtrophies.trophy;

import com.typeomega.amazingtrophies.client.ClientTrophies;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.common.UsernameCache;
import static com.typeomega.amazingtrophies.api.AmazingTrophiesAPI.*;

public final class ItemBlockTrophy extends BlockItem {
    private static final String PREFIX = "tile.amazingtrophies.trophy";

    public ItemBlockTrophy(Block block) { super(block, new Properties()); }

    @Override public String getDescriptionId(ItemStack stack) {
        String id = stack.hasTag() ? stack.getTag().getString(TAGNAME_ID) : "";
        return PREFIX + (id.isEmpty() ? "" : "." + id) + ".name";
    }

    @Override public Component getName(ItemStack stack) {
        return Component.translatable(getDescriptionId(stack));
    }

    @Override public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        if (!stack.hasTag()) return;
        var tag = stack.getTag();
        String rawUUID = tag.getString(TAGNAME_UUID);
        if (rawUUID.isEmpty()) return;
        UUID uuid;
        try { uuid = UUID.fromString(rawUUID); }
        catch (IllegalArgumentException invalid) {
            tooltip.add(Component.translatable("amazingtrophies.uuid.invalid"));
            return;
        }
        String cached = UsernameCache.getLastKnownUsername(uuid);
        String name = cached == null ? tag.getString(TAGNAME_NAME) : cached;
        String prefix = name.isEmpty() ? PREFIX + ".unknownUsername" : PREFIX;
        tooltip.add(Component.translatable(prefix + ".name.desc", name));
        // The original localization uses Java date formats, which vanilla translatable components do not support.
        String format = Language.getInstance().getOrDefault(prefix + ".time.desc");
        try { tooltip.add(Component.literal(String.format(format, tag.getLong(TAGNAME_TIME)))); }
        catch (RuntimeException invalidFormat) { tooltip.add(Component.literal(format)); }
    }

    @Override public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        ClientTrophies.initializeItem(consumer);
    }
}
