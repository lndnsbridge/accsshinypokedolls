package dev.accs.shinypokedolls;

import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;

public final class Messages {
    private static final String PREFIX = "<gold><b>ACCS</b></gold><white><b>ShinyPokedolls</b> |</white><reset> ";
    public String success = PREFIX + "<green>Your PokéDoll is now shiny!</green>";
    public String alreadyShiny = PREFIX + "<yellow>This PokéDoll is already shiny.</yellow>";
    public String failure = PREFIX + "<red>This PokéDoll could not be converted.</red>";

    public static Messages load() {
        var path = FabricLoader.getInstance().getConfigDir().resolve("ACCS/ACCSShinyPokedolls.json");
        var gson = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
        try {
            if (Files.exists(path)) {
                var result = gson.fromJson(Files.readString(path), Messages.class);
                if (result == null || result.success == null || result.alreadyShiny == null || result.failure == null)
                    throw new IllegalArgumentException("All three messages must be strings (empty disables feedback)");
                return result;
            }
            Files.createDirectories(path.getParent());
            var defaults = new Messages();
            Files.writeString(path, gson.toJson(defaults) + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW);
            return defaults;
        } catch (IOException | RuntimeException e) {
            // Do not overwrite an administrator's invalid file or silently reset it.
            throw new IllegalStateException("Cannot load " + path, e);
        }
    }

    public static void send(ServerPlayerEntity player, String message) {
        if (message.isEmpty()) return;
        try {
            var component = message.contains("<") ? MiniMessage.miniMessage().deserialize(message)
                : LegacyComponentSerializer.legacyAmpersand().deserialize(message.replace('§', '&'));
            var text = Text.Serialization.fromJson(GsonComponentSerializer.gson().serialize(component),
                player.getRegistryManager());
            if (text != null) player.sendMessage(text, false);
        } catch (RuntimeException e) {
            ShinyPokedolls.LOGGER.warn("Unable to render configured PokéDoll feedback", e);
        }
    }
}
