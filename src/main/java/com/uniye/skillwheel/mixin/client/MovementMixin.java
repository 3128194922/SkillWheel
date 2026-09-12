package com.uniye.skillwheel.mixin.client;

import com.uniye.skillwheel.client.ClientInputState;
import com.uniye.skillwheel.client.RadialMenuScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Restores the movement state after Minecraft has processed the player input.
 * Opening any screen releases all key mappings, so the normal KeyboardInput
 * update otherwise produces zero movement while the wheel is visible.
 */
@Mixin(LocalPlayer.class)
public class MovementMixin {
    @Inject(
            method = "aiStep",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/Input;tick(ZF)V",
                    shift = At.Shift.AFTER
            )
    )
    private void skillwheel$refreshMovementInput(CallbackInfo callbackInfo) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }

        var input = minecraft.player.input;
        if (!(minecraft.screen instanceof RadialMenuScreen)
                || minecraft.player != (LocalPlayer) (Object) this
                || input.getClass() != KeyboardInput.class
                || input != minecraft.player.input) {
            return;
        }

        ClientInputState.refreshMovementInput(minecraft);
    }
}
