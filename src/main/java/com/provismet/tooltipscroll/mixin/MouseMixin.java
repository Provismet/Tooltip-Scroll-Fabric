package com.provismet.tooltipscroll.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import com.provismet.tooltipscroll.Options;
import com.provismet.tooltipscroll.ScrollTracker;
import com.provismet.tooltipscroll.TooltipScrollClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.lwjgl.glfw.GLFW;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MouseHandler.class)
public class MouseMixin {
    @ModifyExpressionValue(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseScrolled(DDDD)Z"))
    private boolean trackWheel (boolean consumed, @Local(argsOnly = true, ordinal = 0) double horizontal, @Local(argsOnly = true, ordinal = 1) double vertical) {
        if (!consumed) moveTooltip(horizontal, vertical);
        return consumed;
    }

    @Unique
    private void moveTooltip (double horizontal, double vertical) {
        if (!Options.canScroll) return;

        Window mcWindow = Minecraft.getInstance().getWindow();
        int horizontalMove = ((KeyBindAccessor)TooltipScrollClient.horizontal).getKey().getValue();

        if ((horizontalMove != -1 && InputConstants.isKeyDown(mcWindow, horizontalMove)) || (Options.useLShift && InputConstants.isKeyDown(mcWindow, GLFW.GLFW_KEY_LEFT_SHIFT))) {
            scrollX(vertical);
        }
        else {
            scrollY(vertical);
        }

        // Implementation for side scroll-wheels
        if (horizontal > 0) ScrollTracker.scrollLeft();
        else if (horizontal < 0) ScrollTracker.scrollRight();
    }

    @Unique
    private void scrollX(double vertical) {
        if (Options.invertXScroll) {
            if (vertical > 0) ScrollTracker.scrollRight();
            else if (vertical < 0) ScrollTracker.scrollLeft();
        }
        else {
            if (vertical > 0) ScrollTracker.scrollLeft();
            else if (vertical < 0) ScrollTracker.scrollRight();
        }
    }

    @Unique
    private void scrollY(double vertical) {
        if (Options.invertYScroll) {
            if (vertical > 0) ScrollTracker.scrollDown();
            else if (vertical < 0) ScrollTracker.scrollUp();
        }
        else {
            if (vertical > 0) ScrollTracker.scrollUp();
            else if (vertical < 0) ScrollTracker.scrollDown();
        }
    }
}
