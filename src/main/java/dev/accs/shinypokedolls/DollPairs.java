package dev.accs.shinypokedolls;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;

public final class DollPairs {
    private final Map<String, String> pairs;
    private final Set<String> shiny;

    public DollPairs() {
        var stream = DollPairs.class.getResourceAsStream("/doll-pairs.json");
        if (stream == null) throw new IllegalStateException("Missing native doll pair manifest");
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            Map<String, String> loaded = new Gson().fromJson(reader, new TypeToken<Map<String, String>>() {}.getType());
            pairs = Map.copyOf(loaded);
            shiny = Set.copyOf(pairs.values());
        } catch (Exception e) {
            throw new IllegalStateException("Invalid native doll pair manifest", e);
        }
    }

    public String target(String normal) { return pairs.get(normal); }
    public boolean isShiny(String id) { return shiny.contains(id); }
    public Map<String, String> entries() { return pairs; }
}
