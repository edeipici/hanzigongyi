package com.example.hanzigongyi.client;

import com.example.hanzigongyi.item.HexUnicodeItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public class TextItemRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {

	@Override
	public void render(ItemStack stack, ItemDisplayContext mode, PoseStack poseStack,
	                   MultiBufferSource bufferSource, int light, int overlay) {
		String text = HexUnicodeItem.resolveCharacter(stack.getItem());
		if (text == null) text = "?";

		Minecraft minecraft = Minecraft.getInstance();
		Font font = minecraft.font;

		float textWidth = font.width(text);
		float x = -textWidth / 2.0f;
		float y = -font.lineHeight / 2.0f;


		// 正面
		poseStack.pushPose();
		poseStack.translate(0.46875, 0.5, 0.5);
		poseStack.scale(-0.0625f, -0.0625f, 0.0625f);
		poseStack.pushPose();
		poseStack.translate(0.375, 0.375, 0.125);
		font.drawInBatch(
				text, x, y, 0xFF000000, false,
				poseStack.last().pose(), bufferSource,
				Font.DisplayMode.POLYGON_OFFSET, 0, light
		);
		poseStack.popPose();
		font.drawInBatch(
				text, x, y, 0xFFFFFFFF, false,
				poseStack.last().pose(), bufferSource,
				Font.DisplayMode.POLYGON_OFFSET, 0, light
		);
		poseStack.popPose();

		// 背面
		poseStack.pushPose();
		poseStack.translate(0.53125, 0.5, 0.5);
		poseStack.mulPose(Axis.YP.rotationDegrees(180));
		poseStack.scale(-0.0625f, -0.0625f, 0.0625f);
		poseStack.pushPose();
		poseStack.translate(0.375, 0.375, 0.125);
		font.drawInBatch(
				text, x, y, 0xFF000000, false,
				poseStack.last().pose(), bufferSource,
				Font.DisplayMode.POLYGON_OFFSET, 0, light
		);
		poseStack.popPose();
		font.drawInBatch(
				text, x, y, 0xFFFFFFFF, false,
				poseStack.last().pose(), bufferSource,
				Font.DisplayMode.POLYGON_OFFSET, 0, light
		);

		poseStack.popPose();
	}

}