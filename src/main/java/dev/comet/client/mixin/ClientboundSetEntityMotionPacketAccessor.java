package dev.comet.client.mixin;

import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientboundSetEntityMotionPacket.class)
public interface ClientboundSetEntityMotionPacketAccessor {
    @Mutable @Accessor("xa") void comet$setXa(int v);
    @Mutable @Accessor("ya") void comet$setYa(int v);
    @Mutable @Accessor("za") void comet$setZa(int v);
}
