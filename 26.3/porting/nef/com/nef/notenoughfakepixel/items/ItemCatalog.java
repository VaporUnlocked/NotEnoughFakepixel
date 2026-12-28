package com.nef.notenoughfakepixel.items;

import com.google.common.collect.ImmutableMultimap;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.nef.notenoughfakepixel.utils.SkyblockItemData;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

/** The index contains only names, icon identifiers, ingredients and acquisition data. */
public final class ItemCatalog {
    private static final CompletableFuture<ItemCatalog> DATA = CompletableFuture.supplyAsync(ItemCatalog::new);
    public static void preload() {}
    public static ItemCatalog get() { return DATA.join(); }

    public static final class Entry {
        public final String id, label, name, search, icon, texture;
        public final List<String> stats = new ArrayList<>();
        private static int pendingSkins;
        private static long resumeSkins;
        private boolean requested;
        private ItemStack preview;
        private final List<Recipe> recipes = new ArrayList<>(), uses = new ArrayList<>();
        private Entry(String id, String label, String icon, String texture) {
            this.id = id;
            this.label = label;
            this.name = ChatFormatting.stripFormatting(label).strip();
            this.search = normalize(name) + " " + normalize(id);
            this.icon = icon;
            this.texture = texture;
        }
        public List<Recipe> pages(boolean usages) { return usages ? uses : recipes; }

        /** Resolve visible icons on the game thread only. Never deserialize commands or NBT from a feed. */
        public ItemStack stack() {
            if (preview == null) {
                var item = BuiltInRegistries.ITEM.getOptional(Identifier.withDefaultNamespace(icon)).orElse(Items.PAPER);
                preview = new ItemStack(item);
                if (id.startsWith("ENCHANTED_")) preview.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
            // A page can contain over 100 heads. Bound Minecraft's asynchronous skin work,
            // and stop requesting textures temporarily when its service is unavailable.
            if (!requested && !texture.isEmpty() && icon.equals("player_head") && pendingSkins < 3
                    && System.currentTimeMillis() >= resumeSkins) {
                requested = true;
                var url = "https://textures.minecraft.net/texture/" + texture;
                var payload = "{\"textures\":{\"SKIN\":{\"url\":\"" + url + "\"}}}";
                var property = new Property("textures", Base64.getEncoder().encodeToString(payload.getBytes(StandardCharsets.UTF_8)));
                var properties = new PropertyMap(ImmutableMultimap.of("textures", property));
                var profile = new GameProfile(UUID.nameUUIDFromBytes(texture.getBytes(StandardCharsets.UTF_8)), "NEF", properties);
                Minecraft client = Minecraft.getInstance();
                ++pendingSkins;
                client.getSkinManager().get(profile).whenCompleteAsync((skin, failure) -> {
                    --pendingSkins;
                    if (failure != null || skin.isEmpty()) {
                        resumeSkins = System.currentTimeMillis() + 60_000;
                        requested = false;
                    } else {
                        preview.set(DataComponents.PROFILE, ResolvableProfile.createResolved(profile));
                    }
                }, client);
            }
            return preview;
        }
    }

    public record Part(Entry item, String amount) {}
    public record Recipe(String type, Part output, List<Part> ingredients, String detail) {}
    private final Map<String, Entry> byId = new LinkedHashMap<>();
    private final Map<String, Entry> byName = new HashMap<>();
    private final List<Entry> all;

    private ItemCatalog() {
        try (var in = Objects.requireNonNull(ItemCatalog.class.getResourceAsStream("/assets/notenoughfakepixel/catalog.json"));
             var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            var root = JsonParser.parseReader(reader).getAsJsonObject();
            for (var element : root.getAsJsonArray("items")) {
                var a = element.getAsJsonArray();
                var item = new Entry(a.get(0).getAsString(), a.get(1).getAsString(), a.get(2).getAsString(), a.get(3).getAsString());
                a.get(4).getAsJsonArray().forEach(s -> item.stats.add(s.getAsString()));
                byId.put(item.id, item);
                byName.putIfAbsent(normalize(item.name), item);
            }
            // Group variants by their SkyBlock ID. Keep custom heads together after native icons.
            all = byId.values().stream().sorted(Comparator.comparing((Entry e) -> e.icon.equals("player_head"))
                    .thenComparing(e -> e.id, String.CASE_INSENSITIVE_ORDER)).toList();
            byId.put("SKYBLOCK_COIN", new Entry("SKYBLOCK_COIN", "§6Coins", "gold_nugget", ""));
            for (var element : root.getAsJsonArray("recipes")) {
                var a = element.getAsJsonArray();
                var output = part(a.get(1).getAsString());
                var inputs = new ArrayList<Part>(9);
                var sources = new LinkedHashSet<Entry>();
                for (var value : a.get(2).getAsJsonArray()) {
                    Part input = part(value.getAsString());
                    inputs.add(input);
                    if (input.item != null) sources.add(input.item);
                }
                String type = a.get(0).getAsString(), detail = a.get(3).getAsString();
                if (type.equals("Shop") && byId.containsKey(detail)) {
                    Entry npc = byId.get(detail);
                    detail = npc.name;
                    sources.add(npc);
                }
                var recipe = new Recipe(type, output, List.copyOf(inputs), detail);
                output.item.recipes.add(recipe);
                for (var source : sources) source.uses.add(recipe);
            }
            for (Entry item : byId.values()) {
                item.recipes.sort(Comparator.comparing(r -> priority(r.type)));
                item.uses.sort(Comparator.comparing(r -> priority(r.type)));
            }
        } catch (IOException failure) {
            throw new IllegalStateException("Could not load NEF item catalog", failure);
        }
    }

    private static int priority(String type) {
        return switch (type) { case "Crafting" -> 0; case "Forge" -> 1; case "Pet upgrade" -> 2; default -> 3; };
    }

    private Part part(String token) {
        if (token.isBlank()) return new Part(null, "");
        int split = token.lastIndexOf(':');
        String id = split < 0 ? token : token.substring(0, split);
        String amount = split < 0 ? "1" : token.substring(split + 1).replaceFirst("\\.0+$", "");
        var item = byId.computeIfAbsent(id, k -> new Entry(k, k.replace('_', ' '), "paper", ""));
        return new Part(item, amount);
    }

    static String normalize(String text) {
        return text.replace('_', ' ').strip().toLowerCase(Locale.ROOT);
    }

    public List<Entry> filter(String query) {
        String normalized = normalize(query);
        if (normalized.isEmpty()) return all;
        String[] words = normalized.split("\\s+");
        var results = new ArrayList<Entry>();
        Entry first = exact(query);
        if (first != null) results.add(first);
        outer: for (var item : all) {
            if (item == first) continue;
            for (String word : words) if (!item.search.contains(word)) continue outer;
            results.add(item);
        }
        return results;
    }

    public Entry exact(String query) {
        String key = query.strip().toUpperCase(Locale.ROOT).replace(' ', '_');
        Entry entry = byId.get(key);
        return entry == null ? byName.get(normalize(query)) : entry;
    }

    Entry fromStack(ItemStack stack) {
        if (stack.isEmpty()) return null;
        Entry item = exact(SkyblockItemData.id(stack));
        return item != null ? item : exact(ChatFormatting.stripFormatting(stack.getHoverName().getString()));
    }

    public CompletableFuture<Suggestions> suggest(SuggestionsBuilder builder) {
        String query = builder.getRemaining();
        if (query.isBlank()) return builder.buildFuture();
        boolean ids = query.contains("_");
        var matches = filter(query);
        var options = new LinkedHashSet<String>();
        String prefix = normalize(query);
        for (int pass = 0; pass < 2; pass++) {
            for (var item : matches) {
                String text = ids ? item.id : item.name;
                if (pass == 0 && !normalize(text).startsWith(prefix)) continue;
                if (byName.get(normalize(text)) != item && !ids) text = item.id;
                if (!text.isBlank()) options.add(text);
                if (options.size() >= 32) break;
            }
            if (options.size() >= 32) break;
        }
        options.forEach(builder::suggest);
        return builder.buildFuture();
    }
}
