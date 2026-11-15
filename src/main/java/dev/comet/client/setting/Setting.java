package dev.comet.client.setting;

import com.google.gson.JsonElement;

import java.util.function.BooleanSupplier;

/**
 * A configurable value belonging to a module.
 */
public abstract class Setting<T> {
    private final String name;
    private final String description;
    private final T defaultValue;
    protected T value;
    private BooleanSupplier visibility = () -> true;

    protected Setting(String name, String description, T defaultValue) {
        this.name = name;
        this.description = description;
        this.defaultValue = defaultValue;
        this.value = defaultValue;
    }

    public String getName() { return name; }
    public String getDescription() { return description; }
    public T get() { return value; }
    public T getDefault() { return defaultValue; }

    public void set(T value) { this.value = value; }
    public void reset() { set(defaultValue); }

    /** Only show this setting in the GUI while the supplier returns true. */
    @SuppressWarnings("unchecked")
    public <S extends Setting<T>> S visibleWhen(BooleanSupplier supplier) {
        this.visibility = supplier;
        return (S) this;
    }

    public boolean isVisible() { return visibility.getAsBoolean(); }

    /** Parses a user supplied string (from commands). Returns false if the value is invalid. */
    public abstract boolean parse(String input);

    public abstract JsonElement toJson();
    public abstract void fromJson(JsonElement element);

    public String displayValue() { return String.valueOf(value); }
}
