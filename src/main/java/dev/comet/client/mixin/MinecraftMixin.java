package dev.comet.client.mixin;

import dev.comet.client.CometClient;
import dev.comet.client.module.modules.render.ESP;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void comet$glow(Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (CometClient.get() == null || !CometClient.get().isLoaded()) return;
        ESP esp = CometClient.get().modules().get(ESP.class);
        if (esp != null && esp.shouldGlow(entity)) cir.setReturnValue(true);
    }
}
