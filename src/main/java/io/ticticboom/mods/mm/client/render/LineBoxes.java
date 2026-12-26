package io.ticticboom.mods.mm.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ARGB;
import net.minecraft.world.phys.AABB;

public final class LineBoxes {

    private LineBoxes() {
    }

    public static float width() {
        return Minecraft.getInstance().getWindow().getAppropriateLineWidth();
    }

    public static void draw(PoseStack poseStack, VertexConsumer lines, AABB box, float r, float g, float b, float a) {
        PoseStack.Pose pose = poseStack.last();
        int color = ARGB.colorFromFloat(a, r, g, b);
        float width = width();
        float x0 = (float) box.minX, y0 = (float) box.minY, z0 = (float) box.minZ;
        float x1 = (float) box.maxX, y1 = (float) box.maxY, z1 = (float) box.maxZ;
        for (int i = 0; i < 4; i++) {
            boolean first = (i & 1) == 0;
            boolean second = (i & 2) == 0;
            float ya = first ? y0 : y1, zb = second ? z0 : z1;
            float xa = first ? x0 : x1, yb = second ? y0 : y1;
            edge(lines, pose, x0, ya, zb, x1, ya, zb, 1, 0, 0, color, width);
            edge(lines, pose, xa, y0, zb, xa, y1, zb, 0, 1, 0, color, width);
            edge(lines, pose, xa, yb, z0, xa, yb, z1, 0, 0, 1, color, width);
        }
    }

    private static void edge(VertexConsumer lines, PoseStack.Pose pose, float x0, float y0, float z0, float x1, float y1, float z1,
                             float nx, float ny, float nz, int color, float width) {
        lines.addVertex(pose, x0, y0, z0).setColor(color).setNormal(pose, nx, ny, nz).setLineWidth(width);
        lines.addVertex(pose, x1, y1, z1).setColor(color).setNormal(pose, nx, ny, nz).setLineWidth(width);
    }
}
