package com.example.hanzigongyi;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ModItems {
	public static final List<Item> HANZI_ITEMS = new ArrayList<>();

	/** 原版物品 ID → 中文名称（来自 items.json） */
	public static final Map<String, String> VANILLA_TO_HANZI = new LinkedHashMap<>();

	private static Item register(String id, Item item) {
		ResourceLocation key = ResourceLocation.fromNamespaceAndPath(
				HanziGongyiMod.MOD_ID, id
		);
		return Registry.register(BuiltInRegistries.ITEM, key, item);
	}

	public static void initialize() {
		try (InputStream in = ModItems.class.getResourceAsStream("/items.json")) {
			if (in == null) {
				throw new IllegalStateException("找不到 /items.json");
			}

			JsonObject root = JsonParser
					.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
					.getAsJsonObject();

			// 保存映射关系，供配方注册使用
			root.entrySet().forEach(entry ->
					VANILLA_TO_HANZI.put(entry.getKey(), entry.getValue().getAsString())
			);

			root.entrySet().stream()
					.map(entry -> entry.getValue().getAsString())
					.flatMapToInt(String::codePoints)
					.filter(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN)
					.distinct()
					.sorted()
					.forEach(cp -> {
						String id = Integer.toHexString(cp);
						Item item = register(id, new HexUnicodeItem(new Item.Properties()));
						HANZI_ITEMS.add(item);
					});
		} catch (Exception e) {
			throw new RuntimeException("注册汉字物品失败", e);
		}

		ItemGroupEvents.modifyEntriesEvent(CreativeModeTabs.FOOD_AND_DRINKS)
				.register(entries -> HANZI_ITEMS.forEach(entries::accept));
	}
}