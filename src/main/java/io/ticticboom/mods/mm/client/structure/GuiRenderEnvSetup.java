package io.ticticboom.mods.mm.client.structure;

import io.ticticboom.mods.mm.client.gui.util.GuiPos;
import lombok.Getter;
import lombok.Setter;
import org.joml.Matrix4f;

@Getter
public class GuiRenderEnvSetup {
    private static final float FOV = (float) Math.toRadians(85);
    private static final float FIT_MARGIN = 1.1f;
    private static final float NEAR = 0.05f;
    private static final float FAR = 10000f;

    @Setter
    private GuiPos viewportPos;

    public Matrix4f orbitView(float xRot, float yRot, float radius, Matrix4f viewMatrix) {
        float distance = FIT_MARGIN * radius / (float) Math.sin(FOV / 2);
        return new Matrix4f().translate(0, 0, -distance).mul(viewMatrix)
                .rotateXYZ((float) Math.toRadians(xRot), (float) Math.toRadians(yRot), 0);
    }

    public Matrix4f projection(boolean zeroToOne) {
        return new Matrix4f().setPerspective(FOV, (float) viewportPos.w() / viewportPos.h(), NEAR, FAR, zeroToOne);
    }
}
