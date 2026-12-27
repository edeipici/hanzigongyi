package com.example.hanzigongyi.item;

import com.example.hanzigongyi.HanziGongyiMod;
import com.example.hanzigongyi.ModMappings;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

public class ModItems {
	public static final List<Item> HANZI_ITEMS = new ArrayList<>();

	/** 汉字专用创造模式标签栏 */
	public static CreativeModeTab HANZI_TAB;

	private static Item register(String id, Item item) {
		ResourceLocation key = ResourceLocation.fromNamespaceAndPath(
				HanziGongyiMod.MOD_ID, id
		);
		return Registry.register(BuiltInRegistries.ITEM, key, item);
	}

	public static void initialize() {
		// 1) 从 IDS_DATABASE 的键中取出所有汉字码点，逐个注册物品
		ModMappings.getHanziCodepoints().forEach(cp -> {
			String id = Integer.toHexString(cp);
			Item item = register(id, new HexUnicodeItem(new Item.Properties()));
			HANZI_ITEMS.add(item);
		});

		// 2) 注册自定义创造模式标签栏，内容即全部汉字物品
		HANZI_TAB = Registry.register(
				BuiltInRegistries.CREATIVE_MODE_TAB,
				ResourceLocation.fromNamespaceAndPath(HanziGongyiMod.MOD_ID, "hanzi"),
				FabricItemGroup.builder()
						.title(Component.translatable("itemGroup.hanzigongyi.hanzi"))
						.icon(() -> new ItemStack(
								HANZI_ITEMS.isEmpty() ? Items.AIR : HANZI_ITEMS.getFirst()
						))
						.displayItems((params, output) ->
								HANZI_ITEMS.forEach(output::accept))
						.build()
		);
	}
}