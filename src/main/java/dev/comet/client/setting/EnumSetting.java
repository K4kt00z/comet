package dev.comet.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;

public class EnumSetting<E extends Enum<E>> extends Setting<E> {
    private final E[] constants;

    public EnumSetting(String name, String description, E defaultValue) {
        super(name, description, defaultValue);
        this.constants = defaultValue.getDeclaringClass().getEnumConstants();
    }

    public E[] getConstants() { return constants; }

    public boolean is(E e) { return value == e; }

    public void cycle(boolean forward) {
        int i = value.ordinal() + (forward ? 1 : -1);
        if (i >= constants.length) i = 0;
        if (i < 0) i = constants.length - 1;
        set(constants[i]);
    }

    @Override
    public boolean parse(String input) {
        for (E c : constants) {
            if (c.name().equalsIgnoreCase(input)) {
                set(c);
                return true;
            }
        }
        return false;
    }

    @Override public String displayValue() { return prettify(value.name()); }

    public static String prettify(String name) {
        String lower = name.toLowerCase().replace('_', ' ');
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    @Override public JsonElement toJson() { return new JsonPrimitive(value.name()); }
    @Override public void fromJson(JsonElement e) { if (e.isJsonPrimitive()) parse(e.getAsString()); }
}
