package com.typeomega.amazingtrophies.trophy;

import com.typeomega.amazingtrophies.AmazingTrophies;
import com.typeomega.amazingtrophies.api.AmazingTrophiesAPI;
import com.typeomega.amazingtrophies.api.TrophyProperties;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.UsernameCache;

import static com.typeomega.amazingtrophies.api.AmazingTrophiesAPI.*;

public final class TileEntityTrophy extends BlockEntity {
    private String trophyId = "";
    private String rawUUID = "";
    private String name = "";
    private long time;

    public TileEntityTrophy(BlockPos pos, BlockState state) {
        super(AmazingTrophies.TROPHY_ENTITY.get(), pos, state);
    }

    public String getTrophyId() { return trophyId; }
    @Nullable public TrophyProperties getProperties() { return AmazingTrophiesAPI.getTrophyProperties(trophyId); }
    public long getTime() { return time; }
    @Nullable public UUID getPlayerUUID() {
        try { return rawUUID.isEmpty() ? null : UUID.fromString(rawUUID); }
        catch (IllegalArgumentException invalid) { return null; }
    }

    @Nullable public String getPlayerName() {
        UUID uuid = getPlayerUUID();
        if (uuid != null) {
            String cached = UsernameCache.getLastKnownUsername(uuid);
            if (cached != null) return cached;
        }
        return name.isEmpty() ? null : name;
    }

    public ItemStack getItemStack() {
        ItemStack result = new ItemStack(AmazingTrophies.TROPHY_ITEM.get());
        result.setTag(getNBT());
        return result;
    }

    public CompoundTag getNBT() {
        CompoundTag result = new CompoundTag();
        copyToNBT(result);
        return result;
    }

    public void copyToNBT(CompoundTag tag) {
        if (!trophyId.isEmpty()) tag.putString(TAGNAME_ID, trophyId);
        if (!rawUUID.isEmpty()) tag.putString(TAGNAME_UUID, rawUUID);
        String playerName = getPlayerName();
        if (playerName != null) tag.putString(TAGNAME_NAME, playerName);
        tag.putLong(TAGNAME_TIME, time);
    }

    public void copyFromNBT(CompoundTag tag) {
        trophyId = tag.getString(TAGNAME_ID);
        rawUUID = tag.getString(TAGNAME_UUID);
        name = tag.getString(TAGNAME_NAME);
        time = tag.getLong(TAGNAME_TIME);
        if (!rawUUID.isEmpty() && getPlayerUUID() == null)
            AmazingTrophies.LOGGER.warn("Trophy {} at {} has an invalid UUID", trophyId, worldPosition);
    }

    @Override protected void saveAdditional(CompoundTag tag) { super.saveAdditional(tag); copyToNBT(tag); }
    @Override public void load(CompoundTag tag) { super.load(tag); copyFromNBT(tag); }
    @Override public CompoundTag getUpdateTag() { return saveWithoutMetadata(); }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public AABB getRenderBoundingBox() { return level != null && level.isClientSide ? com.typeomega.amazingtrophies.client.ClientTrophies.bounds(this) : new AABB(worldPosition); }
}
