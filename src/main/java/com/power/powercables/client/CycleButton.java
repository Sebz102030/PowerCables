package com.power.powercables.client;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Button that cycles a value: left click = next, right click or Shift + left click = previous.
 */
final class CycleButton extends Button {
    interface Action {
        void cycle(boolean backwards);
    }

    private final Action action;
    private boolean rightClick;

    CycleButton(int x, int y, int width, int height, Action action) {
        super(x, y, width, height, Component.empty(), b -> {}, DEFAULT_NARRATION);
        this.action = action;
    }

    @Override
    protected boolean isValidClickButton(int button) {
        return button == 0 || button == 1;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        rightClick = button == 1;
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void onPress() {
        action.cycle(rightClick || Screen.hasShiftDown());
        rightClick = false;
    }
}
