package com.typeomega.amazingtrophies;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

final class TrophyNetwork {
    private static final int CHUNK = 48 * 1024;
    private static final int MAX_SIZE = 8 * 1024 * 1024;
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(AmazingTrophies.MOD_ID, "definitions"), () -> VERSION, VERSION::equals, VERSION::equals);
    private static ByteArrayOutputStream receiving;

    private record Part(boolean start, boolean end, byte[] bytes) {}

    static void register() {
        CHANNEL.messageBuilder(Part.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((part, buf) -> { buf.writeBoolean(part.start()); buf.writeBoolean(part.end()); buf.writeByteArray(part.bytes()); })
                .decoder(buf -> new Part(buf.readBoolean(), buf.readBoolean(), buf.readByteArray(CHUNK)))
                .consumerMainThread((part, context) -> receive(part)).add();
    }

    static void send(ServerPlayer player, Map<String, JsonObject> trophies, Map<String, JsonObject> achievements) {
        JsonObject json = new JsonObject();
        JsonObject t = new JsonObject(), a = new JsonObject();
        trophies.forEach(t::add); achievements.forEach(a::add);
        json.add("trophies", t); json.add("achievements", a);
        byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_SIZE) {
            AmazingTrophies.LOGGER.error("Trophy definition snapshot exceeds {} bytes; client receives an empty snapshot", MAX_SIZE);
            bytes = "{\"trophies\":{},\"achievements\":{}}".getBytes(StandardCharsets.UTF_8);
        }
        for (int begin = 0; begin < bytes.length; begin += CHUNK) {
            int end = Math.min(begin + CHUNK, bytes.length);
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player),
                    new Part(begin == 0, end == bytes.length, Arrays.copyOfRange(bytes, begin, end)));
        }
    }

    private static void receive(Part part) {
        if (part.start()) receiving = new ByteArrayOutputStream();
        if (receiving == null) return;
        if (receiving.size() + part.bytes().length > MAX_SIZE) {
            receiving = null;
            Definitions.resetClient();
            return;
        }
        receiving.writeBytes(part.bytes());
        if (!part.end()) return;
        try {
            JsonObject json = JsonParser.parseString(receiving.toString(StandardCharsets.UTF_8)).getAsJsonObject();
            Map<String, JsonObject> t = new LinkedHashMap<>(), a = new LinkedHashMap<>();
            json.getAsJsonObject("trophies").entrySet().forEach(entry -> t.put(entry.getKey(), entry.getValue().getAsJsonObject()));
            json.getAsJsonObject("achievements").entrySet().forEach(entry -> a.put(entry.getKey(), entry.getValue().getAsJsonObject()));
            Definitions.receiveClient(t, a);
        } catch (RuntimeException e) {
            AmazingTrophies.LOGGER.error("Invalid trophy definition snapshot", e);
            Definitions.resetClient();
        } finally {
            receiving = null;
        }
    }
}
