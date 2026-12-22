package com.uniye.skillwheel.client;

import com.uniye.skillwheel.Network;
import com.uniye.skillwheel.util.ItemSources;
import com.uniye.skillwheel.util.SelectableItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import org.joml.Matrix4f;
import net.minecraft.tags.TagKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

public class RadialMenuScreen extends Screen {
    private final List<SelectableItem> all = new ArrayList<>();
    private int page = 0;
    private long openTime;
    private int hovered = -1;
    private int selecting = -1;
    private long selectingTime = 0L;
    private boolean sent = false;
    private int lastHovered = -1;
    private long hoverStart = 0L;

    // Submenu fields
    private boolean inSubmenu = false;
    private Map<Integer, String> currentSubmenu = new HashMap<>();
    private int submenuHovered = -1;
    private SelectableItem submenuParent = null;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final TagKey<net.minecraft.world.item.Item> SUBMENU_TAG = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("skillwheel", "submenu"));
    private static final int RING_STEPS = 16;
    private final List<BakedModel> cachedModels = new ArrayList<>(6);
    private long cachedModelTick = Long.MIN_VALUE;
    private int cachedModelPage = -1;
    private String[] cachedNames = new String[0];
    private int[] cachedNameWidths = new int[0];

    public RadialMenuScreen() {
        super(Component.translatable("screen.skillwheel.radial"));
    }

    @Override
    protected void init() {
        Player p = Minecraft.getInstance().player;
        all.clear();
        cachedModels.clear();
        cachedModelTick = Long.MIN_VALUE;
        cachedModelPage = -1;
        if (p != null) {
            all.addAll(ItemSources.getDisplayEntries(p));
        }
        cachedNames = new String[all.size()];
        cachedNameWidths = new int[all.size()];
        openTime = System.nanoTime();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private List<SelectableItem> pageItems() {
        int start = page * 6;
        int end = Math.min(start + 6, all.size());
        return all.subList(start, end);
    }

    private boolean isOnCooldown(ItemStack stack) {
        Player player = Minecraft.getInstance().player;
        return player != null && player.getCooldowns().isOnCooldown(stack.getItem());
    }

    private boolean tryOpenSubmenu(SelectableItem item) {
        if (item.stack.is(SUBMENU_TAG)) {
            CompoundTag tag = item.stack.getTag();
            if (tag != null && tag.contains("submenu")) {
                CompoundTag sub = tag.getCompound("submenu");
                currentSubmenu.clear();
                boolean valid = false;
                for (String key : sub.getAllKeys()) {
                    try {
                        int index = Integer.parseInt(key);
                        if (index >= 1 && index <= 4) {
                            currentSubmenu.put(index, sub.getString(key));
                            valid = true;
                        }
                    } catch (NumberFormatException ignored) {}
                }
                
                if (valid) {
                    inSubmenu = true;
                    submenuParent = item;
                    return true;
                }
            }
            LOGGER.error("Item {} has skillwheel:submenu tag but missing or invalid 'submenu' NBT.", item.stack);
        }
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        super.render(g, mx, my, pt);
        int cx = this.width / 2;
        int cy = this.height / 2;
        float t = Math.min(1f, (System.nanoTime() - openTime) / 5_000_000f);
        float radius = 60f + 40f * t;
        List<SelectableItem> items = pageItems();
        Minecraft mc = Minecraft.getInstance();
        long gameTime = mc.level != null ? mc.level.getGameTime() : Long.MIN_VALUE;
        refreshModels(mc, items, gameTime);
        float inner = radius - 24f;
        float outer = radius + 24f;
        float per = (float) (Math.PI * 2 / 6);
        float gap = 0.035f;

        hovered = -1;
        int hoveredSlot = -1;
        if (!inSubmenu) {
            for (int i = 0; i < 6 && i < items.size(); i++) {
                float a0 = per * i - (float) Math.PI / 2 + gap;
                float a1 = per * (i + 1) - (float) Math.PI / 2 - gap;
                if (!inSector(mx - cx, my - cy, a0, a1, inner, outer)) continue;
                hoveredSlot = i;
                if (!isOnCooldown(items.get(i).stack)) {
                    hovered = i;
                }
            }
        }
        if (hovered != lastHovered) {
            hoverStart = System.nanoTime();
            lastHovered = hovered;
        }

        submenuHovered = -1;
        int submenuHoveredSlot = -1;
        float subOuter = inner - 10f;
        if (inSubmenu) {
            float subPer = (float) (Math.PI * 2 / 4);
            for (int i = 0; i < 4; i++) {
                float a0 = subPer * i - (float) Math.PI / 2 + gap;
                float a1 = subPer * (i + 1) - (float) Math.PI / 2 - gap;
                if (!inSector(mx - cx, my - cy, a0, a1, 0f, subOuter)) continue;
                int index = i + 1;
                submenuHoveredSlot = index;
                if (submenuParent != null && !isOnCooldown(submenuParent.stack)) {
                    submenuHovered = index;
                }
            }
        }

        float[] cooldownRemaining = new float[6];
        for (int i = 0; i < items.size() && i < 6; i++) {
            cooldownRemaining[i] = Mth.clamp(cooldownPercent(items.get(i).stack, pt), 0f, 1f);
        }
        drawRingGeometry(g, cx, cy, inner, outer, subOuter, hovered, submenuHovered, cooldownRemaining);

        for (int i = 0; i < 6; i++) {
            float a0 = per * i - (float) Math.PI / 2 + gap;
            float a1 = per * (i + 1) - (float) Math.PI / 2 - gap;
            float mid = (a0 + a1) * 0.5f;
            float ir = (inner + outer) * 0.5f;
            int ix = cx + (int) (Math.cos(mid) * ir);
            int iy = cy + (int) (Math.sin(mid) * ir);
            if (i < items.size()) {
                ItemStack s = items.get(i).stack;
                int globalIndex = page * 6 + i;
                float scale = 1.0f;
                if (!inSubmenu && i == hovered) {
                    float dt = Math.min(1f, (System.nanoTime() - hoverStart) / 150_000_000f);
                    scale = 1.0f + 0.15f * dt;
                }
                if (i == selecting) {
                    float dt = Math.min(1f, (System.nanoTime() - selectingTime) / 150_000_000f);
                    scale = 1.0f + dt * 0.5f;
                    if (dt >= 1f && sent) onClose();
                }
                g.pose().pushPose();
                g.pose().translate(ix, iy, 0);
                g.pose().scale(scale, scale, 1f);
                CachedItemRenderer.render(g, s, cachedModels.get(i), -8, -8);
                g.pose().popPose();
                if (!inSubmenu && i == hoveredSlot) {
                    String name = cachedNames[globalIndex];
                    if (name == null) {
                        name = s.getHoverName().getString();
                        cachedNames[globalIndex] = name;
                        cachedNameWidths[globalIndex] = this.font.width(name);
                    }
                    int color = isOnCooldown(s) ? 0xAAAAAA : 0xFFFFFF;
                    g.drawString(this.font, name, ix - cachedNameWidths[globalIndex] / 2, iy - 22, color, true);
                }
            }
        }

        if (inSubmenu && submenuHoveredSlot != -1 && currentSubmenu.containsKey(submenuHoveredSlot)) {
            float subPer = (float) (Math.PI * 2 / 4);
            int index = submenuHoveredSlot;
            int i = index - 1;
            float a0 = subPer * i - (float) Math.PI / 2 + gap;
            float a1 = subPer * (i + 1) - (float) Math.PI / 2 - gap;
            String text = currentSubmenu.get(index);
            float mid = (a0 + a1) * 0.5f;
            float ir = subOuter * 0.6f;
            int ix = cx + (int) (Math.cos(mid) * ir);
            int iy = cy + (int) (Math.sin(mid) * ir);
            int color = submenuParent != null && isOnCooldown(submenuParent.stack) ? 0xAAAAAA : 0xFFFFFF;
            g.drawString(this.font, text, ix - this.font.width(text) / 2, iy - 4, color, true);
        }

        String pageText = (all.isEmpty() ? "0/0" : ((page + 1) + "/" + ((all.size() + 5) / 6)));
        g.drawString(this.font, pageText, cx - this.font.width(pageText) / 2, cy + (int) (radius + 20), 0xFFFFFF, false);
    }

    private float cooldownPercent(ItemStack s, float pt) {
        Player p = Minecraft.getInstance().player;
        if (p == null) return 0f;
        return p.getCooldowns().getCooldownPercent(s.getItem(), pt);
    }

    private void refreshModels(Minecraft mc, List<SelectableItem> items, long gameTime) {
        if (cachedModelPage == page && cachedModelTick == gameTime && cachedModels.size() == items.size()) return;
        cachedModels.clear();
        for (SelectableItem item : items) {
            cachedModels.add(mc.getItemRenderer().getModel(item.stack, mc.level, mc.player, 0));
        }
        cachedModelPage = page;
        cachedModelTick = gameTime;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (inSubmenu) {
            if (button == 1) {
                inSubmenu = false;
                submenuParent = null;
                return true;
            }
            if (button == 0) {
                if (submenuHovered != -1 && currentSubmenu.containsKey(submenuHovered)) {
                    Player p = Minecraft.getInstance().player;
                    if (p != null && submenuParent != null && !isOnCooldown(submenuParent.stack)) {
                        boolean shiftDown = ClientInputState.isSneakKeyDown();
                        LastSelectionState.record(submenuParent, true, submenuHovered, shiftDown);
                        Network.sendSelect(p, submenuParent, true, submenuHovered, shiftDown);
                        sent = true;
                        onClose();
                    }
                }
                return true;
            }
            return true;
        }

        if (button == 1) {
            if (all.size() > 6) {
                page = (page + 1) % ((all.size() + 5) / 6);
                return true;
            }
            return false;
        }
        if (button == 0) {
            List<SelectableItem> items = pageItems();
            if (hovered >= 0 && hovered < items.size()) {
                SelectableItem item = items.get(hovered);
                if (isOnCooldown(item.stack)) {
                    return true;
                }
                if (tryOpenSubmenu(item)) {
                    return true;
                }
                Player p = Minecraft.getInstance().player;
                if (p != null) {
                    boolean shiftDown = ClientInputState.isSneakKeyDown();
                    LastSelectionState.record(item, false, -1, shiftDown);
                    Network.sendSelect(p, item, false, -1, shiftDown);
                    sent = true;
                    selecting = hovered;
                    selectingTime = System.nanoTime();
                }
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    private void drawRingGeometry(GuiGraphics g, int cx, int cy, float inner, float outer, float subOuter,
                                  int hovered, int submenuHovered, float[] cooldownRemaining) {
        Matrix4f pose = g.pose().last().pose();
        Tesselator t = Tesselator.getInstance();
        BufferBuilder bb = t.getBuilder();
        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        bb.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        float per = (float) (Math.PI * 2 / 6);
        float gap = 0.035f;
        for (int i = 0; i < 6; i++) {
            float a0 = per * i - (float) Math.PI / 2 + gap;
            float a1 = per * (i + 1) - (float) Math.PI / 2 - gap;
            appendRingSegment(bb, pose, cx, cy, inner, outer, a0, a1, 0x66595959);
        }
        for (int i = 0; i < 6 && i < cooldownRemaining.length; i++) {
            float remaining = Mth.clamp(cooldownRemaining[i], 0f, 1f);
            if (remaining <= 0f) continue;
            float a0 = per * i - (float) Math.PI / 2 + gap;
            float a1 = per * (i + 1) - (float) Math.PI / 2 - gap;
            float remainingA1 = a0 + (a1 - a0) * remaining;
            appendRingSegment(bb, pose, cx, cy, inner, outer, a0, remainingA1, 0xAAFFFFFF);
        }
        if (hovered >= 0) {
            float a0 = per * hovered - (float) Math.PI / 2 + gap;
            float a1 = per * (hovered + 1) - (float) Math.PI / 2 - gap;
            appendRingSegment(bb, pose, cx, cy, outer - 2f, outer, a0, a1, 0xAAFFFFFF);
            appendRingSegment(bb, pose, cx, cy, inner, inner + 2f, a0, a1, 0xAAFFFFFF);
        }
        if (inSubmenu) {
            float subPer = (float) (Math.PI * 2 / 4);
            for (int i = 0; i < 4; i++) {
                float a0 = subPer * i - (float) Math.PI / 2 + gap;
                float a1 = subPer * (i + 1) - (float) Math.PI / 2 - gap;
                appendRingSegment(bb, pose, cx, cy, 0f, subOuter, a0, a1, 0x66595959);
            }
            if (submenuHovered >= 1) {
                int i = submenuHovered - 1;
                float a0 = subPer * i - (float) Math.PI / 2 + gap;
                float a1 = subPer * (i + 1) - (float) Math.PI / 2 - gap;
                appendRingSegment(bb, pose, cx, cy, subOuter - 2f, subOuter, a0, a1, 0xAAFFFFFF);
            }
        }

        t.end();
        RenderSystem.disableBlend();
    }

    private static void appendRingSegment(BufferBuilder bb, Matrix4f pose, int cx, int cy, float inner, float outer, float a0, float a1, int color) {
        int r = (color >> 16) & 0xFF;
        int green = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int a = (color >> 24) & 0xFF;
        float da = (a1 - a0) / RING_STEPS;
        for (int i = 0; i < RING_STEPS; i++) {
            float ang0 = a0 + da * i;
            float ang1 = ang0 + da;
            float cos0 = (float) Math.cos(ang0);
            float sin0 = (float) Math.sin(ang0);
            float cos1 = (float) Math.cos(ang1);
            float sin1 = (float) Math.sin(ang1);
            float ox0 = cx + cos0 * outer;
            float oy0 = cy + sin0 * outer;
            float ix0 = cx + cos0 * inner;
            float iy0 = cy + sin0 * inner;
            float ox1 = cx + cos1 * outer;
            float oy1 = cy + sin1 * outer;
            float ix1 = cx + cos1 * inner;
            float iy1 = cy + sin1 * inner;

            vertex(bb, pose, ox0, oy0, r, green, b, a);
            vertex(bb, pose, ix0, iy0, r, green, b, a);
            vertex(bb, pose, ox1, oy1, r, green, b, a);
            vertex(bb, pose, ox1, oy1, r, green, b, a);
            vertex(bb, pose, ix0, iy0, r, green, b, a);
            vertex(bb, pose, ix1, iy1, r, green, b, a);
        }
    }

    private static void vertex(BufferBuilder bb, Matrix4f pose, float x, float y, int r, int green, int b, int a) {
        bb.vertex(pose, x, y, 0).color(r, green, b, a).endVertex();
    }

    private boolean inSector(double dx, double dy, float a0, float a1, float inner, float outer) {
        double r = Math.sqrt(dx * dx + dy * dy);
        if (r < inner || r > outer) return false;

        double ang = Math.atan2(dy, dx); // [-PI, PI]
        
        float s0 = normalizeAngle(a0);
        float s1 = normalizeAngle(a1);

        if (s1 < s0) {
            return ang >= s0 || ang <= s1;
        } else {
            return ang >= s0 && ang <= s1;
        }
    }

    private float normalizeAngle(float a) {
        while (a <= -Math.PI) a += (float) Math.PI * 2;
        while (a > Math.PI) a -= (float) Math.PI * 2;
        return a;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (KeyBindings.OPEN != null && KeyBindings.OPEN.matches(keyCode, scanCode)) {
            onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
