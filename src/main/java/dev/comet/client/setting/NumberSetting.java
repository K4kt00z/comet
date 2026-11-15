package dev.comet.client.setting;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import net.minecraft.util.Mth;

public class NumberSetting extends Setting<Double> {
    private final double min, max, step;

    public NumberSetting(String name, String description, double defaultValue, double min, double max, double step) {
        super(name, description, defaultValue);
        this.min = min;
        this.max = max;
        this.step = step;
    }

    public double getMin() { return min; }
    public double getMax() { return max; }
    public double getStep() { return step; }

    public int getInt() { return (int) Math.round(value); }
    public float getFloat() { return value.floatValue(); }

    @Override
    public void set(Double v) {
        double clamped = Mth.clamp(v, min, max);
        if (step > 0) clamped = Math.round(clamped / step) * step;
        // avoid 0.30000000000000004 style values
        super.set(Math.round(clamped * 10000.0) / 10000.0);
    }

    @Override
    public boolean parse(String input) {
        try {
            set(Double.parseDouble(input));
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    @Override
    public String displayValue() {
        if (step >= 1) return String.valueOf(getInt());
        return String.format("%.2f", value);
    }

    @Override public JsonElement toJson() { return new JsonPrimitive(value); }
    @Override public void fromJson(JsonElement e) { if (e.isJsonPrimitive()) set(e.getAsDouble()); }
}
