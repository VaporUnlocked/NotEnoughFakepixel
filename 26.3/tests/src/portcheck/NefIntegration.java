package portcheck;

import com.nef.notenoughfakepixel.config.ClientConfig;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import org.lwjgl.sdl.SDLMouse;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.platform.InputConstants;
import com.nef.notenoughfakepixel.items.ItemCatalog;
import com.nef.notenoughfakepixel.nefrepo.NefRepo;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import com.nef.notenoughfakepixel.serverdata.SkyblockData;
import com.nef.notenoughfakepixel.features.skyblock.dungeons.TerminalSolver;
import java.util.*;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.scores.*;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

public final class NefIntegration implements ClientModInitializer {
    private boolean started;
    private int tick;
    private Minecraft mc;
    private Objective objective;
    private void verify(boolean okay, String name) {
        if (!okay) throw new AssertionError(name);
        log("PASS " + name);
    }
    private void dungeon() throws Exception {
        var board = mc.level.getScoreboard();
        objective = board.addObjective("nefcheck", ObjectiveCriteria.DUMMY, Component.literal("§6SKYBLOCK"),
                ObjectiveCriteria.RenderType.INTEGER, false, null);
        int n = 12;
        for (String row : List.of("§b⏣ The Catacombs (F7)", "Dungeon Cleared: 72% (232)", "Summer 2nd", "12:15pm")) {
            var score = board.getOrCreatePlayerScore(ScoreHolder.forNameOnly("row"+n), objective);
            score.set(n--);
            score.display(Component.literal(row));
        }
        board.setDisplayObjective(DisplaySlot.SIDEBAR, objective);
        var connection = mc.getConnection();
        var field = connection.getClass().getDeclaredField("listedPlayers");
        field.setAccessible(true);
        @SuppressWarnings("unchecked") var tab = (Set<PlayerInfo>) field.get(connection);
        int i = 0;
        for (String row : List.of("§9§lServer Info", " Server: sbdungeon-32", " Area: The Catacombs", " Dungeon: Catacombs",
                " Profile: Apple", " Speed: ✦275", " Secrets Found: 57.5%", " Secrets Found: 23", " Deaths: 2", " Time Elapsed: 2m 26s")) {
            var info = new PlayerInfo(new GameProfile(UUID.randomUUID(), String.format("info%02d",i++)), false);
            info.setTabListDisplayName(Component.literal(row));
            tab.add(info);
        }
        var extra = new CompoundTag();
        extra.putString("id", "ASPECT_OF_THE_END");
        var data = new CompoundTag();
        data.put("ExtraAttributes", extra);
        var held = new ItemStack(Items.DIAMOND_SWORD);
        held.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
        mc.player.getInventory().setItem(mc.player.getInventory().getSelectedSlot(), held);
    }
    private void validateData() {
        log("state " + SkyblockData.currentLocation() + " " + SkyblockData.currentFloor() + " " + SkyblockData.dungeonRunStats());
        verify(SkyblockData.isSkyblock() && SkyblockData.currentLocation().isDungeon()
                && SkyblockData.currentFloor().name().equals("F7") && SkyblockData.clearedPercentage()==72, "F7 state");
        verify(SkyblockData.dungeonRunStats().secretsFound()==23 && SkyblockData.speed()==275 && "Apple".equals(SkyblockData.currentProfile()), "tab data");
        verify(SkyblockData.lastHandItemId().equals("ASPECT_OF_THE_END"), "held item data");
        new ClientboundSetActionBarTextPacket(Component.literal("650/900❤     227❈ Defense     345/512✎ Mana")).handle(mc.getConnection());
    }
    private void terminal() {
        var inventory = mc.player.getInventory();
        var menu = ChestMenu.threeRows(7, inventory);
        mc.player.containerMenu = menu;
        var screen = new ContainerScreen(menu, inventory, Component.literal("Correct all the panes!"));
        mc.gui.setScreen(screen);
        var contents = new ArrayList<ItemStack>(Collections.nCopies(menu.slots.size(),ItemStack.EMPTY));
        contents.set(10, new ItemStack(port263.Compat.item("red_stained_glass_pane")));
        contents.set(11, new ItemStack(port263.Compat.item("lime_stained_glass_pane")));
        new ClientboundContainerSetContentPacket(7, 1, contents, ItemStack.EMPTY).handle(mc.getConnection());
        var solver = TerminalSolver.INSTANCE;
        verify(solver.custom(mc, screen), "terminal activated by inventory packet");
        verify(!solver.blocksClick(mc,7,10,ContainerInput.PICKUP) && solver.blocksClick(mc,7,11,ContainerInput.PICKUP), "terminal valid and invalid clicks");
        new ClientboundContainerSetSlotPacket(7,2,12,new ItemStack(port263.Compat.item("red_stained_glass_pane"))).handle(mc.getConnection());
        verify(!solver.blocksClick(mc,7,12,ContainerInput.PICKUP), "terminal slot update");
    }
    @Override public void onInitializeClient() {
        if (!Boolean.getBoolean("nef.integration")) return;
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            mc = client;
            try { step(); }
            catch (Throwable failure) {
                System.err.println("NEF-CHECK FAILED at " + tick);
                failure.printStackTrace();
                tick = 10000;
                mc.stop();
            }
        });
    }
    private void command(String command) throws Exception {
        int result = ClientCommands.getActiveDispatcher().execute(command,
                (FabricClientCommandSource) (Object) mc.getConnection().getSuggestionsProvider());
        log("command /" + command + " result " + result);
    }
    private void shot(String filename) {
        var window = mc.getWindow();
        log(filename + " screen=" + mc.gui.screen() + " size=" + window.getGuiScaledWidth() + "x" + window.getGuiScaledHeight());
        Screenshot.grab(mc.gameDirectory, filename + ".png", mc.gameRenderer.mainRenderTarget(), 1,
                text -> log(text.getString()));
    }
    private void log(String message) { System.out.println("NEF-CHECK " + message); }
    private void type(String text) {
        text.codePoints().forEach(c -> mc.keyboardHandler.charTyped(mc.getWindow().handle(),new CharacterEvent(c)));
    }
    private void key(int sc, int code) {
        var event = new KeyEvent(sc,code,0);
        mc.keyboardHandler.keyPress(mc.getWindow().handle(),1,event);
        mc.keyboardHandler.keyPress(mc.getWindow().handle(),0,event);
    }
    private void catalog() {
        verify(!NefRepo.accessories().snapshot().data().accessories().isEmpty(), "accessories loaded");
        verify(!NefRepo.pets().snapshot().data().isEmpty(), "pets loaded");
        verify(!NefRepo.fairySouls().snapshot().data().values().stream().allMatch(List::isEmpty), "Fairy Soul coordinates loaded");
        var data=ItemCatalog.get();
        var sword=data.exact("Aspect of the End");
        verify(data.filter("").size()==8230 && sword!=null && sword.id.equals("ASPECT_OF_THE_END"),"catalog and name lookup");
        var recipe=sword.pages(false).getFirst();
        verify(recipe.type().equals("Crafting") && recipe.ingredients().get(1).item().id.equals("ENCHANTED_EYE_OF_ENDER")
                && recipe.ingredients().get(1).amount().equals("16") && recipe.ingredients().get(7).item().id.equals("ENCHANTED_DIAMOND"), "3x3 ingredient counts and layout");
        verify(sword.pages(true).stream().anyMatch(r->r.output().item().id.equals("ASPECT_OF_THE_VOID")), "reverse recipe");
        verify(data.filter("").stream().map(i->i.icon).distinct().allMatch(i->net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.Identifier.withDefaultNamespace(i)).isPresent()), "all vanilla icons resolve");
        verify(data.exact("HYPERION").stats.contains("Damage: +260"), "gear stats");
    }
    private static final class TestChat extends ChatScreen {
        TestChat() { super("/",true); }
        String text() { return input.getValue(); }
    }
    private void move(double x, double y) {
        var w = mc.getWindow();
        mc.mouseHandler.onMove(w.handle(), x * w.getScreenWidth() / w.getGuiScaledWidth(),
                y * w.getScreenHeight() / w.getGuiScaledHeight(), 0, 0);
    }
    private void click(double x, double y, int button) {
        move(x, y);
        var info = new MouseButtonInfo(button, 0);
        mc.mouseHandler.onButton(mc.getWindow().handle(), info, 1);
        mc.mouseHandler.onButton(mc.getWindow().handle(), info, 0);
        log("clicked " + button + " at " + x + "," + y);
    }
    private void step() throws Exception {
        if (!started && mc.gui.screen() instanceof TitleScreen title && mc.gui.overlay() == null) {
            started = true;
            verify(mc.getWindow().getGuiScaledWidth()==480 && mc.getWindow().getGuiScaledHeight()==300,
                    "960x600 client with 2x GUI");
            var settings = new LevelSettings("NEF Test", GameType.SURVIVAL, LevelSettings.DifficultySettings.DEFAULT,
                    true, WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("nef-test", settings, new WorldOptions(42L, false, false),
                    lookup -> lookup.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), title);
        }
        if (mc.player == null || mc.level == null || mc.gui.overlay() != null) return;
        ++tick;
        if (tick == 20 && Boolean.getBoolean("nef.reload")) {
            verify(ClientConfig.configuration().qol.qolCropsHeight && ClientConfig.configuration().overlays.statBars.statOverlay,
                    "settings loaded from previous process");
            tick = 136;
        }
        switch (tick) {
            case 36 -> {
                var dispatcher = ClientCommands.getActiveDispatcher();
                for (String partial : new String[]{"nef ","nef dun","notenoughfakepixel Enable stat","nef treas","nef recipe hype"}) {
                    var src = (FabricClientCommandSource)(Object)mc.getConnection().getSuggestionsProvider();
                    log(partial+" -> "+dispatcher.getCompletionSuggestions(dispatcher.parse(partial,src)).join().getList().stream().map(s->s.getText()).toList());
                }
                command("nef");
            }
            case 52 -> shot("settings");
            case 62 -> click(98, 110, SDLMouse.SDL_BUTTON_LEFT);
            case 78 -> shot("category");
            case 82 -> click(228, 229, SDLMouse.SDL_BUTTON_LEFT);
            case 90 -> { verify(ClientConfig.configuration().qol.qolCropsHeight,"edited crop height"); mc.gui.setScreen(null); }
            case 96 -> command("nef Enable Stat Bars");
            case 108 -> shot("opened");
            case 116 -> shot("search");
            case 120 -> click(228, 119, SDLMouse.SDL_BUTTON_LEFT);
            case 127 -> shot("toggle");
            case 130 -> { verify(ClientConfig.configuration().overlays.statBars.statOverlay,"edited stat bars"); mc.gui.setScreen(null); }
            case 140 -> dungeon();
            case 168 -> validateData();
            case 180 -> shot("dungeon");
            case 187 -> terminal();
            case 201 -> shot("terminal");
            case 210 -> {
                mc.gui.setScreen(null);
                mc.player.containerMenu = mc.player.inventoryMenu;
                objective.setDisplayName(Component.literal("FAKEPIXEL"));
            }
            case 220 -> verify(!SkyblockData.isSkyblock() && !SkyblockData.currentLocation().isDungeon(), "lobby reset");
            case 225 -> { catalog(); mc.gui.setScreen(new InventoryScreen(mc.player)); }
            case 236 -> shot("inventory");
            case 242 -> { click(361,36,SDLMouse.SDL_BUTTON_LEFT); type("Aspect of the End"); }
            case 252 -> shot("filtered");
            case 257 -> click(348,58,SDLMouse.SDL_BUTTON_LEFT);
            case 267 -> shot("inventoryrecipe");
            case 274 -> {
                verify(mc.player.containerMenu.getCarried().isEmpty() && mc.gui.screen() instanceof InventoryScreen,"inventory click isolation");
                mc.gui.setScreen(null);
                command("nef recipe Hyperion");
            }
            case 285 -> shot("hyperion");
            case 296 -> { mc.gui.setScreen(null); command("notenoughfakepixel uses ASPECT_OF_THE_END"); }
            case 305 -> shot("uses");
            case 310 -> { mc.gui.setScreen(null); command("nef Item List"); }
            case 322 -> shot("itemsettings");
            case 330 -> { mc.gui.setScreen(null); mc.gui.setScreen(new TestChat()); }
            case 335 -> type("nef recipe hyperio");
            case 341 -> { shot("chat"); key(InputConstants.KEY_TAB,9); }
            case 349 -> { verify(((TestChat)mc.gui.screen()).text().equals("/nef recipe Hyperion"),"Tab in chat"); shot("completed"); }
            case 354 -> { mc.gui.setScreen(null); key(InputConstants.KEY_P,'p'); }
            case 364 -> {
                verify(mc.gui.screen()!=null && mc.gui.screen().getClass().getSimpleName().contains("MoulConfig"),"P opens editor");
                mc.gui.setScreen(null); command("nef Item List");
            }
            case 374 -> click(223,119,SDLMouse.SDL_BUTTON_LEFT);
            case 380 -> {
                verify(!ClientConfig.configuration().itemList.enabled,"disable item list");
                click(223,119,SDLMouse.SDL_BUTTON_LEFT);
            }
            case 390 -> {
                verify(ClientConfig.configuration().itemList.enabled,"enable item list");
                click(225,174,SDLMouse.SDL_BUTTON_LEFT);
            }
            case 401 -> {
                shot("fromsettings");
                verify(mc.gui.screen()!=null && mc.gui.screen().getClass().getSimpleName().equals("BrowserScreen"),"open viewer from editor");
                key(InputConstants.KEY_ESCAPE,27);
            }
            case 412 -> {
                verify(mc.gui.screen()!=null && mc.gui.screen().getClass().getSimpleName().contains("MoulConfig"),"return from browser");
                mc.gui.setScreen(null);
                var data=new CompoundTag();
                data.putString("id","ASPECT_OF_THE_END");
                var sword=new ItemStack(Items.DIAMOND_SWORD);
                sword.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
                mc.player.getInventory().setItem(0,sword);
                mc.gui.setScreen(new InventoryScreen(mc.player));
            }
            case 418 -> move(168,217);
            case 423 -> key(InputConstants.KEY_R,'r');
            case 430 -> move(68,80);
            case 438 -> { shot("hotkey"); click(68,80,SDLMouse.SDL_BUTTON_LEFT); }
            case 448 -> { shot("ingredient"); key(InputConstants.KEY_BACKSPACE,8); }
            case 455 -> key(InputConstants.KEY_ESCAPE,27);
            case 461 -> move(168,217);
            case 465 -> key(InputConstants.KEY_U,'u');
            case 474 -> { shot("hotkeyuses"); key(InputConstants.KEY_ESCAPE,27); }
            case 480 -> {
                verify(mc.gui.screen() instanceof InventoryScreen && mc.player.getInventory().getItem(0).is(Items.DIAMOND_SWORD)
                        && mc.player.containerMenu.getCarried().isEmpty(),"R and U keep the inventory open and the item in place");
                click(360,36,SDLMouse.SDL_BUTTON_LEFT); type("Hyperion"); move(348,58);
            }
            case 487 -> { shot("itemhover"); click(348,58,SDLMouse.SDL_BUTTON_RIGHT); }
            case 495 -> {
                shot("rightclick");
                mc.gui.setScreen(null);
                mc.gui.setScreen(new TestChat());
            }
            case 502 -> type("notenoughfakepixel Enable stat");
            case 510 -> key(InputConstants.KEY_TAB,9);
            case 516 -> {
                verify(((TestChat)mc.gui.screen()).text().equals("/notenoughfakepixel Enable Stat Bars"),"multiword setting Tab in chat");
                key(InputConstants.KEY_RETURN,13);
            }
            case 527 -> {
                verify(mc.gui.screen()!=null && mc.gui.screen().getClass().getSimpleName().contains("MoulConfig"),"submitted suggestion opens editor");
                shot("submitted");
                mc.gui.setScreen(null);
                command("nef items Abiphone");
            }
            case 538 -> shot("abiphone");
            case 548 -> { mc.gui.setScreen(null); log("FINISHED"); mc.stop(); }
        }
    }
}
