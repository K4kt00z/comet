package dev.comet.client.mixin;

import dev.comet.client.event.PacketEvent;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Connection.class)
public abstract class ConnectionMixin {
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketSendListener;Z)V", at = @At("HEAD"), cancellable = true)
    private void comet$onSend(Packet<?> packet, @Nullable PacketSendListener listener, boolean flush, CallbackInfo ci) {
        if (NeoForge.EVENT_BUS.post(new PacketEvent.Send(packet)).isCanceled()) ci.cancel();
    }

    @Inject(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true)
    private void comet$onReceive(ChannelHandlerContext ctx, Packet<?> packet, CallbackInfo ci) {
        if (NeoForge.EVENT_BUS.post(new PacketEvent.Receive(packet)).isCanceled()) ci.cancel();
    }
}
