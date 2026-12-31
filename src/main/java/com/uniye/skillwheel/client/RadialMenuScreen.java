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
    // Ore 主题（apricityui/theme/ore/ore.css）取色：深描边 + 硬边倒角 + 金色强调。
    private static final int ORE_INK = 0xFFF4F5F7;
    private static final int ORE_INK_MUTED = 0xFFB6BAC1;
    // 轮盘底板 / 中心区 / 扇区底色统一为 25% 不透明度的深色玻璃，打开轮盘时仍可看清世界；
    // 描边、倒角、金色高亮、图标与文字保持不透明以维持轮廓与可读性。
    private static final int ORE_CANVAS = 0x40202224;
    private static final int ORE_SURFACE = 0x40242628;
    private static final int ORE_SURFACE_HOVER = 0x663E4043;
    private static final int ORE_SURFACE_EMPTY = 0x401E2022;
    private static final int ORE_SURFACE_DEEP = 0xFF313233;
    private static final int ORE_PLATE = 0x402A2C2E;
    private static final int ORE_EDGE = 0xFF1E1E1F;
    private static final int ORE_GOLD = 0xFFF0B92D;
    private static final int ORE_GOLD_LIGHT = 0xFFFFDF7A;
    private static final int ORE_GOLD_HIGHLIGHT = 0xFFF8D46A;
    private static final int ORE_GOLD_SHADOW = 0xFF936715;
    // 轮盘外遮罩：仅轻度压暗当前视角，保持游戏画面可见（20% → 30% 透明度）。
    private static final int ORE_BACKDROP_TOP = 0x33191A1C;
    private static final int ORE_BACKDROP_BOTTOM = 0x4D202124;
    private static final float LIGHT_X = -0.70710678f;
    private static final float LIGHT_Y = -0.70710678f;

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
        long now = System.nanoTime();
        float t = Math.min(1f, (now - openTime) / 5_000_000f);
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
            hoverStart = now;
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

        g.fillGradient(0, 0, this.width, this.height, ORE_BACKDROP_TOP, ORE_BACKDROP_BOTTOM);
        drawWheelGeometry(g, cx, cy, inner, outer, subOuter, items.size(),
                hovered, hoveredSlot, submenuHovered, submenuHoveredSlot, selecting, cooldownRemaining);

        for (int i = 0; i < 6; i++) {
            float a0 = per * i - (float) Math.PI / 2 + gap;
            float a1 = per * (i + 1) - (float) Math.PI / 2 - gap;
            float mid = (a0 + a1) * 0.5f;
            float ir = (inner + outer) * 0.5f;
            int ix = cx + (int) (Math.cos(mid) * ir);
            int iy = cy + (int) (Math.sin(mid) * ir);
            if (i < items.size()) {
                ItemStack s = items.get(i).stack;
                float scale = 1.0f;
                if (!inSubmenu && i == hovered) {
                    float dt = Math.min(1f, (now - hoverStart) / 150_000_000f);
                    scale = 1.0f + 0.15f * dt;
                }
                if (i == selecting) {
                    float dt = Math.min(1f, (now - selectingTime) / 150_000_000f);
                    scale = 1.0f + dt * 0.5f;
                    if (dt >= 1f && sent) onClose();
                }
                g.pose().pushPose();
                g.pose().translate(ix, iy, 0);
                g.pose().scale(scale, scale, 1f);
                CachedItemRenderer.render(g, s, cachedModels.get(i), -8, -8);
                g.pose().popPose();
            }
        }

        if (!inSubmenu) {
            drawHubContent(g, cx, cy, inner, items, hovered, hoveredSlot);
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
            boolean cooling = submenuParent != null && isOnCooldown(submenuParent.stack);
            int accent = cooling ? 0xFF5A5C5F : ORE_GOLD;
            int color = cooling ? ORE_INK_MUTED : ORE_INK;
            drawChip(g, fitText(text, 68), ix, iy - 8, accent, color);
        }

        int totalPages = Math.max(1, (all.size() + 5) / 6);
        int badgeY = cy + (int) outer + 14;
        drawPageBlocks(g, cx, badgeY, totalPages, all.isEmpty() ? -1 : page);
        if (inSubmenu) {
            String hint = Component.translatable("screen.skillwheel.submenu_hint").getString();
            g.drawString(this.font, hint, cx - this.font.width(hint) / 2, badgeY + 22, ORE_INK_MUTED, true);
        }
    }

    private void drawHubContent(GuiGraphics g, int cx, int cy, float inner, List<SelectableItem> items,
                                int hovered, int hoveredSlot) {
        float hubR = inner - 4f;
        drawTrackedCentered(g, "SKILL WHEEL", cx, cy - 17, ORE_GOLD, 1, true);
        g.fill(cx - 9, cy - 5, cx + 9, cy - 3, ORE_GOLD_SHADOW);

        String status;
        int color;
        int activeSlot = hovered >= 0 ? hovered : hoveredSlot;
        if (activeSlot >= 0 && activeSlot < items.size()) {
            String name = cachedName(page * 6 + activeSlot, items.get(activeSlot).stack);
            status = fitText(name, Math.max(24, (int) (hubR * 2f - 30f)));
            color = hovered >= 0 ? ORE_INK : ORE_INK_MUTED;
        } else {
            status = Component.translatable("screen.skillwheel.hint").getString();
            status = fitText(status, Math.max(24, (int) (hubR * 2f - 30f)));
            color = ORE_INK_MUTED;
        }
        g.drawString(this.font, status, cx - this.font.width(status) / 2, cy + 3, color, true);
    }

    private String cachedName(int index, ItemStack stack) {
        String name = cachedNames[index];
        if (name == null) {
            name = stack.getHoverName().getString();
            cachedNames[index] = name;
            cachedNameWidths[index] = this.font.width(name);
        }
        return name;
    }

    private String fitText(String text, int maxWidth) {
        if (this.font.width(text) <= maxWidth) return text;
        String ellipsis = "…";
        int ellipsisWidth = this.font.width(ellipsis);
        StringBuilder sb = new StringBuilder();
        int width = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            String part = String.valueOf(c);
            int cw = this.font.width(part);
            if (width + cw + ellipsisWidth > maxWidth) break;
            sb.append(c);
            width += cw;
        }
        return sb + ellipsis;
    }

    private void drawTrackedCentered(GuiGraphics g, String text, int cx, int y, int color, int spacing, boolean shadow) {
        int total = 0;
        for (int i = 0; i < text.length(); i++) {
            total += this.font.width(String.valueOf(text.charAt(i)));
            if (i < text.length() - 1) total += spacing;
        }
        int x = cx - total / 2;
        for (int i = 0; i < text.length(); i++) {
            String part = String.valueOf(text.charAt(i));
            g.drawString(this.font, part, x, y, color, shadow);
            x += this.font.width(part) + spacing;
        }
    }

    private void drawPageBlocks(GuiGraphics g, int cx, int y, int totalPages, int activePage) {
        int size = 16;
        int gap = 6;
        int totalWidth = totalPages * size + (totalPages - 1) * gap;
        int x = cx - totalWidth / 2;
        for (int i = 0; i < totalPages; i++) {
            boolean active = i == activePage;
            g.fill(x, y, x + size, y + size, ORE_EDGE);
            if (active) {
                g.fill(x + 2, y + 2, x + size - 2, y + size - 2, ORE_GOLD);
                g.fill(x + 2, y + size - 4, x + size - 2, y + size - 2, ORE_GOLD_SHADOW);
                g.fill(x + 2, y + 2, x + size - 2, y + 3, ORE_GOLD_HIGHLIGHT);
            } else {
                g.fill(x + 2, y + 2, x + size - 2, y + size - 2, 0xFF3A3B3D);
                g.fill(x + 2, y + size - 4, x + size - 2, y + size - 2, 0xFF292A2B);
                g.fill(x + 2, y + 2, x + size - 2, y + 3, 0xFF56585B);
            }
            x += size + gap;
        }
    }

    private void drawChip(GuiGraphics g, String text, int centerX, int y, int accent, int textColor) {
        int tw = this.font.width(text);
        int w = tw + 12;
        int h = 16;
        int x0 = centerX - w / 2;
        g.fill(x0, y, x0 + w, y + h, ORE_EDGE);
        g.fill(x0 + 2, y + 2, x0 + w - 2, y + h - 2, ORE_SURFACE_DEEP);
        g.fill(x0 + 2, y + 2, x0 + 4, y + h - 2, accent);
        g.drawString(this.font, text, x0 + 7, y + 4, textColor, true);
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

    private void drawWheelGeometry(GuiGraphics g, int cx, int cy, float inner, float outer, float subOuter,
                                   int itemCount, int hovered, int hoveredSlot, int submenuHovered,
                                   int submenuHoveredSlot, int selecting, float[] cooldownRemaining) {
        Matrix4f pose = g.pose().last().pose();
        Tesselator t = Tesselator.getInstance();
        BufferBuilder bb = t.getBuilder();
        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        bb.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        float per = (float) (Math.PI * 2 / 6);
        float gap = 0.035f;
        float plateR = outer + 10f;
        float hubR = inner - 4f;

        // 圆形底板：淡投影 + 只在外圈 / 内圈 / 扇区缝隙处绘制的半透明环带，
        // 扇区下方不再叠加底板，保证透过轮盘仍能看清世界。
        appendDisc(bb, pose, cx, cy + 3f, plateR + 1f, 0x26000000, 64);
        appendRing(bb, pose, cx, cy, outer, plateR - 3f, ORE_PLATE, 64);
        appendRing(bb, pose, cx, cy, hubR, inner, ORE_PLATE, 64);
        for (int k = 0; k < 6; k++) {
            float gapCenter = per * k - (float) Math.PI / 2;
            appendRingSegment(bb, pose, cx, cy, inner, outer, gapCenter - gap, gapCenter + gap, ORE_PLATE);
        }
        appendRing(bb, pose, cx, cy, plateR - 3f, plateR, ORE_EDGE, 64);
        appendBevelArc(bb, pose, cx, cy, plateR - 6f, plateR - 3f, 0f, (float) (Math.PI * 2), 0xCC5C5E62, 0xCC202123);

        // 中央凹槽（半透明底 + 不透明描边；放标题 / 悬停名称 / 提示）。
        appendDisc(bb, pose, cx, cy, hubR - 3f, ORE_CANVAS, 40);
        appendRing(bb, pose, cx, cy, hubR - 3f, hubR, ORE_EDGE, 48);
        appendBevelArc(bb, pose, cx, cy, hubR - 8f, hubR - 3f, 0f, (float) (Math.PI * 2), 0xCC121315, 0xCC3B3D40);

        int active = hovered >= 0 ? hovered : selecting;

        for (int i = 0; i < 6; i++) {
            float a0 = per * i - (float) Math.PI / 2 + gap;
            float a1 = per * (i + 1) - (float) Math.PI / 2 - gap;
            boolean hasItem = i < itemCount;
            boolean highlight = i == active;

            if (highlight) {
                appendRingSegment(bb, pose, cx, cy, inner - 2f, outer + 2f, a0, a1, 0x33F0B92D);
                // 金色描边只画 3px 外环，内部填充保持半透明。
                appendRingSegment(bb, pose, cx, cy, inner, inner + 3f, a0, a1, ORE_GOLD);
                appendRingSegment(bb, pose, cx, cy, outer - 3f, outer, a0, a1, ORE_GOLD);
                appendRingSegment(bb, pose, cx, cy, inner + 3f, outer - 3f, a0, a1, ORE_SURFACE_HOVER);
                appendBevelArc(bb, pose, cx, cy, outer - 6f, outer - 3f, a0, a1, 0xFFF0B92D, 0xFF936715);
                appendBevelArc(bb, pose, cx, cy, inner + 3f, inner + 6f, a0, a1, 0xFF936715, 0xFFF0B92D);
            } else {
                appendRingSegment(bb, pose, cx, cy, inner, inner + 3f, a0, a1, ORE_EDGE);
                appendRingSegment(bb, pose, cx, cy, outer - 3f, outer, a0, a1, ORE_EDGE);
                appendRingSegment(bb, pose, cx, cy, inner + 3f, outer - 3f, a0, a1, hasItem ? ORE_SURFACE : ORE_SURFACE_EMPTY);
                boolean empty = !hasItem;
                appendBevelArc(bb, pose, cx, cy, outer - 6f, outer - 3f, a0, a1,
                        empty ? 0xCC4A4B4E : 0xCC6E7074, empty ? 0xCC232426 : 0xCC2B2C2E);
                appendBevelArc(bb, pose, cx, cy, inner + 3f, inner + 6f, a0, a1,
                        empty ? 0xCC262728 : 0xCC38393B, empty ? 0xCC3E4043 : 0xCC5E6063);
            }

            if (hasItem && i < cooldownRemaining.length) {
                float remaining = Mth.clamp(cooldownRemaining[i], 0f, 1f);
                if (remaining > 0f) {
                    // 冷却中：灰色蒙版 + 深色轨道 + 金色剩余进度条（带白色高光与底部暗面）。
                    appendRingSegment(bb, pose, cx, cy, inner + 3f, outer - 3f, a0, a1, 0x66595959);
                    appendRingSegment(bb, pose, cx, cy, inner + 5f, outer - 5f, a0, a1, 0x99252628);
                    // 左半轮盘进度逆时针收缩（锚定 a0），右半轮盘顺时针收缩（锚定 a1）。
                    float span = a1 - a0;
                    float remainingA0 = a0;
                    float remainingA1 = a0 + span * remaining;
                    if (Math.cos((a0 + a1) * 0.5f) >= 0f) {
                        remainingA1 = a1;
                        remainingA0 = a1 - span * remaining;
                    }
                    appendRingSegment(bb, pose, cx, cy, inner + 5f, outer - 5f, remainingA0, remainingA1, ORE_GOLD);
                    appendRingSegment(bb, pose, cx, cy, inner + 5f, inner + 9f, remainingA0, remainingA1, ORE_GOLD_SHADOW);
                    appendRingSegment(bb, pose, cx, cy, outer - 9f, outer - 6f, remainingA0, remainingA1, 0xAAFFFFFF);
                }
            }
        }

        if (inSubmenu) {
            float subPer = (float) (Math.PI * 2 / 4);
            float subGap = 0.045f;
            for (int i = 0; i < 4; i++) {
                float a0 = subPer * i - (float) Math.PI / 2 + subGap;
                float a1 = subPer * (i + 1) - (float) Math.PI / 2 - subGap;
                int index = i + 1;
                boolean hasEntry = currentSubmenu.containsKey(index);
                boolean highlight = submenuHovered == index;

                if (highlight) {
                    appendRingSegment(bb, pose, cx, cy, subOuter - 3f, subOuter, a0, a1, ORE_GOLD);
                    appendRingSegment(bb, pose, cx, cy, 0f, subOuter - 3f, a0 + 0.02f, a1 - 0.02f, ORE_SURFACE_HOVER);
                    appendBevelArc(bb, pose, cx, cy, subOuter - 8f, subOuter - 3f, a0 + 0.02f, a1 - 0.02f,
                            ORE_GOLD_LIGHT, ORE_GOLD_SHADOW);
                } else {
                    appendRingSegment(bb, pose, cx, cy, subOuter - 3f, subOuter, a0, a1, ORE_EDGE);
                    appendRingSegment(bb, pose, cx, cy, 0f, subOuter - 3f, a0 + 0.02f, a1 - 0.02f,
                            hasEntry ? ORE_SURFACE : ORE_SURFACE_EMPTY);
                    appendBevelArc(bb, pose, cx, cy, subOuter - 8f, subOuter - 3f, a0 + 0.02f, a1 - 0.02f,
                            hasEntry ? 0xCC6E7074 : 0xCC4A4B4E, hasEntry ? 0xCC2B2C2E : 0xCC232426);
                }
            }
        }

        t.end();
        RenderSystem.disableBlend();
    }

    private static void appendDisc(BufferBuilder bb, Matrix4f pose, float cx, float cy,
                                   float radius, int color, int steps) {
        if (radius <= 0f) return;
        int r = (color >> 16) & 0xFF;
        int green = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int a = (color >> 24) & 0xFF;
        for (int i = 0; i < steps; i++) {
            double ang0 = Math.PI * 2 * i / steps;
            double ang1 = Math.PI * 2 * (i + 1) / steps;
            vertex(bb, pose, cx, cy, r, green, b, a);
            vertex(bb, pose, cx + (float) Math.cos(ang1) * radius, cy + (float) Math.sin(ang1) * radius, r, green, b, a);
            vertex(bb, pose, cx + (float) Math.cos(ang0) * radius, cy + (float) Math.sin(ang0) * radius, r, green, b, a);
        }
    }

    private static void appendRing(BufferBuilder bb, Matrix4f pose, int cx, int cy,
                                   float inner, float outer, int color, int steps) {
        if (outer <= inner || inner < 0f) return;
        int r = (color >> 16) & 0xFF;
        int green = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int a = (color >> 24) & 0xFF;
        double da = Math.PI * 2 / steps;
        for (int i = 0; i < steps; i++) {
            float ang0 = (float) (da * i);
            float ang1 = (float) (da * (i + 1));
            appendAnnularQuad(bb, pose, cx, cy, inner, outer, ang0, ang1, r, green, b, a);
        }
    }

    private static void appendRingSegment(BufferBuilder bb, Matrix4f pose, int cx, int cy,
                                          float inner, float outer, float a0, float a1, int color) {
        int r = (color >> 16) & 0xFF;
        int green = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        int a = (color >> 24) & 0xFF;
        float da = (a1 - a0) / RING_STEPS;
        for (int i = 0; i < RING_STEPS; i++) {
            float ang0 = a0 + da * i;
            float ang1 = ang0 + da;
            appendAnnularQuad(bb, pose, cx, cy, inner, outer, ang0, ang1, r, green, b, a);
        }
    }

    private static void appendBevelArc(BufferBuilder bb, Matrix4f pose, int cx, int cy,
                                       float r0, float r1, float a0, float a1,
                                       int topLeftColor, int bottomRightColor) {
        if (r1 <= r0) return;
        int midColor = blendColor(topLeftColor, bottomRightColor);
        int steps = Math.max(RING_STEPS, Mth.ceil((a1 - a0) / ((float) Math.PI * 2f) * 64f));
        float da = (a1 - a0) / steps;
        for (int i = 0; i < steps; i++) {
            float ang0 = a0 + da * i;
            float ang1 = ang0 + da;
            float mid = (ang0 + ang1) * 0.5f;
            float dot = (float) (Math.cos(mid) * LIGHT_X + Math.sin(mid) * LIGHT_Y);
            int color = dot > 0.18f ? topLeftColor : (dot < -0.18f ? bottomRightColor : midColor);
            int r = (color >> 16) & 0xFF;
            int green = (color >> 8) & 0xFF;
            int b = color & 0xFF;
            int a = (color >> 24) & 0xFF;
            appendAnnularQuad(bb, pose, cx, cy, r0, r1, ang0, ang1, r, green, b, a);
        }
    }

    private static void appendAnnularQuad(BufferBuilder bb, Matrix4f pose, int cx, int cy,
                                          float inner, float outer, float ang0, float ang1,
                                          int r, int green, int b, int a) {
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

    private static int blendColor(int c1, int c2) {
        int a = (((c1 >>> 24) & 0xFF) + ((c2 >>> 24) & 0xFF)) / 2;
        int r = (((c1 >> 16) & 0xFF) + ((c2 >> 16) & 0xFF)) / 2;
        int g = (((c1 >> 8) & 0xFF) + ((c2 >> 8) & 0xFF)) / 2;
        int b = ((c1 & 0xFF) + (c2 & 0xFF)) / 2;
        return (a << 24) | (r << 16) | (g << 8) | b;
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
