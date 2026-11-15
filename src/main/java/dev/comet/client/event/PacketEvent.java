package dev.comet.client.event;

import net.minecraft.network.protocol.Packet;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.ICancellableEvent;

/** Fired on the NeoForge event bus for every packet the client sends or receives. */
public abstract class PacketEvent extends Event implements ICancellableEvent {
    private Packet<?> packet;

    protected PacketEvent(Packet<?> packet) { this.packet = packet; }

    public Packet<?> getPacket() { return packet; }

    /** Fired before a packet is sent to the server. Cancelling prevents sending. */
    public static class Send extends PacketEvent {
        public Send(Packet<?> packet) { super(packet); }
    }

    /** Fired on the netty thread before a received packet is handled. Cancelling drops it. */
    public static class Receive extends PacketEvent {
        public Receive(Packet<?> packet) { super(packet); }
    }
}
