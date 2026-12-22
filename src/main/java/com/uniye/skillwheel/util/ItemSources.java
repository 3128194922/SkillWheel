package com.uniye.skillwheel.util;

import com.uniye.skillwheel.SkillWheel;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;
import top.theillusivec4.curios.api.CuriosCapability;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;

import java.util.ArrayList;
import java.util.List;

public class ItemSources {
    public static final TagKey<Item> SKILL_ITEMS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("skillwheel", "skills"));
    public static final TagKey<Item> SKILL_ITEMS_UI = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("skillwheel", "skills_ui"));

    public static List<SelectableItem> getDisplayEntries(Player player) {
        List<SelectableItem> result = new ArrayList<>();
        addIfValid(result, player.getMainHandItem(), "vanilla_mainhand", 0, null);
        addIfValid(result, player.getOffhandItem(), "vanilla_offhand", 0, null);
        for (int i = 0; i < player.getInventory().armor.size(); i++) {
            addIfValid(result, player.getInventory().armor.get(i), "vanilla_armor", i, null);
        }
        if (ModList.get().isLoaded("curios")) {
            player.getCapability(CuriosCapability.INVENTORY).resolve().ifPresent(curios -> {
                curios.getCurios().forEach((slot, handler) -> {
                    IDynamicStackHandler stacks = handler.getStacks();
                    for (int i = 0; i < stacks.getSlots(); i++) {
                        addIfValid(result, stacks.getStackInSlot(i), "curios", i, slot);
                    }
                });
            });
        }
        return result;
    }

    private static void addIfValid(List<SelectableItem> list, ItemStack stack, String source, int idx, String slotName) {
        if (stack == null) return;
        if (stack.isEmpty()) return;
        boolean groupFlag = stack.is(SKILL_ITEMS);
        if (!groupFlag) return;
        list.add(new SelectableItem(stack.copy(), source, idx, slotName));
    }

    public static List<ItemStack> getUiEntries(Player player) {
        List<ItemStack> result = new ArrayList<>();
        collectUiEntries(player, result, true);
        return result;
    }

    public static void collectUiEntries(Player player, List<ItemStack> result) {
        collectUiEntries(player, result, false);
    }

    private static void collectUiEntries(Player player, List<ItemStack> result, boolean copy) {
        addUiIfValid(result, player.getMainHandItem(), copy);
        addUiIfValid(result, player.getOffhandItem(), copy);
        player.getInventory().armor.forEach(s -> addUiIfValid(result, s, copy));
        if (ModList.get().isLoaded("curios")) {
            player.getCapability(CuriosCapability.INVENTORY).resolve().ifPresent(curios -> {
                curios.getCurios().forEach((slot, handler) -> {
                    IDynamicStackHandler stacks = handler.getStacks();
                    for (int i = 0; i < stacks.getSlots(); i++) {
                        addUiIfValid(result, stacks.getStackInSlot(i), copy);
                    }
                });
            });
        }
    }

    private static void addUiIfValid(List<ItemStack> list, ItemStack stack, boolean copy) {
        if (stack == null) return;
        if (stack.isEmpty()) return;
        if (!stack.is(SKILL_ITEMS_UI)) return;
        list.add(copy ? stack.copy() : stack);
    }
}
