package dev.comet.client.mixin;

import net.minecraft.network.protocol.game.ClientboundExplodePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ClientboundExplodePacket.class)
public interface ClientboundExplodePacketAccessor {
    @Mutable @Accessor("knockbackX") void comet$setKnockbackX(float v);
    @Mutable @Accessor("knockbackY") void comet$setKnockbackY(float v);
    @Mutable @Accessor("knockbackZ") void comet$setKnockbackZ(float v);
}
