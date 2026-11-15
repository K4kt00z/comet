package dev.comet.client.util;

import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

import java.util.Locale;

public final class KeyUtil {
    private KeyUtil() {}

    public static String name(int key) {
        if (key < 0 || key == GLFW.GLFW_KEY_UNKNOWN) return "None";
        String n = InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString();
        return n.isEmpty() ? "Key " + key : n;
    }

    /** Resolves names such as "R", "rshift", "f6" or "key.keyboard.right.shift". */
    public static int parse(String input) {
        String s = input.toLowerCase(Locale.ROOT);
        if (s.equals("none") || s.equals("unbind")) return -1;
        try {
            return InputConstants.getKey(s.startsWith("key.") ? s : "key.keyboard." + alias(s)).getValue();
        } catch (IllegalArgumentException e) {
            return GLFW.GLFW_KEY_UNKNOWN;
        }
    }

    private static String alias(String s) {
        return switch (s) {
            case "rshift" -> "right.shift";
            case "lshift" -> "left.shift";
            case "rctrl", "rcontrol" -> "right.control";
            case "lctrl", "lcontrol" -> "left.control";
            case "ralt" -> "right.alt";
            case "lalt" -> "left.alt";
            case "del" -> "delete";
            case "ins" -> "insert";
            default -> s;
        };
    }
}
