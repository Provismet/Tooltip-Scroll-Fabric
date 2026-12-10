package com.provismet.tooltipscroll;

import java.util.List;

import net.minecraft.client.gui.screens.inventory.tooltip.ClientTextTooltip;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.util.Mth;
import org.apache.commons.lang3.mutable.MutableDouble;
import com.mojang.blaze3d.platform.InputConstants;
import com.provismet.tooltipscroll.mixin.KeyBindAccessor;
import com.provismet.tooltipscroll.mixin.OrderedTextTooltipComponentAccessor;

public class ScrollTracker {
    private static final int UNKNOWN = InputConstants.UNKNOWN.getValue();
    private static final int TOP_MARGIN = 4;

    // render functions are called every frame, so the offset needs to be saved somewhere
    private static double currentXOffset = 0;
    private static double currentYOffset = 0;

    private static double trueXOffset = 0;
    private static double trueYOffset = 0;

    // Smoothed on-screen positions used by FIXED and VERTICALLY_CENTERED. The targets live in Options so that
    // they can be persisted to the config file.
    private static double currentFixedX = Options.DEFAULT_FIXED_X;
    private static double currentFixedY = Options.DEFAULT_FIXED_Y;
    private static double currentCenterX = Options.DEFAULT_CENTER_X;
    private static double currentCenterYOffset = Options.DEFAULT_CENTER_Y_OFFSET;

		// Start on top is skipped once the user has moved the tooltip themselves.
		private static boolean moved = false;
    
    // save the currently selected item, the scroll offset will reset if the user hovers over a different item
    private static List<ClientTooltipComponent> currentItem;

    private static long unlockTime = System.currentTimeMillis();
    private static final long RELOCK_AT = 100;

    // Dimensions of the most recently rendered tooltip, used to keep the configurable positions inside their bounds.
    private static int lastGuiWidth = 0;
    private static int lastGuiHeight = 0;
    private static int lastTooltipWidth = 0;
    private static int lastTooltipHeight = 0;

    public static int scrollSize = 10;
    public static int scrollSizeKeyboard = 5;
    public static double smoothnessModifier = 0.25;

    public static void update () {
        currentXOffset += (trueXOffset - currentXOffset) * smoothnessModifier;
        currentYOffset += (trueYOffset - currentYOffset) * smoothnessModifier;
        currentFixedX += (Options.fixedX - currentFixedX) * smoothnessModifier;
        currentFixedY += (Options.fixedY - currentFixedY) * smoothnessModifier;
        currentCenterX += (Options.centerX - currentCenterX) * smoothnessModifier;
        currentCenterYOffset += (Options.centerYOffset - currentCenterYOffset) * smoothnessModifier;

		int up = ((KeyBindAccessor)TooltipScrollClient.moveUp).getKey().getValue();
		int down = ((KeyBindAccessor)TooltipScrollClient.moveDown).getKey().getValue();
		int horizontal = ((KeyBindAccessor)TooltipScrollClient.horizontal).getKey().getValue();
		int reset = ((KeyBindAccessor)TooltipScrollClient.reset).getKey().getValue();

		if (Options.useWASD) {
			if (InputConstants.isKeyDown(InputConstants.KEY_W)) {
				ScrollTracker.scrollUp(scrollSizeKeyboard);
			}
			else if (InputConstants.isKeyDown(InputConstants.KEY_S)) {
				ScrollTracker.scrollDown(scrollSizeKeyboard);
			}

			if (InputConstants.isKeyDown(InputConstants.KEY_A)) {
				ScrollTracker.scrollLeft(scrollSizeKeyboard);
			}
			else if (InputConstants.isKeyDown(InputConstants.KEY_D)) {
				ScrollTracker.scrollRight(scrollSizeKeyboard);
			}
		}

		// Check for "unknown" codes first.
		// They don't cause Exceptions, but they do create a messy block of errors on the render thread when logging.
		if (up != UNKNOWN && InputConstants.isKeyDown(up)) {
			if ((horizontal != UNKNOWN && InputConstants.isKeyDown(horizontal)) || (Options.useLShift && InputConstants.isKeyDown(InputConstants.KEY_LSHIFT))) {
				ScrollTracker.scrollLeft(scrollSizeKeyboard);
			}
			else {
				ScrollTracker.scrollUp(scrollSizeKeyboard);
			}
		}
		else if (down != UNKNOWN && InputConstants.isKeyDown(down)) {
			if ((horizontal != UNKNOWN && InputConstants.isKeyDown(horizontal)) || (Options.useLShift && InputConstants.isKeyDown(InputConstants.KEY_LSHIFT))) {
				ScrollTracker.scrollRight(scrollSizeKeyboard);
			}
			else {
				ScrollTracker.scrollDown(scrollSizeKeyboard);
			}
		}
		else if (reset != UNKNOWN && InputConstants.isKeyDown(reset)) {
			ScrollTracker.reset();
		}
    }

    public static int getXOffset () {
        MutableDouble convenientInjectionPoint = new MutableDouble(currentXOffset); // Other mods can inject here and manipulate this object for compatibility.
        return Mth.floor(convenientInjectionPoint.doubleValue());
    }

    public static int getYOffset () {
        MutableDouble convenientInjectionPoint = new MutableDouble(currentYOffset); // Other mods can inject here and manipulate this object for compatibility.
        return Mth.floor(convenientInjectionPoint.doubleValue());
    }

    // Top-left position for FIXED mode, clamped so that at least a small part of the tooltip stays on screen.
    public static int getFixedX (int guiWidth, int tooltipWidth) {
        lastGuiWidth = guiWidth;
        lastTooltipWidth = tooltipWidth;
        return clampX(Mth.floor(currentFixedX), guiWidth, tooltipWidth);
    }

    public static int getFixedY (int guiHeight, int tooltipHeight) {
        lastGuiHeight = guiHeight;
        lastTooltipHeight = tooltipHeight;
        return clampY(Mth.floor(currentFixedY), guiHeight, tooltipHeight);
    }

    // Position for VERTICALLY_CENTERED mode. The tooltip is centred vertically and pinned to the top when it is too tall.
    public static int getCenteredX (int guiWidth, int tooltipWidth) {
        lastGuiWidth = guiWidth;
        lastTooltipWidth = tooltipWidth;
        return clampX(Mth.floor(currentCenterX), guiWidth, tooltipWidth);
    }

    public static int getCenteredY (int guiHeight, int tooltipHeight) {
        lastGuiHeight = guiHeight;
        lastTooltipHeight = tooltipHeight;
        int centered = centeredBase(guiHeight, tooltipHeight);
        return clampY(centered + Mth.floor(currentCenterYOffset), guiHeight, tooltipHeight);
    }

    private static int centeredBase (int guiHeight, int tooltipHeight) {
        return Math.max(TOP_MARGIN, (guiHeight - tooltipHeight) / 2);
    }

    // Keeps the stored targets inside the reachable range, so scrolling against an edge does not build up a dead zone.
    private static int boundedX (int x, int amount) {
        if (lastGuiWidth <= 0 || lastTooltipWidth <= 0) return x + amount;
        return clampX(x + amount, lastGuiWidth, lastTooltipWidth);
    }

    private static int boundedY (int y, int amount) {
        if (lastGuiHeight <= 0 || lastTooltipHeight <= 0) return y + amount;
        return clampY(y + amount, lastGuiHeight, lastTooltipHeight);
    }

    private static int clampX (int x, int guiWidth, int tooltipWidth) {
        int minimum = TOP_MARGIN - tooltipWidth;
        int maximum = Math.max(minimum, guiWidth - TOP_MARGIN);
        return Math.clamp(x, minimum, maximum);
    }

    private static int clampY (int y, int guiHeight, int tooltipHeight) {
        int minimum = TOP_MARGIN - tooltipHeight;
        int maximum = Math.max(minimum, guiHeight - TOP_MARGIN);
        return Math.clamp(y, minimum, maximum);
    }

		// Takes the y position that the tooltip would have without any offset from this mod.
		public static void alignToTop (int unmodifiedY) {
				if (!Options.startOnTop || moved) return;

				trueYOffset = Math.max(0, TOP_MARGIN - unmodifiedY);
				currentYOffset = trueYOffset; // Snapped instead of smoothed, it should already be aligned when it appears.
		}

    public static void scrollUp () {
        scrollUp(scrollSize);
    }

    public static void scrollUp (int amount) {
        if (isLocked()) return;
        if (Options.tooltipLocation == Options.TooltipLocation.VERTICALLY_CENTERED) {
            int base = centeredBase(lastGuiHeight, lastTooltipHeight);
            Options.centerYOffset = boundedY(base + Options.centerYOffset, -amount) - base;
        }
        else if (Options.tooltipLocation == Options.TooltipLocation.FIXED) Options.fixedY = boundedY(Options.fixedY, -amount);
        else trueYOffset -= amount;
        moved = true;
    }

    public static void scrollDown () {
        scrollDown(scrollSize);
    }

    public static void scrollDown (int amount) {
        if (isLocked()) return;
        if (Options.tooltipLocation == Options.TooltipLocation.VERTICALLY_CENTERED) {
            int base = centeredBase(lastGuiHeight, lastTooltipHeight);
            Options.centerYOffset = boundedY(base + Options.centerYOffset, amount) - base;
        }
        else if (Options.tooltipLocation == Options.TooltipLocation.FIXED) Options.fixedY = boundedY(Options.fixedY, amount);
        else trueYOffset += amount;
        moved = true;
    }

    public static void scrollLeft () {
        scrollLeft(scrollSize);
    }

    public static void scrollLeft (int amount) {
        if (isLocked()) return;
        if (Options.tooltipLocation == Options.TooltipLocation.VERTICALLY_CENTERED) Options.centerX = boundedX(Options.centerX, -amount);
        else if (Options.tooltipLocation == Options.TooltipLocation.FIXED) Options.fixedX = boundedX(Options.fixedX, -amount);
        else trueXOffset -= amount;
        moved = true;
    } 

    public static void scrollRight () {
        scrollRight(scrollSize);
    }

    public static void scrollRight (int amount) {
        if (isLocked()) return;
        if (Options.tooltipLocation == Options.TooltipLocation.VERTICALLY_CENTERED) Options.centerX = boundedX(Options.centerX, amount);
        else if (Options.tooltipLocation == Options.TooltipLocation.FIXED) Options.fixedX = boundedX(Options.fixedX, amount);
        else trueXOffset += amount;
        moved = true;
    }

    // Resets the current tooltip offsets without touching the configured fixed positions.
    private static void resetScroll () {
        currentXOffset = 0;
        currentYOffset = 0;
        trueXOffset = 0;
        trueYOffset = 0;
        // The centred location keeps its horizontal anchor, but every new tooltip starts centred vertically again.
        if (Options.tooltipLocation == Options.TooltipLocation.VERTICALLY_CENTERED) {
            Options.centerYOffset = Options.DEFAULT_CENTER_Y_OFFSET;
            currentCenterYOffset = Options.DEFAULT_CENTER_Y_OFFSET;
        }
        moved = false;
    }

    // Called when the tracker no longer has a hovered tooltip (screen closed or item changed).
    public static void resetTracker () {
        resetScroll();
        currentItem = null; // Using null instead of just clearing the list because not all of Minecraft's Text Lists can be cleared for some reason and that can cause an error.
    }

    // Full reset, including the configured fixed positions. Bound to the "reset tooltip" key.
    public static void reset () {
        resetTracker();
        Options.fixedX = Options.DEFAULT_FIXED_X;
        Options.fixedY = Options.DEFAULT_FIXED_Y;
        Options.centerX = Options.DEFAULT_CENTER_X;
        Options.centerYOffset = Options.DEFAULT_CENTER_Y_OFFSET;
        snapToConfiguredPosition();
    }

    // Snaps the smoothed positions to the configured targets, e.g. after the config has been loaded.
    public static void snapToConfiguredPosition () {
        currentFixedX = Options.fixedX;
        currentFixedY = Options.fixedY;
        currentCenterX = Options.centerX;
        currentCenterYOffset = Options.centerYOffset;
    }

    private static boolean isEqual (List<ClientTooltipComponent> item1, List<ClientTooltipComponent> item2) {
        if (item1 == null || item2 == null || item1.size() != item2.size()) return false;
        
        for (int i = 0; i < item1.size(); ++i) {
            if (item1.get(i) instanceof ClientTextTooltip && !(item2.get(i) instanceof ClientTextTooltip)) return false;
            if (item2.get(i) instanceof ClientTextTooltip && !(item1.get(i) instanceof ClientTextTooltip)) return false;
            if (!(item1.get(i) instanceof ClientTextTooltip) && !(item2.get(i) instanceof ClientTextTooltip)) continue; // Can't compare non-text.
            
            OrderedTextTooltipComponentAccessor accessible1 = (OrderedTextTooltipComponentAccessor) item1.get(i);
            OrderedTextTooltipComponentAccessor accessible2 = (OrderedTextTooltipComponentAccessor) item2.get(i);

            String text1 = OrderedTextReader.read(accessible1.getText());
            String text2 = OrderedTextReader.read(accessible2.getText());
            if (!text1.equals(text2)) return false;
        }
        return true;
    }

    private static boolean isLocked () {
        long difference = System.currentTimeMillis() - unlockTime;
        return difference > RELOCK_AT;
    }

    public static void setItem (List<ClientTooltipComponent> item) {
        if (!isEqual(currentItem, item)) {
            resetScroll();
            currentItem = item;
        }
    }

    public static void unlock () {
        if (Options.resetOnUnlock && isLocked()) {
            resetScroll();
        }
        unlockTime = System.currentTimeMillis();
    }
}
