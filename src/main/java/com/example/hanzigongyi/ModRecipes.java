package com.example.hanzigongyi;

import com.mojang.logging.LogUtils;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.component.CustomData;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 负责构造所有需要动态注入的配方（不做任何 RecipeManager 私有字段访问）。
 * 由 {@code RecipeManagerMixin} 在 apply 后取出并注入。
 */
public final class ModRecipes {

	private static final Logger LOGGER = LogUtils.getLogger();

	private ModRecipes() {
	}

	/**
	 * 生成全部待注入配方（合成 + 拆解）。
	 * 每次 reload 时被调用一次，因此不做缓存，保证与当前注册表状态一致。
	 */
	public static List<RecipeHolder<?>> generateAll() {
		List<RecipeHolder<?>> result = new ArrayList<>();
		result.addAll(generateCraftingRecipes());
		result.addAll(generateIdsCraftingRecipes());
		result.addAll(generateDisassembleRecipes());
		return result;
	}

	// ===== 合成配方：汉字物品 → 原版物品 =====
	private static List<RecipeHolder<?>> generateCraftingRecipes() {
		List<RecipeHolder<?>> recipes = new ArrayList<>();

		for (Map.Entry<String, String> entry : ModMappings.VANILLA_TO_HANZI.entrySet()) {
			String vanillaId = entry.getKey();
			String hanziString = entry.getValue();

			int[] codePoints = hanziString.codePoints()
					.filter(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN)
					.toArray();

			// 单字无法通过"多个汉字合成原版物品"表达；>9 超出无序配方槽位
			if (codePoints.length <= 1 || codePoints.length > 9) {
				continue;
			}

			ResourceLocation outputId = ResourceLocation.tryParse(vanillaId);
			if (outputId == null) {
				continue;
			}

			Item outputItem = BuiltInRegistries.ITEM.get(outputId);
			if (outputItem == Items.AIR) {
				continue;
			}

			ItemStack resultStack = new ItemStack(outputItem);
			if (resultStack.isEmpty()) {
				continue;
			}

			NonNullList<Ingredient> ingredients = NonNullList.create();
			boolean allResolved = true;
			for (int cp : codePoints) {
				String hex = Integer.toHexString(cp);
				ResourceLocation hanziId = ResourceLocation.fromNamespaceAndPath(
						HanziGongyiMod.MOD_ID, hex
				);
				Item hanziItem = BuiltInRegistries.ITEM.get(hanziId);
				if (hanziItem == Items.AIR) {
					LOGGER.warn("[hanzi_gongyi] 未找到汉字物品 {}（汉字 {}），配方跳过",
							hanziId, new String(Character.toChars(cp)));
					allResolved = false;
					break;
				}
				ingredients.add(Ingredient.of(hanziItem));
			}
			if (!allResolved) {
				continue;
			}

			ResourceLocation recipeId = ResourceLocation.fromNamespaceAndPath(
					HanziGongyiMod.MOD_ID,
					"craft_" + vanillaId.replace(':', '_').replace('/', '_')
			);

			ShapelessRecipe recipe = new ShapelessRecipe(
					"hanzi_gongyi:" + vanillaId,
					CraftingBookCategory.MISC,
					resultStack,
					ingredients
			);

			recipes.add(new RecipeHolder<>(recipeId, recipe));
		}

		return recipes;
	}

	// ===== IDS 合成配方：IDS 组件汉字物品 → 原汉字物品 / 单字名原版物品 =====
	private static List<RecipeHolder<?>> generateIdsCraftingRecipes() {
		List<RecipeHolder<?>> recipes = new ArrayList<>();

		// 直接使用去重升序的 HANZI_CODEPOINTS 作为原（目标）汉字物品来源
		for (int targetCp : ModMappings.getHanziCodepoints()) {
			String hanziKey = new String(Character.toChars(targetCp));

			// IDS_DATABASE 中不存在该单字条目则跳过（多码点 key 不会被命中，等价于过滤掉）
			if (!ModMappings.IDS_DATABASE.has(hanziKey)) {
				continue;
			}

			String componentString;
			try {
				componentString = ModMappings.IDS_DATABASE.get(hanziKey).getAsString();
			} catch (Exception e) {
				continue;   // 值不是字符串，直接跳过
			}
			if (componentString == null || componentString.isEmpty()) {
				continue;   // 原 IDS 全为 IDC / ASCII，清理后为空
			}

			// 注意：不做 distinct，否则 "火火火" → "焱" 会退化
			int[] componentCps = componentString.codePoints()
					.toArray();

			// 过滤长度为 1 的 IDS（以及超出合成格的）
			if (componentCps.length <= 1 || componentCps.length > 9) {
				continue;
			}

			// 组件 → 汉字物品 Ingredient（基座，后面按分支复用）
			NonNullList<Ingredient> baseIngredients = NonNullList.create();
			boolean allResolved = true;
			for (int cp : componentCps) {
				ResourceLocation componentId = ResourceLocation.fromNamespaceAndPath(
						HanziGongyiMod.MOD_ID, Integer.toHexString(cp)
				);
				Item componentItem = BuiltInRegistries.ITEM.get(componentId);
				if (componentItem == Items.AIR) {
					// 任一组件缺失即整体跳过，避免产出不可完成的配方
					allResolved = false;
					break;
				}
				baseIngredients.add(Ingredient.of(componentItem));
			}
			if (!allResolved) {
				continue;
			}

			// 收集"中文名称恰为该单字"的原版物品 id（如 "剑" → minecraft:iron_sword 等）
			List<String> singleCharVanillaIds = new ArrayList<>();
			for (Map.Entry<String, String> entry : ModMappings.VANILLA_TO_HANZI.entrySet()) {
				String hanziName = entry.getValue();
				if (hanziName != null
						&& hanziName.codePointCount(0, hanziName.length()) == 1
						&& hanziName.equals(hanziKey)) {
					singleCharVanillaIds.add(entry.getKey());
				}
			}

			if (!singleCharVanillaIds.isEmpty()) {
				// === 分支 A：中文名为该单字的原版物品 ===
				// 跳过"用 IDS 合成该汉字物品"的配方，改为"用该字的 IDS 合成该原版物品"

				for (String vanillaId : singleCharVanillaIds) {
					ResourceLocation outputId = ResourceLocation.tryParse(vanillaId);
					if (outputId == null) {
						continue;
					}
					Item outputItem = BuiltInRegistries.ITEM.get(outputId);
					if (outputItem == Items.AIR) {
						continue;
					}
					ItemStack resultStack = new ItemStack(outputItem);
					if (resultStack.isEmpty()) {
						continue;
					}

					// 每个配方需要独立的 ingredients 列表（ShapelessRecipe 会持有它）
					NonNullList<Ingredient> ingredients = NonNullList.create();
					ingredients.addAll(baseIngredients);

					ResourceLocation recipeId = ResourceLocation.fromNamespaceAndPath(
							HanziGongyiMod.MOD_ID,
							"ids_craft_vanilla_" + vanillaId.replace(':', '_').replace('/', '_')
					);

					ShapelessRecipe recipe = new ShapelessRecipe(
							"hanzi_gongyi_ids_vanilla",
							CraftingBookCategory.MISC,
							resultStack,
							ingredients
					);

					recipes.add(new RecipeHolder<>(recipeId, recipe));
				}
			} else {
				// === 分支 B：默认行为，用 IDS 合成汉字物品 ===

				ResourceLocation resultHanziId = ResourceLocation.fromNamespaceAndPath(
						HanziGongyiMod.MOD_ID, Integer.toHexString(targetCp)
				);
				Item resultItem = BuiltInRegistries.ITEM.get(resultHanziId);
				if (resultItem == Items.AIR) {
					continue;   // 目标汉字未注册为物品（理论上不会，ModItems 按同一集合注册）
				}
				ItemStack resultStack = new ItemStack(resultItem);
				if (resultStack.isEmpty()) {
					continue;
				}

				ResourceLocation recipeId = ResourceLocation.fromNamespaceAndPath(
						HanziGongyiMod.MOD_ID,
						"ids_craft_" + Integer.toHexString(targetCp)
				);

				ShapelessRecipe recipe = new ShapelessRecipe(
						"hanzi_gongyi_ids",
						CraftingBookCategory.MISC,
						resultStack,
						baseIngredients
				);

				recipes.add(new RecipeHolder<>(recipeId, recipe));
			}
		}

		return recipes;
	}

	// ===== 拆解配方：原版物品或汉字物品 → 带标记的知识之书 =====
	private static ItemStack createDisassemblyBook(CompoundTag tag) {
		ItemStack bookStack = new ItemStack(Items.KNOWLEDGE_BOOK);
		bookStack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		bookStack.set(DataComponents.CUSTOM_NAME,
				Component.literal("§e分解").withStyle(style -> style.withItalic(false)));
		bookStack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
		return bookStack;
	}

	private static List<RecipeHolder<?>> generateDisassembleRecipes() {
		List<RecipeHolder<?>> recipes = new ArrayList<>();

		for (Map.Entry<String, String> entry : ModMappings.VANILLA_TO_HANZI.entrySet()) {
			String vanillaId = entry.getKey();
			String hanziString = entry.getValue();

			int[] codePoints = hanziString.codePoints()
					.toArray();
			if (codePoints.length == 0) {
				continue;
			}

			ResourceLocation inputId = ResourceLocation.tryParse(vanillaId);
			if (inputId == null) {
				continue;
			}

			Item inputItem = BuiltInRegistries.ITEM.get(inputId);
			if (inputItem == Items.AIR) {
				continue;
			}

			CompoundTag tag = new CompoundTag();
			tag.putString("hanzi_source", vanillaId);
			ItemStack bookStack = createDisassemblyBook(tag);

			NonNullList<Ingredient> ingredients = NonNullList.create();
			ingredients.add(Ingredient.of(inputItem));

			ResourceLocation recipeId = ResourceLocation.fromNamespaceAndPath(
					HanziGongyiMod.MOD_ID,
					"disassemble_" + vanillaId.replace(':', '_').replace('/', '_')
			);

			ShapelessRecipe recipe = new ShapelessRecipe(
					"hanzi_gongyi_disassemble",
					CraftingBookCategory.MISC,
					bookStack,
					ingredients
			);

			recipes.add(new RecipeHolder<>(recipeId, recipe));
		}


		// 遍历所有已注册的汉字物品（ModMappings 中已去重、升序）
		for (int cp : ModMappings.getHanziCodepoints()) {
			String hex = Integer.toHexString(cp);

			// 过滤 IDS 长度为 1（或缺失）的汉字：
			// 这类独体字没有可拆解的部件，合成侧也已跳过（无法反向合成），拆解配方无意义
			String hanziKey = new String(Character.toChars(cp));
			if (!ModMappings.IDS_DATABASE.has(hanziKey)) {
				continue;
			}
			String componentString;
			try {
				componentString = ModMappings.IDS_DATABASE.get(hanziKey).getAsString();
			} catch (Exception e) {
				continue;   // 值不是字符串，直接跳过
			}
			if (componentString == null || componentString.isEmpty()) {
				continue;   // 原 IDS 全为 IDC / ASCII，清理后为空
			}
			int componentCount = (int) componentString.codePoints()
					.count();
			if (componentCount <= 1) {
				continue;   // IDS 长度为 1，拆解无意义
			}

			ResourceLocation hanziId = ResourceLocation.fromNamespaceAndPath(
					HanziGongyiMod.MOD_ID, hex
			);

			Item hanziItem = BuiltInRegistries.ITEM.get(hanziId);
			if (hanziItem == Items.AIR) {
				LOGGER.warn("[hanzi_gongyi] 拆解配方跳过：汉字物品 {} 未注册", hanziId);
				continue;
			}

			// 输出：知识之书，用自定义数据标记"来源汉字"
			// hanzi_codepoint：与汉字物品 ID 一致的十六进制码点，便于程序反查
			CompoundTag tag = new CompoundTag();
			tag.putString("hanzi_codepoint", hex);
			ItemStack bookStack = createDisassemblyBook(tag);

			// 输入：对应的汉字物品
			NonNullList<Ingredient> ingredients = NonNullList.create();
			ingredients.add(Ingredient.of(hanziItem));

			ResourceLocation recipeId = ResourceLocation.fromNamespaceAndPath(
					HanziGongyiMod.MOD_ID,
					"disassemble_hanzi_" + hex
			);

			ShapelessRecipe recipe = new ShapelessRecipe(
					"hanzi_gongyi_disassemble",
					CraftingBookCategory.MISC,
					bookStack,
					ingredients
			);

			recipes.add(new RecipeHolder<>(recipeId, recipe));
		}

		return recipes;
	}
}