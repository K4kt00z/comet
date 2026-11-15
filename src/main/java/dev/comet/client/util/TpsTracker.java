package dev.comet.client.util;

import dev.comet.client.event.PacketEvent;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.neoforged.bus.api.SubscribeEvent;

/** Estimates server TPS from the interval between world time updates (sent every 20 ticks). */
public class TpsTracker {
    private static final float[] samples = new float[10];
    private static int index;
    private static int count;
    private static long last = -1;

    @SubscribeEvent
    public void onPacket(PacketEvent.Receive event) {
        if (!(event.getPacket() instanceof ClientboundSetTimePacket)) return;
        long now = System.currentTimeMillis();
        if (last != -1) {
            float seconds = (now - last) / 1000f;
            synchronized (samples) {
                samples[index] = Math.min(20f, 20f / Math.max(seconds, 0.05f));
                index = (index + 1) % samples.length;
                count = Math.min(count + 1, samples.length);
            }
        }
        last = now;
    }

    public static float get() {
        synchronized (samples) {
            if (count == 0) return 20f;
            float sum = 0;
            for (int i = 0; i < count; i++) sum += samples[i];
            return sum / count;
        }
    }

    public static void reset() {
        synchronized (samples) { count = 0; index = 0; last = -1; }
    }
}
