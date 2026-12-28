package com.nef.notenoughfakepixel.config;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.nef.notenoughfakepixel.Configuration;
import com.nef.notenoughfakepixel.deps.moulconfig.gui.MoulConfigEditor;
import com.nef.notenoughfakepixel.deps.moulconfig.managed.ManagedConfig;
import com.nef.notenoughfakepixel.deps.moulconfig.processor.ProcessedCategory;
import com.nef.notenoughfakepixel.deps.moulconfig.processor.ProcessedOption;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.ChatFormatting;

final class SettingsSearch {
    private SettingsSearch() {}
    private static String clean(String text) {
        return ChatFormatting.stripFormatting(text).strip();
    }

    private static String label(ProcessedCategory category) {
        return clean(category.getDisplayName().getText());
    }

    private static String name(ProcessedOption option) {
        return clean(option.getName().getText());
    }

    static CompletableFuture<Suggestions> suggest(ManagedConfig<Configuration> config, SuggestionsBuilder builder) {
        String query = builder.getRemainingLowerCase().strip();
        var names = new TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        for (var category : config.getProcessor().getAllCategories().values()) {
            if (query.isEmpty() && category.getParentCategoryId() != null) continue;
            String title = label(category);
            if (title.toLowerCase(Locale.ROOT).contains(query)) names.add(title);
            if (query.isEmpty()) continue;
            for (var option : category.getOptions()) {
                String optionName = name(option);
                if (optionName.toLowerCase(Locale.ROOT).contains(query)) names.add(optionName);
            }
        }
        names.remove("");
        names.forEach(builder::suggest);
        return builder.buildFuture();
    }

    static void open(MoulConfigEditor<Configuration> editor, String query) {
        for (var category : editor.getAllCategories().values()) {
            if (label(category).equalsIgnoreCase(query) && editor.setSelectedCategory(category)) return;
        }
        var matches = editor.getAllOptions().stream().filter(o -> name(o).equalsIgnoreCase(query)).toList();
        if (matches.size() == 1 && editor.goToOption(matches.getFirst())) return;
        editor.search(query);
        if (!matches.isEmpty()) editor.setSelectedCategory(matches.getFirst().getCategory());
    }
}
