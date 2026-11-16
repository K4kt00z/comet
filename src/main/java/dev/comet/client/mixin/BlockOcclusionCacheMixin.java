package dev.comet.client.mixin;

import dev.comet.client.module.modules.render.XRay;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * XRay support for Sodium and Embeddium. Both replace vanilla chunk meshing, so
 * {@link BlockMixin} never runs; they decide face culling here instead. The
 * targets are optional: this mixin is skipped when neither mod is installed.
 */
@Pseudo
@Mixin(targets = {
        "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockOcclusionCache",
        "org.embeddedt.embeddium.impl.render.chunk.compile.pipeline.BlockOcclusionCache"
}, remap = false)
public abstract class BlockOcclusionCacheMixin {
    @Inject(method = "shouldDrawSide", at = @At("HEAD"), cancellable = true, require = 0)
    private void comet$xray(BlockState state, BlockGetter level, BlockPos pos, Direction face, CallbackInfoReturnable<Boolean> cir) {
        XRay xray = XRay.INSTANCE;
        if (xray != null && xray.isEnabled()) cir.setReturnValue(xray.isVisible(state.getBlock()));
    }
}
