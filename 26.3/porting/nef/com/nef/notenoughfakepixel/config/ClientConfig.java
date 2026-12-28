package com.nef.notenoughfakepixel.config;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.nef.notenoughfakepixel.Configuration;
import com.nef.notenoughfakepixel.items.ItemBrowser;
import com.nef.notenoughfakepixel.items.ItemCatalog;
import com.nef.notenoughfakepixel.env.registers.RegisterCommand;
import com.nef.notenoughfakepixel.env.registers.RegisterEvents;
import com.nef.notenoughfakepixel.env.registers.RegisterKeybind;
import com.nef.notenoughfakepixel.deps.moulconfig.common.IMinecraft;
import net.minecraft.resources.Identifier;
import com.nef.notenoughfakepixel.deps.moulconfig.managed.GsonMapper;
import com.nef.notenoughfakepixel.deps.moulconfig.managed.ManagedConfig;
import com.nef.notenoughfakepixel.deps.moulconfig.managed.ManagedConfigBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.commands.CommandBuildContext;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@RegisterEvents
@RegisterCommand
public final class ClientConfig implements ClientModInitializer, ClientCommandRegistrationCallback {
    private static final Logger LOGGER = LoggerFactory.getLogger("notenoughfakepixel");
    @RegisterKeybind
    private static final KeyMapping OPEN_CONFIG = new KeyMapping(
            "key.notenoughfakepixel.open_config", InputConstants.Type.KEYBOARD,
            InputConstants.KEY_P, KeyMapping.Category.register(Identifier.fromNamespaceAndPath("notenoughfakepixel", "main")));

    private static ManagedConfig<Configuration> config;
    private String pendingSearch;
    private String browserMode;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (OPEN_CONFIG.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) {
                    queueScreen("");
                }
            }
            if (pendingSearch == null || client.player == null) {
                return;
            }
            if (browserMode != null) {
                ItemBrowser.open(browserMode, pendingSearch);
                pendingSearch = null;
                browserMode = null;
                return;
            }
            var editor = managedConfig().getEditor();
            if (!pendingSearch.isBlank()) {
                SettingsSearch.open(editor, pendingSearch.trim());
            }
            pendingSearch = null;
            IMinecraft.INSTANCE.openWrappedScreen(editor);
            if (client.gui.screen() != null) {
                ScreenEvents.remove(client.gui.screen()).register(removed -> saveConfiguration());
            }
        });
    }

    @Override
    public void register(CommandDispatcher<FabricClientCommandSource> dispatcher, CommandBuildContext registryAccess) {
        for (String root : new String[]{"nef", "notenoughfakepixel"}) {
            var command = ClientCommands.literal(root)
                .executes(context -> queueScreen(""))
                .then(ClientCommands.argument("search", StringArgumentType.greedyString())
                        .suggests((context, builder) -> SettingsSearch.suggest(managedConfig(), builder))
                        .executes(context -> queueScreen(StringArgumentType.getString(context, "search"))));
            for (String mode : new String[]{"items", "recipe", "uses"}) {
                command.then(ClientCommands.literal(mode)
                    .executes(context -> queueBrowser(mode, ""))
                    .then(ClientCommands.argument("item", StringArgumentType.greedyString())
                        .suggests((context, builder) -> ItemCatalog.get().suggest(builder))
                        .executes(context -> queueBrowser(mode, StringArgumentType.getString(context, "item")))));
            }
            dispatcher.register(command);
        }
    }

    public static Configuration configuration() {
        return managedConfig().getInstance();
    }

    public static void saveConfiguration() {
        managedConfig().saveToFile();
    }

    private static ManagedConfig<Configuration> managedConfig() {
        if (config == null) {
            var file = FabricLoader.getInstance().getConfigDir().resolve("notenoughfakepixel.json").toFile();
            var builder = new ManagedConfigBuilder<>(file, Configuration.class);
            var mapper = new GsonMapper<>(Configuration.class);
            mapper.getGsonBuilder().setPrettyPrinting();
            builder.setMapper(mapper);
            builder.setLoadFailed((data, error) ->
                    LOGGER.warn("Could not read {}. Using default settings.", data.getFile(), error));
            builder.setSaveFailed((data, error) ->
                    LOGGER.error("Could not save {}", data.getFile(), error));
            builder.setAfterLoad(data -> {
                var configuration = data.getInstance();
                boolean pestColorsMigrated = configuration.garden.migratePestColorDefaults();
                boolean mobDisplayMigrated = configuration.dungeons.mobs.migrateStarredMobDisplay();
                boolean scorePositionMigrated = configuration.dungeons.scoreSecrets.migrateScorePosition(
                        configuration.dungeons.map.dungeonsMapPos);
                boolean statBarPositionsMigrated = configuration.overlays.migrateStatBarPositions();
                if ((pestColorsMigrated || mobDisplayMigrated || scorePositionMigrated || statBarPositionsMigrated)
                        && data.getFile().isFile()) {
                    data.saveToFile();
                }
            });
            MoulConfigEditors.register(builder);
            config = new ManagedConfig<>(builder);
        }
        return config;
    }

    private int queueScreen(String search) {
        browserMode = null;
        pendingSearch = search;
        return 1;
    }

    private int queueBrowser(String mode, String query) {
        browserMode = mode;
        pendingSearch = query;
        return 1;
    }
}
