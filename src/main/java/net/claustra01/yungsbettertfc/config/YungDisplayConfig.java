package net.claustra01.yungsbettertfc.config;

import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import org.slf4j.Logger;

public final class YungDisplayConfig {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String REPLACEMENTS = "/assets/yungsbettertfc/config/display_equipment.json";

    private YungDisplayConfig() {}

    public static void apply(ServerAboutToStartEvent event) {
        boolean fortresses = ModList.get().isLoaded("betterfortresses");
        boolean strongholds = ModList.get().isLoaded("betterstrongholds");
        if (!fortresses && !strongholds) {
            return;
        }

        Map<String, String> replacements = new LinkedHashMap<>();
        try (var reader = new InputStreamReader(
                Objects.requireNonNull(YungDisplayConfig.class.getResourceAsStream(REPLACEMENTS)),
                StandardCharsets.UTF_8)) {
            JsonParser.parseReader(reader).getAsJsonObject().asMap().forEach((source, target) -> {
                String id = target.getAsString();
                if (BuiltInRegistries.ITEM.containsKey(ResourceLocation.parse(id))) {
                    replacements.put(source, id);
                } else {
                    LOGGER.warn("Unknown display equipment {}, retaining {}", id, source);
                }
            });
        } catch (IOException | JsonParseException ex) {
            LOGGER.warn("Could not read display equipment replacements", ex);
            return;
        }

        Path config = FMLPaths.CONFIGDIR.get();
        // Both YUNG mods create these files during construction and read them again when the level loads.
        if (fortresses) {
            update(config.resolve("betterfortresses/neoforge-1_21/itemframes.json"), replacements, false);
        }
        if (strongholds) {
            Path dir = config.resolve("betterstrongholds/neoforge-1_21");
            update(dir.resolve("itemframes.json"), replacements, false);
            update(dir.resolve("armorstands.json"), replacements, true);
        }
    }

    private static void update(Path file, Map<String, String> replacements, boolean armorStands) {
        try {
            JsonObject original;
            try (var reader = Files.newBufferedReader(file)) {
                original = JsonParser.parseReader(reader).getAsJsonObject();
            }
            JsonObject updated = original.deepCopy();
            Map<String, String> helmets = new LinkedHashMap<>(replacements);
            if (armorStands && replacements.containsKey("minecraft:iron_helmet")) {
                // An air roll keeps the template's marker helmet, which the old processor also converted.
                helmets.put("minecraft:air", replacements.get("minecraft:iron_helmet"));
            }
            for (var entry : updated.entrySet()) {
                if (entry.getValue() instanceof JsonObject selector
                        && selector.has("entries") && selector.has("defaultItem")) {
                    boolean helmet = armorStands && (entry.getKey().equals("commonHelmets")
                            || entry.getKey().equals("rareHelmets"));
                    replaceItems(selector, helmet ? helmets : replacements);
                }
            }
            if (!updated.equals(original)) {
                Path temp = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
                try {
                    String json = new GsonBuilder().setPrettyPrinting().create().toJson(updated);
                    Files.writeString(temp, json + "\n");
                    Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(temp);
                }
            }
        } catch (IOException | JsonParseException | IllegalStateException | IllegalArgumentException ex) {
            LOGGER.warn("Could not update YUNG display config {}", file, ex);
        }
    }

    private static void replaceItems(JsonObject selector, Map<String, String> replacements) {
        JsonObject entries = selector.getAsJsonObject("entries");
        if (entries.keySet().stream().anyMatch(replacements::containsKey)) {
            Map<String, BigDecimal> probabilities = new LinkedHashMap<>();
            entries.asMap().forEach((id, weight) -> probabilities.merge(
                    replacements.getOrDefault(id, id), weight.getAsBigDecimal(), BigDecimal::add));
            JsonObject combined = new JsonObject();
            probabilities.forEach(combined::addProperty);
            selector.add("entries", combined);
        }
        String fallback = replacements.get(selector.get("defaultItem").getAsString());
        if (fallback != null) {
            selector.addProperty("defaultItem", fallback);
        }
    }
}
