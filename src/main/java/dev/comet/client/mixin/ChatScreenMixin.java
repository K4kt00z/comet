package dev.comet.client.mixin;

import dev.comet.client.CometClient;
import dev.comet.client.command.CommandManager;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/** Tab completion for Comet commands in the chat box. */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {
    @Shadow protected EditBox input;

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void comet$tabComplete(int keyCode, int scanCode, int modifiers, CallbackInfoReturnable<Boolean> cir) {
        if (keyCode != GLFW.GLFW_KEY_TAB) return;
        String text = input.getValue();
        String prefix = CommandManager.getPrefix();
        if (!text.startsWith(prefix)) return;

        String body = text.substring(prefix.length());
        List<String> options = CometClient.get().commands().complete(body);
        if (!options.isEmpty()) {
            int lastSpace = body.lastIndexOf(' ');
            String head = lastSpace < 0 ? "" : body.substring(0, lastSpace + 1);
            String current = body.substring(lastSpace + 1);
            // Cycle through options if the current word already matches one exactly.
            int idx = options.indexOf(current);
            String next = options.get(idx < 0 ? 0 : (idx + 1) % options.size());
            input.setValue(prefix + head + next);
        }
        cir.setReturnValue(true);
    }
}
