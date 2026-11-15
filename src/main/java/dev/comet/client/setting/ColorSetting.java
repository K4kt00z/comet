package dev.comet.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

/** ARGB colour stored as an int. */
public class ColorSetting extends Setting<Integer> {
    public ColorSetting(String name, String description, int argb) {
        super(name, description, argb);
    }

    public int red() { return (value >> 16) & 0xFF; }
    public int green() { return (value >> 8) & 0xFF; }
    public int blue() { return value & 0xFF; }
    public int alpha() { return (value >>> 24) & 0xFF; }

    public float r() { return red() / 255f; }
    public float g() { return green() / 255f; }
    public float b() { return blue() / 255f; }
    public float a() { return alpha() / 255f; }

    public void setChannel(int channel, int v) {
        v = Math.max(0, Math.min(255, v));
        int shift = switch (channel) { case 0 -> 16; case 1 -> 8; case 2 -> 0; default -> 24; };
        set((value & ~(0xFF << shift)) | (v << shift));
    }

    public int getChannel(int channel) {
        return switch (channel) { case 0 -> red(); case 1 -> green(); case 2 -> blue(); default -> alpha(); };
    }

    @Override
    public boolean parse(String input) {
        String s = input.startsWith("#") ? input.substring(1) : input;
        try {
            long parsed = Long.parseLong(s, 16);
            if (s.length() <= 6) parsed |= 0xFF000000L;
            set((int) parsed);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    @Override public String displayValue() { return String.format("#%08X", value); }
    @Override public JsonElement toJson() { return new JsonPrimitive(displayValue()); }
    @Override public void fromJson(JsonElement e) { if (e.isJsonPrimitive()) parse(e.getAsString()); }
}
