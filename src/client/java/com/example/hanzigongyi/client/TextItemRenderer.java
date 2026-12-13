package com.example.hanzigongyi.client;

import com.example.hanzigongyi.item.HexUnicodeItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3fc;
import org.jspecify.annotations.NonNull;

import java.util.function.Consumer;

public class TextItemRenderer implements SpecialModelRenderer<String> {

	// 1. 从 ItemStack 提取渲染参数（汉字字符串）
	@Nullable
	@Override
	public String extractArgument(ItemStack stack) {
		return HexUnicodeItem.resolveCharacter(stack.getItem());
	}

	// 2. 向 SubmitNodeCollector 提交文本节点，不再直接绘制
	@Override
	public void submit(@Nullable String text, @NonNull PoseStack poseStack,
                       @NonNull SubmitNodeCollector collector, int lightCoords, int overlayCoords,
                       boolean hasFoil, int outlineColor) {
		if (text == null) text = "?";

		Font font = Minecraft.getInstance().font;
		float textWidth = font.width(text);
		float x = -textWidth / 2.0f;
		float y = -font.lineHeight / 2.0f;

		// 统一把 String 转成 FormattedCharSequence，避免重复构造
		FormattedCharSequence fcs = Component.literal(text).getVisualOrderText();

		// 正面
		poseStack.pushPose();
		poseStack.translate(0.46875, 0.5, 0.5);
		poseStack.scale(-0.0625f, -0.0625f, 0.0625f);
		poseStack.pushPose();
		poseStack.translate(0.375, 0.375, 0.125);
		collector.submitText(
				poseStack, x, y, fcs, false,
				Font.DisplayMode.POLYGON_OFFSET, lightCoords,
				0xFF000000, 0, 0
		);
		poseStack.popPose();
		collector.submitText(
				poseStack, x, y, fcs, false,
				Font.DisplayMode.POLYGON_OFFSET, lightCoords,
				0xFFFFFFFF, 0, 0
		);
		poseStack.popPose();

		// 背面
		poseStack.pushPose();
		poseStack.translate(0.53125, 0.5, 0.5);
		poseStack.mulPose(Axis.YP.rotationDegrees(180));
		poseStack.scale(-0.0625f, -0.0625f, 0.0625f);
		poseStack.pushPose();
		poseStack.translate(0.375, 0.375, 0.125);
		collector.submitText(
				poseStack, x, y, fcs, false,
				Font.DisplayMode.POLYGON_OFFSET, lightCoords,
				0xFF000000, 0, 0
		);
		poseStack.popPose();
		collector.submitText(
				poseStack, x, y, fcs, false,
				Font.DisplayMode.POLYGON_OFFSET, lightCoords,
				0xFFFFFFFF, 0, 0
		);
		poseStack.popPose();
	}

	// 3. 报告模型的包围盒，供物品栏/手持时的剔除判断使用
	@Override
	public void getExtents(Consumer<Vector3fc> output) {
		output.accept(new org.joml.Vector3f(0, 0, 0));
		output.accept(new org.joml.Vector3f(1, 1, 1));
	}

	// 4. Unbaked：JSON 配置入口
	public static class Unbaked implements SpecialModelRenderer.Unbaked<String> {
		public static final Unbaked INSTANCE = new Unbaked();
		public static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(INSTANCE);

		@Override
		public @NonNull MapCodec<Unbaked> type() {
			return MAP_CODEC;
		}

		@Override
		public SpecialModelRenderer<String> bake(@NonNull BakingContext context) {
			return new TextItemRenderer();  // TextItemRenderer 实现了 SpecialModelRenderer<String>
		}
	}
}