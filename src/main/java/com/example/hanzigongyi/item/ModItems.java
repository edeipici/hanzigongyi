package com.example.hanzigongyi.item;

import com.example.hanzigongyi.HanziGongyiMod;
import com.example.hanzigongyi.ModMappings;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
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
		Identifier key = Identifier.fromNamespaceAndPath(
				HanziGongyiMod.MOD_ID, id
		);
		return Registry.register(BuiltInRegistries.ITEM, key, item);
	}

	public static void initialize() {
		ModMappings.getHanziCodepoints().forEach(cp -> {
			String id = Integer.toHexString(cp);

			// 1. 创建注册键
			ResourceKey<Item> key = ResourceKey.create(
					Registries.ITEM,
					Identifier.fromNamespaceAndPath(HanziGongyiMod.MOD_ID, id)
			);

			// 2. 在 Properties 上设置物品 ID
			Item.Properties properties = new Item.Properties().setId(key);

			// 3. 用设置好 ID 的 Properties 创建物品
			Item item = register(id, new HexUnicodeItem(properties));
			HANZI_ITEMS.add(item);
		});

		// 2) 注册自定义创造模式标签栏，内容即全部汉字物品
		HANZI_TAB = Registry.register(
				BuiltInRegistries.CREATIVE_MODE_TAB,
				Identifier.fromNamespaceAndPath(HanziGongyiMod.MOD_ID, "hanzi"),
				FabricCreativeModeTab.builder()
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