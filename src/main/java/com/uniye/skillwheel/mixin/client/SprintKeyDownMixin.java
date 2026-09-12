package com.uniye.skillwheel.mixin.client;

import com.uniye.skillwheel.client.ClientInputState;
import com.uniye.skillwheel.client.RadialMenuScreen;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Keeps the sprint check working while the wheel screen is open. */
@Mixin(LocalPlayer.class)
public class SprintKeyDownMixin {
    @Redirect(
            method = "aiStep",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isDown()Z")
    )
    private boolean skillwheel$readSprintKey(KeyMapping keyMapping) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof RadialMenuScreen && keyMapping == minecraft.options.keySprint) {
            return ClientInputState.isRawKeyDown(minecraft, keyMapping);
        }
        return keyMapping.isDown();
    }
}
