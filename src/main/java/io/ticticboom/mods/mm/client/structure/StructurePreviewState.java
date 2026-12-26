package io.ticticboom.mods.mm.client.structure;

import io.ticticboom.mods.mm.client.gui.util.GuiPos;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

public record StructurePreviewState(GuiStructureRenderer renderer, Matrix4f projection, Matrix4f view, Matrix4f model,
                                    int x0, int y0, int x1, int y1, @Nullable ScreenRectangle scissorArea,
                                    @Nullable ScreenRectangle bounds) implements PictureInPictureRenderState {

    public static StructurePreviewState of(GuiStructureRenderer renderer, Matrix4f projection, Matrix4f view, Matrix4f model,
                                           GuiPos area, @Nullable ScreenRectangle scissor) {
        int x1 = area.x() + area.w();
        int y1 = area.y() + area.h();
        return new StructurePreviewState(renderer, projection, view, model, area.x(), area.y(), x1, y1, scissor,
                PictureInPictureRenderState.getBounds(area.x(), area.y(), x1, y1, scissor));
    }

    @Override
    public float scale() {
        return 1;
    }
}
