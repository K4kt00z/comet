package dev.comet.client.module.modules.player;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.NumberSetting;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Raises the interaction range attributes. Vanilla servers accept up to one block
 * more than their own copy of the attribute, so values above 1 only work on servers
 * that don't check reach (or in singleplayer, where the client is the server).
 */
public class Reach extends Module {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("comet", "reach");

    private final NumberSetting blocks = number("Blocks", "Extra block reach. Vanilla servers allow up to 1.", 1, 0, 5, 0.1);
    private final NumberSetting entities = number("Entities", "Extra entity reach. Vanilla servers allow up to 1.", 1, 0, 5, 0.1);

    public Reach() { super("Reach", "Lets you reach blocks and entities from further away.", Category.PLAYER); }

    @Override
    protected void onDisable() {
        if (mc.player == null) return;
        remove(Attributes.BLOCK_INTERACTION_RANGE);
        remove(Attributes.ENTITY_INTERACTION_RANGE);
    }

    // Server attribute updates clear client-side modifiers, so re-apply every tick.
    @Override
    public void onTick() {
        apply(Attributes.BLOCK_INTERACTION_RANGE, blocks.get());
        apply(Attributes.ENTITY_INTERACTION_RANGE, entities.get());
    }

    private void apply(Holder<Attribute> attribute, double amount) {
        var instance = mc.player.getAttribute(attribute);
        if (instance == null) return;
        var existing = instance.getModifier(ID);
        if (existing != null && existing.amount() == amount) return;
        instance.removeModifier(ID);
        if (amount > 0) instance.addTransientModifier(new AttributeModifier(ID, amount, AttributeModifier.Operation.ADD_VALUE));
    }

    private void remove(Holder<Attribute> attribute) {
        var instance = mc.player.getAttribute(attribute);
        if (instance != null) instance.removeModifier(ID);
    }

    @Override public String getInfo() { return blocks.displayValue() + " " + entities.displayValue(); }
}
