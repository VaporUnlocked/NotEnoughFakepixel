package port263;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.textures.GpuTexture;
import java.net.URI;
import java.nio.FloatBuffer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.TeamColor;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionfc;
import org.joml.Vector4f;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDLMisc;

public final class Compat {
    private static final int[] COLORS = {
            0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
            0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
    };
    private static final Map<String, KeyMapping.Category> LEGACY_CATEGORIES = new ConcurrentHashMap<>();

    private Compat() { }

    public static Screen screen(Minecraft client) { return client.gui.screen(); }
    public static void setScreen(Minecraft client, Screen screen) { client.gui.setScreen(screen); }
    public static Overlay overlay(Minecraft client) { return client.gui.overlay(); }
    public static boolean hideGui(Options options) { return Minecraft.getInstance().gui.hud.isHidden(); }
    public static ChatComponent chat(Gui gui) { return gui.hud.getChat(); }
    public static PlayerTabOverlay tabList(Gui gui) { return gui.hud.getTabList(); }
    public static void subtitle(Gui gui, Component message) { gui.hud.setSubtitle(message); }
    public static void title(Gui gui, Component message) { gui.hud.setTitle(message); }
    public static void titleTimes(Gui gui, int in, int hold, int out) { gui.hud.setTimes(in, hold, out); }
    public static void displayMessage(LocalPlayer player, Component text, boolean overlay) {
        if (overlay) {
            player.sendOverlayMessage(text);
        } else {
            player.sendSystemMessage(text);
        }
    }

    public static void openUri(Util.OS platform, String target) { SDLMisc.SDL_OpenURL(URI.create(target).toASCIIString()); }
    public static Item item(String id) { return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id)); }
    public static Block block(String id) { return BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace(id)); }
    public static SoundEvent sound(String id) {
        return BuiltInRegistries.SOUND_EVENT.getValue(Identifier.withDefaultNamespace(id));
    }

    public static boolean itemIs(ItemStack stack, Item expected) { return stack.getItem() == expected; }
    public static boolean blockIs(BlockState state, Block expected) { return state.getBlock() == expected; }
    public static float particleSpeed(ClientboundLevelParticlesPacket packet) {
        return Math.max(packet.xMaxSpeed(), Math.max(packet.yMaxSpeed(), packet.zMaxSpeed()));
    }

    public static Vec3 interpolationPosition(InterpolationHandler handler) { return handler.target().position(); }
    public static int clickButton(ServerboundContainerClickPacket packet) { return packet.buttonNum(); }
    public static int clickSlot(ServerboundContainerClickPacket packet) { return packet.slotNum(); }
    public static void playSound(SoundManager manager, SoundInstance sound) { manager.play(sound); }
    public static int bufferSize(net.minecraft.client.renderer.rendertype.RenderType layer) { return 4096; }

    public static void clearColorTexture(CommandEncoder encoder, GpuTexture texture, int color) {
        encoder.clearColorTexture(texture, new Vector4f(((color >>> 16) & 255) / 255.0f,
                ((color >>> 8) & 255) / 255.0f, (color & 255) / 255.0f, ((color >>> 24) & 255) / 255.0f));
    }

    public static ChatFormatting formatByName(String name) {
        if (name == null) {
            return null;
        }
        String normalized = name.toUpperCase(Locale.ROOT).replaceAll("[^A-Z]", "");
        for (ChatFormatting value : ChatFormatting.values()) {
            if (value.name().replace("_", "").equals(normalized)) {
                return value;
            }
        }
        return null;
    }

    public static ChatFormatting formatById(int id) {
        return id < 0 ? ChatFormatting.RESET : id < COLORS.length ? ChatFormatting.values()[id] : null;
    }

    public static Integer formatColor(ChatFormatting format) {
        return format.ordinal() < COLORS.length ? COLORS[format.ordinal()] : null;
    }

    public static char formatChar(ChatFormatting format) { return format.toString().charAt(1); }

    public static ChatFormatting teamColor(PlayerTeam team) {
        return team.getColor().map(color -> ChatFormatting.valueOf(color.name())).orElse(ChatFormatting.RESET);
    }

    public static DisplaySlot teamSlot(ChatFormatting color) {
        return color != null && color.ordinal() < COLORS.length ? TeamColor.valueOf(color.name()).displaySlot() : null;
    }

    public static void tooltip(GuiGraphicsExtractor graphics, Font font, List<ClientTooltipComponent> lines, int x, int y,
                               ClientTooltipPositioner positioner, Identifier background) {
        graphics.tooltip(font, lines, x, y, positioner, background, false);
    }

    public static void drawManaged(GuiGraphicsExtractor graphics, Runnable draw) {
        graphics.nextStratum();
        try {
            draw.run();
        } finally {
            graphics.nextStratum();
        }
    }

    public static int drawString(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color,
                                 boolean shadow) {
        graphics.text(font, text, x, y, colorWithAlpha(color), shadow);
        return x + font.width(text) + (shadow ? 1 : 0);
    }

    public static int drawOrdered(GuiGraphicsExtractor graphics, Font font, FormattedCharSequence text,
                                  int x, int y, int color, boolean shadow) {
        graphics.text(font, text, x, y, colorWithAlpha(color), shadow);
        return x + font.width(text) + (shadow ? 1 : 0);
    }

    public static int drawOrdered(GuiGraphicsExtractor graphics, Font font, FormattedCharSequence text,
                                  int x, int y, int color) {
        return drawOrdered(graphics, font, text, x, y, color, true);
    }

    private static int colorWithAlpha(int color) { return (color & 0xFC000000) == 0 ? color | 0xFF000000 : color; }

    public static void drawTexture(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, float u, float v,
                                   int width, int height, int tw, int th) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, width, height, tw, th);
    }

    public static void drawTexture(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int width, int height,
                                   float u, float v, int rw, int rh, int tw, int th) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, u, v, width, height, rw, rh, tw, th);
    }

    public static void drawTexture(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int u, int v,
                                   int width, int height) {
        drawTexture(graphics, texture, x, y, (float) u, (float) v, width, height, 256, 256);
    }

    public static PoseStack guiPose(GuiGraphicsExtractor graphics) { return new GuiPose(graphics); }

    private static final class GuiPose extends PoseStack {
        private final GuiGraphicsExtractor graphics;

        private GuiPose(GuiGraphicsExtractor graphics) {
            this.graphics = graphics;
        }

        @Override public void pushPose() { super.pushPose(); graphics.pose().pushMatrix(); }
        @Override public void popPose() { super.popPose(); graphics.pose().popMatrix(); }
        @Override public void translate(float x, float y, float z) { graphics.pose().translate(x, y); }
        @Override public void translate(double x, double y, double z) { translate((float) x, (float) y, (float) z); }
        @Override public void scale(float x, float y, float z) { graphics.pose().scale(x, y); }
        @Override public void setIdentity() { graphics.pose().identity(); }
        @Override public void rotate(Quaternionfc quaternion) { mulPose(new Matrix4f().rotation(quaternion)); }
        @Override public void mulPose(Matrix4fc matrix) {
            graphics.pose().mul(new Matrix3x2f(matrix.m00(), matrix.m01(), matrix.m10(), matrix.m11(),
                    matrix.m30(), matrix.m31()));
        }
    }

    public static Set<String> nbtKeys(CompoundTag tag) { return tag.keySet(); }
    public static void nbtRemove(CompoundTag tag, String key) { tag.remove(key); }
    public static int nbtInt(CompoundTag tag, String key) { return tag.getIntOr(key, 0); }
    public static long nbtLong(CompoundTag tag, String key) { return tag.getLongOr(key, 0); }
    public static float nbtFloat(CompoundTag tag, String key) { return tag.getFloatOr(key, 0); }
    public static double nbtDouble(CompoundTag tag, String key) { return tag.getDoubleOr(key, 0); }
    public static byte nbtByte(CompoundTag tag, String key) { return tag.getByteOr(key, (byte) 0); }
    public static boolean nbtBoolean(CompoundTag tag, String key) { return tag.getBooleanOr(key, false); }
    public static String nbtString(CompoundTag tag, String key) { return tag.getStringOr(key, ""); }
    public static CompoundTag nbtCompound(CompoundTag tag, String key) { return tag.getCompoundOrEmpty(key); }
    public static boolean nbtContains(CompoundTag tag, String key, int type) {
        Tag value = tag.get(key);
        return value != null && (value.getId() == type || type == 99 && value instanceof NumericTag);
    }

    public static ListTag nbtList(CompoundTag tag, String key, int type) {
        ListTag list = tag.getListOrEmpty(key);
        for (Tag value : list) {
            if (value.getId() != type) {
                return new ListTag();
            }
        }
        return list;
    }

    public static byte nbtListType(ListTag list) { return list.isEmpty() ? 0 : list.get(0).getId(); }
    public static boolean nbtListAdd(ListTag list, Object tag) { return list.add((Tag) tag); }
    public static CompoundTag nbtListCompound(ListTag list, int index) { return list.getCompoundOrEmpty(index); }
    public static String nbtListString(ListTag list, int index) { return list.getStringOr(index, ""); }

    public static Identifier font(Style style) {
        if (style.getFont() instanceof FontDescription.Resource font) {
            return font.id();
        }
        return Identifier.withDefaultNamespace("default");
    }

    public static Style withFont(Style style, Identifier font) {
        return style.withFont(font == null ? null : new FontDescription.Resource(font));
    }

    public static int mouseButton(int glfwButton) {
        return switch (glfwButton) {
            case 0 -> SDLMouse.SDL_BUTTON_LEFT;
            case 1 -> SDLMouse.SDL_BUTTON_RIGHT;
            case 2 -> SDLMouse.SDL_BUTTON_MIDDLE;
            default -> glfwButton + 1;
        };
    }

    public static int legacyMouse(MouseButtonEvent event) {
        return switch (event.button()) {
            case SDLMouse.SDL_BUTTON_LEFT -> 0;
            case SDLMouse.SDL_BUTTON_RIGHT -> 1;
            case SDLMouse.SDL_BUTTON_MIDDLE -> 2;
            default -> event.button() - 1;
        };
    }

    public static int mouseState(long window, int glfwButton) {
        int mask = 1 << (mouseButton(glfwButton) - 1);
        return (SDLMouse.SDL_GetMouseState((FloatBuffer) null, null) & mask) == 0 ? 0 : 1;
    }

    public static MouseButtonEvent mouseEvent(double x, double y, int button) {
        return new MouseButtonEvent(x, y, new MouseButtonInfo(mouseButton(button), 0));
    }

    public static CharacterEvent characterEvent(char value, int modifiers) { return new CharacterEvent(value); }

    public static int legacyKey(KeyEvent event) {
        int keycode = event.keycode();
        if (keycode >= 'a' && keycode <= 'z') {
            return Character.toUpperCase(keycode);
        }
        if (keycode >= 32 && keycode <= 126) {
            return keycode;
        }
        int scan = event.key();
        if (scan >= InputConstants.KEY_F1 && scan <= InputConstants.KEY_F12) {
            return scan - InputConstants.KEY_F1 + 290;
        }
        return switch (scan) {
            case InputConstants.KEY_ESCAPE -> 256;
            case InputConstants.KEY_RETURN -> 257;
            case InputConstants.KEY_TAB -> 258;
            case InputConstants.KEY_BACKSPACE -> 259;
            case InputConstants.KEY_INSERT -> 260;
            case InputConstants.KEY_DELETE -> 261;
            case InputConstants.KEY_RIGHT -> 262;
            case InputConstants.KEY_LEFT -> 263;
            case InputConstants.KEY_DOWN -> 264;
            case InputConstants.KEY_UP -> 265;
            case InputConstants.KEY_PAGEUP -> 266;
            case InputConstants.KEY_PAGEDOWN -> 267;
            case InputConstants.KEY_HOME -> 268;
            case InputConstants.KEY_END -> 269;
            case InputConstants.KEY_NUMPADENTER -> 335;
            case InputConstants.KEY_LSHIFT -> 340;
            case InputConstants.KEY_LCONTROL -> 341;
            case InputConstants.KEY_LALT -> 342;
            case InputConstants.KEY_LGUI -> 343;
            case InputConstants.KEY_RSHIFT -> 344;
            case InputConstants.KEY_RCONTROL -> 345;
            case InputConstants.KEY_RALT -> 346;
            case InputConstants.KEY_RGUI -> 347;
            default -> -1;
        };
    }

    public static int scancode(int key) {
        if (key >= 'A' && key <= 'Z') {
            return InputConstants.KEY_A + key - 'A';
        }
        if (key >= '1' && key <= '9') {
            return InputConstants.KEY_1 + key - '1';
        }
        if (key >= 290 && key <= 301) {
            return InputConstants.KEY_F1 + key - 290;
        }
        return switch (key) {
            case '0' -> InputConstants.KEY_0;
            case ' ' -> InputConstants.KEY_SPACE;
            case 256 -> InputConstants.KEY_ESCAPE;
            case 257 -> InputConstants.KEY_RETURN;
            case 258 -> InputConstants.KEY_TAB;
            case 259 -> InputConstants.KEY_BACKSPACE;
            case 260 -> InputConstants.KEY_INSERT;
            case 261 -> InputConstants.KEY_DELETE;
            case 262 -> InputConstants.KEY_RIGHT;
            case 263 -> InputConstants.KEY_LEFT;
            case 264 -> InputConstants.KEY_DOWN;
            case 265 -> InputConstants.KEY_UP;
            case 266 -> InputConstants.KEY_PAGEUP;
            case 267 -> InputConstants.KEY_PAGEDOWN;
            case 268 -> InputConstants.KEY_HOME;
            case 269 -> InputConstants.KEY_END;
            case 335 -> InputConstants.KEY_NUMPADENTER;
            case 340 -> InputConstants.KEY_LSHIFT;
            case 341 -> InputConstants.KEY_LCONTROL;
            case 342 -> InputConstants.KEY_LALT;
            case 343 -> InputConstants.KEY_LGUI;
            case 344 -> InputConstants.KEY_RSHIFT;
            case 345 -> InputConstants.KEY_RCONTROL;
            case 346 -> InputConstants.KEY_RALT;
            case 347 -> InputConstants.KEY_RGUI;
            default -> 0;
        };
    }

    public static boolean keyDown(Window window, int key) { return InputConstants.isKeyDown(scancode(key)); }

    public static KeyEvent keyEvent(int key, int unusedScan, int modifiers) {
        int sdl = (modifiers & 1) * 3 | (modifiers & 2) * 96 | (modifiers & 4) * 192 | (modifiers & 8) * 384;
        return new KeyEvent(scancode(key), Character.toLowerCase(key), sdl);
    }

    public static int legacyModifiers(KeyEvent event) {
        int mods = event.modifiers();
        return ((mods & 0x03) != 0 ? 1 : 0) | ((mods & 0xC0) != 0 ? 2 : 0)
                | ((mods & 0x300) != 0 ? 4 : 0) | ((mods & 0xC00) != 0 ? 8 : 0);
    }

    public static KeyMapping keyMapping(String name, InputConstants.Type type, int key, KeyMapping.Category category) {
        int bound = type == InputConstants.Type.MOUSE ? mouseButton(key) : scancode(key);
        return new KeyMapping(name, type, bound, category);
    }

    public static KeyMapping keyMapping(String name, int key, KeyMapping.Category category) {
        return keyMapping(name, InputConstants.Type.KEYBOARD, key, category);
    }

    public static KeyMapping keyMapping(String name, InputConstants.Type type, int key, String legacyCategory) {
        String path = legacyCategory.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
        KeyMapping.Category category = LEGACY_CATEGORIES.computeIfAbsent(path, id ->
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath("legacycontrols", id)));
        return keyMapping(name, type, key, category);
    }
}
