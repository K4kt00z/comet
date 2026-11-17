package dev.comet.client.mixin;

import dev.comet.client.module.modules.misc.NameSpoof;
import net.minecraft.util.StringDecomposer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Name Spoof: every string drawn or measured by the font passes through these methods. */
@Mixin(StringDecomposer.class)
public abstract class StringDecomposerMixin {
    @ModifyVariable(method = {
            "iterate(Ljava/lang/String;Lnet/minecraft/network/chat/Style;Lnet/minecraft/util/FormattedCharSink;)Z",
            "iterateBackwards(Ljava/lang/String;Lnet/minecraft/network/chat/Style;Lnet/minecraft/util/FormattedCharSink;)Z",
            "iterateFormatted(Ljava/lang/String;ILnet/minecraft/network/chat/Style;Lnet/minecraft/network/chat/Style;Lnet/minecraft/util/FormattedCharSink;)Z"
    }, at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static String comet$nameSpoof(String text) {
        NameSpoof spoof = NameSpoof.INSTANCE;
        return spoof != null && spoof.isEnabled() ? spoof.apply(text) : text;
    }
}
