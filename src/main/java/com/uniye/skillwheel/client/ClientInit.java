package com.uniye.skillwheel.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.uniye.skillwheel.SkillWheel;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

@Mod.EventBusSubscriber(modid = SkillWheel.MODID, value = Dist.CLIENT)
public class ClientInit {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static boolean keyConflictChecked;

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        warnOnKeyConflict(Minecraft.getInstance());
        if (KeyBindings.consumeRepeatLastClick()) {
            LastSelectionState.replay(Minecraft.getInstance().player);
        }
        if (KeyBindings.consumeOpenClick()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen instanceof RadialMenuScreen) mc.setScreen(null);
            else mc.setScreen(new RadialMenuScreen());
        }
    }

    private static void warnOnKeyConflict(Minecraft mc) {
        if (keyConflictChecked || KeyBindings.OPEN == null) return;
        if (mc.screen == null && mc.player == null) return;
        keyConflictChecked = true;
        List<String> conflicts = new ArrayList<>();
        for (KeyMapping mapping : mc.options.keyMappings) {
            if (mapping != KeyBindings.OPEN && mapping.getKey().equals(KeyBindings.OPEN.getKey())) {
                conflicts.add(mapping.getName());
            }
        }
        if (!conflicts.isEmpty()) {
            LOGGER.warn(
                    "SkillWheel open key {} conflicts with {}. Rebind it in Controls if the wheel does not open.",
                    KeyBindings.OPEN.getTranslatedKeyMessage().getString(),
                    String.join(", ", conflicts)
            );
        }
    }
}
