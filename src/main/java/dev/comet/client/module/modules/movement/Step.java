package dev.comet.client.module.modules.movement;

import dev.comet.client.module.Category;
import dev.comet.client.module.Module;
import dev.comet.client.setting.NumberSetting;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

public class Step extends Module {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath("comet", "step");
    private final NumberSetting height = number("Height", "Maximum step height in blocks.", 1.0, 0.6, 5, 0.5);

    public Step() { super("Step", "Lets you walk up full blocks instantly.", Category.MOVEMENT); }

    @Override
    public void onTick() {
        var attr = mc.player.getAttribute(Attributes.STEP_HEIGHT);
        if (attr == null) return;
        double extra = height.get() - 0.6;
        var existing = attr.getModifier(ID);
        if (existing == null || existing.amount() != extra) {
            attr.removeModifier(ID);
            attr.addTransientModifier(new AttributeModifier(ID, extra, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    @Override
    protected void onDisable() {
        if (mc.player == null) return;
        var attr = mc.player.getAttribute(Attributes.STEP_HEIGHT);
        if (attr != null) attr.removeModifier(ID);
    }
}
