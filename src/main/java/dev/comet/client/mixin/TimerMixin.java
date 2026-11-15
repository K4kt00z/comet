package dev.comet.client.mixin;

import dev.comet.client.module.modules.world.Timer;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DeltaTracker.Timer.class)
public abstract class TimerMixin {
    @Shadow private float deltaTicks;

    @Inject(method = "advanceGameTime", at = @At(value = "FIELD", target = "Lnet/minecraft/client/DeltaTracker$Timer;lastMs:J", opcode = org.objectweb.asm.Opcodes.PUTFIELD))
    private void comet$timer(long time, CallbackInfoReturnable<Integer> cir) {
        if (Timer.INSTANCE != null && Timer.INSTANCE.isEnabled()) deltaTicks *= Timer.INSTANCE.getMultiplier();
    }
}
