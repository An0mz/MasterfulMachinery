package io.ticticboom.mods.mm.client.gui;

import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import io.ticticboom.mods.mm.client.gui.util.GuiPos;
import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarrationElementOutput;

import java.util.ArrayList;
import java.util.List;

public abstract class AbstractWidget implements IWidget {

    @Getter
    @Setter
    protected GuiPos position;
    protected boolean focused = false;
    protected Minecraft mc = Minecraft.getInstance();
    protected List<IWidget> children = new ArrayList<>();

    protected <T extends IWidget> T addWidget(T widget) {
        children.add(widget);
        return widget;
    }

    public AbstractWidget(GuiPos pos) {
        this.position = pos;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor guiGraphics, int mouseX, int mouseY, float partialTicks) {
        for (IWidget child : children) {
            child.extractRenderState(guiGraphics, mouseX, mouseY, partialTicks);
        }
    }

    @Override
    public void setFocused(boolean pFocused) {
        focused = pFocused;
    }

    @Override
    public boolean isFocused() {
        return focused;
    }

    @Override
    public NarrationPriority narrationPriority() {
        return NarrationPriority.NONE;
    }

    @Override
    public void updateNarration(NarrationElementOutput pNarrationElementOutput) {
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (IWidget child : children) {
            child.mouseClicked(event, doubleClick);
        }
        return false;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        for (IWidget child : children) {
            child.mouseReleased(event);
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double pDragX, double pDragY) {
        for (IWidget child : children) {
            child.mouseDragged(event, pDragX, pDragY);
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double pMouseX, double pMouseY, double pScrollX, double pScrollY) {
        for (IWidget child : children) {
            child.mouseScrolled(pMouseX, pMouseY, pScrollX, pScrollY);
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        for (IWidget child : children) {
            child.keyPressed(event);
        }
        return false;
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        for (IWidget child : children) {
            child.keyReleased(event);
        }
        return false;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        for (IWidget child : children) {
            child.charTyped(event);
        }
        return false;
    }

    protected boolean mouseOver(double pMouseX, double pMouseY) {
        return this.position.contains((int)pMouseX, (int)pMouseY);
    }


    @Override
    @Deprecated(since = "Not enabled for use", forRemoval = true)
    public void mouseMoved(double pMouseX, double pMouseY) {
        IWidget.super.mouseMoved(pMouseX, pMouseY);
    }

    @Override
    public boolean isMouseOver(double pMouseX, double pMouseY) {
        return IWidget.super.isMouseOver(pMouseX, pMouseY);
    }
}