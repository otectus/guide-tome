package com.otectus.guidetome.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.util.Mth;

/**
 * A {@link Button} that draws from the tome's own sprite sheet instead of vanilla's button sprites.
 */
public class TomeButton extends Button {

    public TomeButton(Button.Builder builder) {
        super(builder);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int u = !this.active
                ? TomeSprites.BTN_DISABLED_U
                : (isHoveredOrFocused() ? TomeSprites.BTN_HOVER_U : TomeSprites.BTN_NORMAL_U);
        graphics.setColor(1.0F, 1.0F, 1.0F, this.alpha);
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        TomeSprites.button(graphics, getX(), getY(), getWidth(), getHeight(), u);
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);

        this.renderString(graphics, Minecraft.getInstance().font,
                getFGColor() | Mth.ceil(this.alpha * 255.0F) << 24);
    }
}
