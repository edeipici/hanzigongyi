package com.example.hanzigongyi.item;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;

public class HexUnicodeItem extends Item {

	public HexUnicodeItem(Properties properties) {
		super(properties);
	}

	@Override
	public @NotNull Component getName(ItemStack stack) {
		String character = resolveCharacter(stack.getItem());
		return character != null ? Component.literal(character) : super.getName(stack);
	}

	/** 从注册 ID 反向解析字符；不依赖 Language，服务端/客户端结果一致。 */
	public static String resolveCharacter(Item item) {
		ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
		return hexToUnicode(id.getPath());
	}

	/** 十六进制 Unicode 码点 → 字符串；非法输入返回 null。 */
	public static String hexToUnicode(String hex) {
		try {
			int codePoint = Integer.parseInt(hex, 16);
			if (!Character.isValidCodePoint(codePoint)) return null;
			return new String(Character.toChars(codePoint));
		} catch (NumberFormatException e) {
			return null;
		}
	}
}