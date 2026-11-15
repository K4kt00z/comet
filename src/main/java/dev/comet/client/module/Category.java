package dev.comet.client.module;

public enum Category {
    COMBAT("Combat", 0xFFE0524A),
    MOVEMENT("Movement", 0xFF4AA3E0),
    PLAYER("Player", 0xFF6FD26F),
    RENDER("Render", 0xFFE0C04A),
    WORLD("World", 0xFFB06FE0),
    MISC("Misc", 0xFFA0A0A0);

    public final String displayName;
    public final int color;

    Category(String displayName, int color) {
        this.displayName = displayName;
        this.color = color;
    }
}
