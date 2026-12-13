package com.example.hanzigongyi.client;

import com.example.hanzigongyi.item.HexUnicodeItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

/**
 * 把 ItemStack 的显示名当作文字渲染进 16x16 的物品槽位。
 *
 * <p>对于 {@link HexUnicodeItem}，优先通过 {@link HexUnicodeItem#hexToUnicode(String)}
 * 从注册 ID 路径直接解析字符，避免铁砧自定义命名等 HOVER_NAME 组件覆盖掉十六进制字符；
 * 非 HexUnicodeItem 或解析失败时，回退到 {@link ItemStack#getHoverName()}。</p>
 */
public final class ItemNameTextRenderer {
    /** 原版物品槽位边长（GUI 逻辑像素）。 */
    public static final int SLOT_SIZE = 16;
    /** 低于这个缩放比例文字已不可读，改为截断加省略号。 */
    public static final float MIN_SCALE = 0.35F;
    private static final String ELLIPSIS = "\u2026"; // …
    private static final int WHITE = 0xFFFFFF;

    private ItemNameTextRenderer() {
    }

    /**
     * 在槽位 (x, y) 内居中渲染物品名文字。
     * 超出槽位的部分会被 scissor 裁剪，不会遮挡相邻槽位。
     */
    public static void renderNameText(GuiGraphicsExtractor gui, ItemStack stack, int x, int y) {
        Font font = Minecraft.getInstance().font;
        Component hoverName = stack.getHoverName();

        // 名字来源：HexUnicodeItem 走 hexToUnicode，否则回退到 getHoverName
        String name = resolveName(stack, hoverName).trim();
        if (name.isEmpty()) {
            return; // 名称为空时什么都不画（宁可留空槽位，也不显示注册 ID）
        }

        String display = truncateToFit(font, name);
        float textWidth = Math.max(1.0F, font.width(display));
        // 水平、垂直都缩放到能装进槽位；不放大（scale 上限 1），保证字面清晰
        float scale = Math.min(1.0F,
                Math.min(SLOT_SIZE / textWidth, SLOT_SIZE / (float) font.lineHeight));

        int color = resolveColor(hoverName);

        // 先把裁剪区限制在本槽位（用未缩放的 GUI 坐标，enableScissor 内部会按当前 pose 变换）
        gui.enableScissor(x, y, x + SLOT_SIZE, y + SLOT_SIZE);
        try {
            Matrix3x2fStack pose = gui.pose();
            pose.pushMatrix();
            pose.translate(x + (SLOT_SIZE - textWidth * scale) * 0.5F,
                    y + (SLOT_SIZE - font.lineHeight * scale) * 0.5F);
            pose.scale(scale, scale);
            // 最后一个参数 = 阴影（与原版 GUI 文字一致的观感）
            gui.text(font, display, 0, 0, color, true);
            pose.popMatrix();
        } finally {
            gui.disableScissor();
        }
    }

    /**
     * 解析物品的显示名。
     * 对 {@link HexUnicodeItem}：直接通过注册 ID 路径 + hexToUnicode 解析字符
     * （不受铁砧自定义命名影响）；其余情况以及解析失败时，使用 getHoverName。
     */
    private static String resolveName(ItemStack stack, Component fallback) {
        if (stack.isEmpty()) {
            return "";
        }
        Item item = stack.getItem();
        if (item instanceof HexUnicodeItem) {
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            String character = HexUnicodeItem.hexToUnicode(id.getPath());
            if (character != null) {
                return character;
            }
        }
        return fallback.getString();
    }

    /**
     * 若整段名字在 MIN_SCALE 下仍放不下槽位，则按码点逐个截断并加“…”。
     * 极端情况下（单个字符都放不下）退化为只保留第一个码点，之后由调用方继续缩小缩放。
     */
    private static String truncateToFit(Font font, String name) {
        float maxReadableWidth = SLOT_SIZE / MIN_SCALE;
        if (font.width(name) <= maxReadableWidth) {
            return name;
        }
        StringBuilder kept = new StringBuilder();
        int i = 0;
        int n = name.length();
        while (i < n) {
            int codePoint = name.codePointAt(i);
            String trial = kept + new String(Character.toChars(codePoint)) + ELLIPSIS;
            if (font.width(trial) > maxReadableWidth) {
                break;
            }
            kept.appendCodePoint(codePoint);
            i += Character.charCount(codePoint);
        }
        if (kept.isEmpty()) {
            return name.substring(0, Character.charCount(name.codePointAt(0)));
        }
        return kept + ELLIPSIS;
    }

    /** 名字组件自带颜色（自定义命名、地图色等）时跟随它，否则用白色（暗色槽位背景上可读）。 */
    private static int resolveColor(Component hoverName) {
        TextColor styleColor = hoverName.getStyle().getColor();
        int rgb = styleColor != null ? styleColor.getValue() : WHITE;
        return 0xFF000000 | rgb; // 强制不透明，text() 会跳过 alpha=0 的颜色
    }
}