package com.nef.notenoughfakepixel.platform;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.input.KeyEvent;
import port263.Compat;
import static com.mojang.blaze3d.platform.InputConstants.*;

/** NEF stores GLFW-style key numbers in existing config files. Minecraft 26.3 uses SDL scancodes. */
public final class NefInput {
    private NefInput() {}

    private static final int[] SCAN = new int[349];
    private static final int[] LEGACY = new int[512];
    static {
        java.util.Arrays.fill(LEGACY, -1);
        for (int i = 0; i < SCAN.length; i++) {
            SCAN[i] = Compat.scancode(i);
        }
        SCAN[39] = KEY_APOSTROPHE;
        SCAN[44] = KEY_COMMA;
        SCAN[45] = KEY_MINUS;
        SCAN[46] = KEY_PERIOD;
        SCAN[47] = KEY_SLASH;
        SCAN[59] = KEY_SEMICOLON;
        SCAN[61] = KEY_EQUALS;
        SCAN[91] = KEY_LBRACKET;
        SCAN[92] = KEY_BACKSLASH;
        SCAN[93] = KEY_RBRACKET;
        SCAN[96] = KEY_GRAVE;
        SCAN[280] = KEY_CAPSLOCK;
        SCAN[281] = KEY_SCROLLLOCK;
        SCAN[282] = KEY_NUMLOCK;
        SCAN[283] = KEY_PRINTSCREEN;
        SCAN[284] = KEY_PAUSE;
        for (int i = 0; i < 12; i++) SCAN[302 + i] = KEY_F13 + i;
        SCAN[320] = KEY_NUMPAD0;
        for (int i = 0; i < 9; i++) SCAN[321 + i] = KEY_NUMPAD1 + i;
        SCAN[330] = org.lwjgl.sdl.SDLScancode.SDL_SCANCODE_KP_PERIOD;
        SCAN[331] = org.lwjgl.sdl.SDLScancode.SDL_SCANCODE_KP_DIVIDE;
        SCAN[332] = KEY_MULTIPLY;
        SCAN[333] = org.lwjgl.sdl.SDLScancode.SDL_SCANCODE_KP_MINUS;
        SCAN[334] = KEY_ADD;
        SCAN[336] = KEY_NUMPADEQUALS;
        SCAN[348] = org.lwjgl.sdl.SDLScancode.SDL_SCANCODE_APPLICATION;
        for (int i = 0; i < SCAN.length; i++) if (SCAN[i] > 0) LEGACY[SCAN[i]] = i;
    }

    public static int key(KeyEvent event) {
        int sc = event.key();
        if (sc > 0 && sc < LEGACY.length && LEGACY[sc] >= 0) return LEGACY[sc];
        return Compat.legacyKey(event);
    }

    private static int scan(int key) {
        return key >= 0 && key < SCAN.length ? SCAN[key] : 0;
    }

    public static boolean held(Window window, int key) {
        int sc = scan(key);
        return sc != 0 && InputConstants.isKeyDown(sc);
    }

    public static KeyEvent event(int key, int originalScan, int mods) {
        int sc = scan(key);
        int code = key >= 32 && key <= 126 ? Character.toLowerCase(key) : 0;
        return new KeyEvent(sc == 0 ? originalScan : sc, code, Compat.keyEvent(key, originalScan, mods).modifiers());
    }

    public static InputConstants.Key binding(InputConstants.Type type, int key) {
        return type.getOrCreate(type == Type.MOUSE ? Compat.mouseButton(key) : scan(key));
    }

    public static int value(InputConstants.Key key) {
        if (key == UNKNOWN) return -1;
        int code = key.getValue();
        if (key.getType() == Type.MOUSE) return switch (code) {
            case MOUSE_BUTTON_LEFT -> 0;
            case MOUSE_BUTTON_RIGHT -> 1;
            case MOUSE_BUTTON_MIDDLE -> 2;
            default -> code - 1;
        };
        return code >= 0 && code < LEGACY.length ? LEGACY[code] : -1;
    }
}
