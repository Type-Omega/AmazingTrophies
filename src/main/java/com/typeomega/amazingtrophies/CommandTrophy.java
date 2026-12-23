package com.typeomega.amazingtrophies;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.typeomega.amazingtrophies.api.AmazingTrophiesAPI;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;

public final class CommandTrophy {
    private static final SimpleCommandExceptionType EMPTY = new SimpleCommandExceptionType(
            Component.translatable("commands.trophy.list.empty"));
    private static final DynamicCommandExceptionType UNKNOWN = new DynamicCommandExceptionType(
            value -> Component.translatable("commands.trophy.award.wrongTrophyID", value));

    private CommandTrophy() {}

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("trophy").requires(source -> source.hasPermission(4))
            .then(Commands.literal("list").executes(ctx -> {
                var ids = Definitions.trophies().keySet();
                if (ids.isEmpty()) throw EMPTY.create();
                ctx.getSource().sendSuccess(() -> Component.translatable("commands.trophy.list", String.join(", ", ids)), false);
                return ids.size();
            }))
            .then(Commands.literal("award")
                .then(Commands.argument("arguments", StringArgumentType.greedyString())
                    .suggests((ctx, builder) -> {
                        String text = builder.getRemaining();
                        int first = text.indexOf(' ');
                        if (first < 0) return SharedSuggestionProvider.suggest(Definitions.trophies().keySet(), builder);
                        int second = text.indexOf(' ', first + 1);
                        var offset = builder.createOffset(builder.getStart() + (second < 0 ? first : second) + 1);
                        return second < 0 ? SharedSuggestionProvider.suggest(ctx.getSource().getOnlinePlayerNames(), offset)
                                : SharedSuggestionProvider.suggest(java.util.List.of("true", "false"), offset);
                    })
                    .executes(ctx -> award(ctx.getSource(), StringArgumentType.getString(ctx, "arguments"))))));
    }

    private static int award(CommandSourceStack source, String args)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        StringReader reader = new StringReader(args);
        reader.skipWhitespace();
        // Legacy IDs are arbitrary tokens; Brigadier's unquoted string would reject colons.
        String id;
        if (reader.canRead() && StringReader.isQuotedStringStart(reader.peek())) id = reader.readQuotedString();
        else {
            int start = reader.getCursor();
            while (reader.canRead() && !Character.isWhitespace(reader.peek())) reader.skip();
            id = reader.getString().substring(start, reader.getCursor());
        }
        if (!Definitions.trophies().containsKey(id)) throw UNKNOWN.create(id);
        reader.skipWhitespace();
        ServerPlayer player = reader.canRead() ? new EntitySelectorParser(reader, source.hasPermission(2)).parse().findSinglePlayer(source)
                : source.getPlayerOrException();
        reader.skipWhitespace();
        boolean withDescription = reader.canRead() && Boolean.parseBoolean(reader.readUnquotedString());
        AmazingTrophiesAPI.give(id, player, withDescription);
        source.sendSuccess(() -> Component.translatable("commands.trophy.award.success", id, player.getGameProfile().getName()), true);
        return 1;
    }
}
