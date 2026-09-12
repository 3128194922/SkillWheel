package com.uniye.skillwheel.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import org.lwjgl.glfw.GLFW;

public final class ClientInputState {
    private ClientInputState() {
    }

    public static boolean isSneakKeyDown() {
        return KeyBindings.isShiftStateDown();
    }

    /**
     * Screens cause Minecraft to release all key mappings. Refresh both the
     * mappings and the active keyboard input so movement keeps working while
     * the wheel is open.
     */
    public static void refreshMovementInput(Minecraft minecraft) {
        if (minecraft == null || minecraft.player == null || minecraft.options == null) {
            return;
        }

        KeyMapping.setAll();

        Input input = minecraft.player.input;
        if (input == null) {
            return;
        }

        input.up = isRawKeyDown(minecraft, minecraft.options.keyUp);
        input.down = isRawKeyDown(minecraft, minecraft.options.keyDown);
        input.left = isRawKeyDown(minecraft, minecraft.options.keyLeft);
        input.right = isRawKeyDown(minecraft, minecraft.options.keyRight);
        input.jumping = isRawKeyDown(minecraft, minecraft.options.keyJump);
        input.shiftKeyDown = isRawKeyDown(minecraft, minecraft.options.keyShift);
        input.forwardImpulse = calculateImpulse(input.up, input.down);
        input.leftImpulse = calculateImpulse(input.left, input.right);
    }

    public static boolean isRawKeyDown(Minecraft minecraft, KeyMapping keyMapping) {
        if (minecraft == null || minecraft.getWindow() == null || keyMapping == null) {
            return false;
        }

        InputConstants.Key key = keyMapping.getKey();
        if (key.getType() == InputConstants.Type.KEYSYM) {
            return InputConstants.isKeyDown(minecraft.getWindow().getWindow(), key.getValue());
        }
        if (key.getType() == InputConstants.Type.MOUSE) {
            return GLFW.glfwGetMouseButton(minecraft.getWindow().getWindow(), key.getValue()) == GLFW.GLFW_PRESS;
        }
        return false;
    }

    private static float calculateImpulse(boolean positive, boolean negative) {
        if (positive == negative) {
            return 0.0F;
        }
        return positive ? 1.0F : -1.0F;
    }
}
