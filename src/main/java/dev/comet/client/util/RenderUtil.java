package dev.comet.client.util;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Immediate-mode world rendering helpers. Call {@link #begin} with the level stage
 * pose stack, queue shapes, then {@link #end}. Shapes are drawn through walls.
 */
public final class RenderUtil {
    private RenderUtil() {}

    private static BufferBuilder lines;
    private static BufferBuilder quads;
    private static Matrix4f matrix;
    private static Vec3 cam;

    public static void begin(PoseStack poseStack) {
        cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        matrix = new Matrix4f(poseStack.last().pose());
        lines = Tesselator.getInstance().begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
    }

    private static void line(float x1, float y1, float z1, float x2, float y2, float z2, int c) {
        float a = ((c >>> 24) & 0xFF) / 255f, r = ((c >> 16) & 0xFF) / 255f, g = ((c >> 8) & 0xFF) / 255f, b = (c & 0xFF) / 255f;
        lines.addVertex(matrix, x1, y1, z1).setColor(r, g, b, a);
        lines.addVertex(matrix, x2, y2, z2).setColor(r, g, b, a);
    }

    public static void line(Vec3 from, Vec3 to, int color) {
        line((float) (from.x - cam.x), (float) (from.y - cam.y), (float) (from.z - cam.z),
                (float) (to.x - cam.x), (float) (to.y - cam.y), (float) (to.z - cam.z), color);
    }

    public static void boxOutline(AABB box, int c) {
        float x1 = (float) (box.minX - cam.x), y1 = (float) (box.minY - cam.y), z1 = (float) (box.minZ - cam.z);
        float x2 = (float) (box.maxX - cam.x), y2 = (float) (box.maxY - cam.y), z2 = (float) (box.maxZ - cam.z);
        // bottom
        line(x1, y1, z1, x2, y1, z1, c); line(x2, y1, z1, x2, y1, z2, c);
        line(x2, y1, z2, x1, y1, z2, c); line(x1, y1, z2, x1, y1, z1, c);
        // top
        line(x1, y2, z1, x2, y2, z1, c); line(x2, y2, z1, x2, y2, z2, c);
        line(x2, y2, z2, x1, y2, z2, c); line(x1, y2, z2, x1, y2, z1, c);
        // verticals
        line(x1, y1, z1, x1, y2, z1, c); line(x2, y1, z1, x2, y2, z1, c);
        line(x2, y1, z2, x2, y2, z2, c); line(x1, y1, z2, x1, y2, z2, c);
    }

    public static void boxFilled(AABB box, int c) {
        if (quads == null) return; // must be inside beginFilled()/endFilled()
        float x1 = (float) (box.minX - cam.x), y1 = (float) (box.minY - cam.y), z1 = (float) (box.minZ - cam.z);
        float x2 = (float) (box.maxX - cam.x), y2 = (float) (box.maxY - cam.y), z2 = (float) (box.maxZ - cam.z);
        float a = ((c >>> 24) & 0xFF) / 255f, r = ((c >> 16) & 0xFF) / 255f, g = ((c >> 8) & 0xFF) / 255f, b = (c & 0xFF) / 255f;
        float[][] faces = {
                {x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2},
                {x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1},
                {x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1},
                {x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2},
                {x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1},
                {x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2},
        };
        for (float[] f : faces) {
            for (int i = 0; i < 12; i += 3) quads.addVertex(matrix, f[i], f[i + 1], f[i + 2]).setColor(r, g, b, a);
        }
    }

    public static void end() {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.lineWidth(1.5f);

        MeshData lineMesh = lines.build();
        if (lineMesh != null) BufferUploader.drawWithShader(lineMesh);
        lines = null;

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    /** Filled boxes need their own Tesselator pass, so they are queued and flushed separately. */
    public static void beginFilled(PoseStack poseStack) {
        cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        matrix = new Matrix4f(poseStack.last().pose());
        quads = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    }

    public static void endFilled() {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        MeshData mesh = quads.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        quads = null;
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    /** Smooth rainbow colour for HUD effects. */
    public static int rainbow(long offsetMs, float saturation) {
        float hue = ((System.currentTimeMillis() + offsetMs) % 4000L) / 4000f;
        return 0xFF000000 | java.awt.Color.HSBtoRGB(hue, saturation, 1f);
    }
}
