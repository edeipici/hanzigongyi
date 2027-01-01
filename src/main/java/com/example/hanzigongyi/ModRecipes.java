package com.example.hanzigongyi;

import com.mojang.logging.LogUtils;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;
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

	public static List<RecipeHolder<?>> generateAll(HolderLookup.Provider registryLookup) {
		// 手动绑定数据组件，避免 "Components not bound yet"
		BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registryLookup)
				.forEach(DataComponentInitializers.PendingComponents::apply);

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

			Identifier outputId = Identifier.tryParse(vanillaId);
			if (outputId == null) {
				continue;
			}

			Item outputItem = BuiltInRegistries.ITEM.getValue(outputId);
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
				Identifier hanziId = Identifier.fromNamespaceAndPath(
						HanziGongyiMod.MOD_ID, hex
				);
				Item hanziItem = BuiltInRegistries.ITEM.getValue(hanziId);
				if (hanziItem == Items.AIR) {
					LOGGER.warn("[hanzigongyi] 未找到汉字物品 {}（汉字 {}），配方跳过",
							hanziId, new String(Character.toChars(cp)));
					allResolved = false;
					break;
				}
				ingredients.add(Ingredient.of(hanziItem));
			}
			if (!allResolved) {
				continue;
			}

			Identifier recipeLocation = Identifier.fromNamespaceAndPath(
					HanziGongyiMod.MOD_ID,
					"craft_" + vanillaId.replace(':', '_').replace('/', '_')
			);

			// CommonInfo 只接收 boolean 类型的 showNotification，通常设为 true
			Recipe.CommonInfo commonInfo = new Recipe.CommonInfo(true);

			// group 字符串现在作为 CraftingBookInfo 的第二个参数
			// 第一个参数是 CraftingBookCategory
			CraftingRecipe.CraftingBookInfo bookInfo = new CraftingRecipe.CraftingBookInfo(
					CraftingBookCategory.MISC,
					"hanzigongyi:" + vanillaId // group 在这里传入
			);

			ItemStackTemplate resultTemplate = ItemStackTemplate.fromNonEmptyStack(resultStack);

			ShapelessRecipe recipe = new ShapelessRecipe(
					commonInfo,       // 1. Recipe.CommonInfo
					bookInfo,         // 2. CraftingRecipe.CraftingBookInfo
					resultTemplate,   // 3. ItemStackTemplate 结果
					ingredients       // 4. 原料列表 (保持不变)
			);

			// 将其转换为 ResourceKey<Recipe<?>>
			ResourceKey<Recipe<?>> recipeKey = ResourceKey.create(Registries.RECIPE, recipeLocation);

			// 使用 recipeKey 构建 RecipeHolder
			recipes.add(new RecipeHolder<>(recipeKey, recipe));
		}

		return recipes;
	}
	// ===== IDS 合成配方：IDS 组件汉字物品 → 原汉字物品 / 单字名原版物品 =====
	private static List<RecipeHolder<?>> generateIdsCraftingRecipes() {
		List<RecipeHolder<?>> recipes = new ArrayList<>();

		for (int targetCp : ModMappings.getHanziCodepoints()) {
			String hanziKey = new String(Character.toChars(targetCp));

			if (!ModMappings.IDS_DATABASE.has(hanziKey)) {
				continue;
			}

			String componentString;
			try {
				componentString = ModMappings.IDS_DATABASE.get(hanziKey).getAsString();
			} catch (Exception e) {
				continue;
			}
			if (componentString == null || componentString.isEmpty()) {
				continue;
			}

			int[] componentCps = componentString.codePoints().toArray();

			if (componentCps.length == 0 || componentCps.length > 9) {
				continue;
			}

			NonNullList<Ingredient> baseIngredients = NonNullList.create();
			boolean allResolved = true;
			for (int cp : componentCps) {
				Identifier componentId = Identifier.fromNamespaceAndPath(
						HanziGongyiMod.MOD_ID, Integer.toHexString(cp)
				);
				Item componentItem = BuiltInRegistries.ITEM.getValue(componentId);
				if (componentItem == Items.AIR) {
					allResolved = false;
					break;
				}
				baseIngredients.add(Ingredient.of(componentItem));
			}
			if (!allResolved) {
				continue;
			}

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
				for (String vanillaId : singleCharVanillaIds) {
					Identifier outputId = Identifier.tryParse(vanillaId);
					if (outputId == null) {
						continue;
					}
					Item outputItem = BuiltInRegistries.ITEM.getValue(outputId);
					if (outputItem == Items.AIR) {
						continue;
					}
					ItemStack resultStack = new ItemStack(outputItem);
					if (resultStack.isEmpty()) {
						continue;
					}

					NonNullList<Ingredient> ingredients = NonNullList.create();
					ingredients.addAll(baseIngredients);

					Identifier recipeLocation = Identifier.fromNamespaceAndPath(
							HanziGongyiMod.MOD_ID,
							"ids_craft_vanilla_" + vanillaId.replace(':', '_').replace('/', '_')
					);

					Recipe.CommonInfo commonInfo = new Recipe.CommonInfo(true);
					CraftingRecipe.CraftingBookInfo bookInfo = new CraftingRecipe.CraftingBookInfo(
							CraftingBookCategory.MISC,
							"hanzi_gongyi_ids_vanilla"
					);
					ItemStackTemplate resultTemplate = ItemStackTemplate.fromNonEmptyStack(resultStack);

					ShapelessRecipe recipe = new ShapelessRecipe(
							commonInfo,
							bookInfo,
							resultTemplate,
							ingredients
					);

					ResourceKey<Recipe<?>> recipeKey = ResourceKey.create(Registries.RECIPE, recipeLocation);

					recipes.add(new RecipeHolder<>(recipeKey, recipe));
				}
			} else {
				// === 分支 B：默认行为，用 IDS 合成汉字物品 ===
				Identifier resultHanziId = Identifier.fromNamespaceAndPath(
						HanziGongyiMod.MOD_ID, Integer.toHexString(targetCp)
				);
				Item resultItem = BuiltInRegistries.ITEM.getValue(resultHanziId);
				if (resultItem == Items.AIR) {
					continue;
				}
				ItemStack resultStack = new ItemStack(resultItem);
				if (resultStack.isEmpty()) {
					continue;
				}

				Identifier recipeLocation = Identifier.fromNamespaceAndPath(
						HanziGongyiMod.MOD_ID,
						"ids_craft_" + Integer.toHexString(targetCp)
				);

				Recipe.CommonInfo commonInfo = new Recipe.CommonInfo(true);
				CraftingRecipe.CraftingBookInfo bookInfo = new CraftingRecipe.CraftingBookInfo(
						CraftingBookCategory.MISC,
						"hanzi_gongyi_ids"
				);
				ItemStackTemplate resultTemplate = ItemStackTemplate.fromNonEmptyStack(resultStack);

				ShapelessRecipe recipe = new ShapelessRecipe(
						commonInfo,
						bookInfo,
						resultTemplate,
						baseIngredients
				);

				ResourceKey<Recipe<?>> recipeKey = ResourceKey.create(Registries.RECIPE, recipeLocation);

				recipes.add(new RecipeHolder<>(recipeKey, recipe));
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

			int[] codePoints = hanziString.codePoints().toArray();
			if (codePoints.length == 0) {
				continue;
			}

			Identifier inputId = Identifier.tryParse(vanillaId);
			if (inputId == null) {
				continue;
			}

			Item inputItem = BuiltInRegistries.ITEM.getValue(inputId);
			if (inputItem == Items.AIR) {
				continue;
			}

			CompoundTag tag = new CompoundTag();
			tag.putString("hanzi_source", vanillaId);
			ItemStack bookStack = createDisassemblyBook(tag);
			if (bookStack.isEmpty()) {
				continue;
			}

			NonNullList<Ingredient> ingredients = NonNullList.create();
			ingredients.add(Ingredient.of(inputItem));

			Identifier recipeLocation = Identifier.fromNamespaceAndPath(
					HanziGongyiMod.MOD_ID,
					"disassemble_" + vanillaId.replace(':', '_').replace('/', '_')
			);

			Recipe.CommonInfo commonInfo = new Recipe.CommonInfo(true);
			CraftingRecipe.CraftingBookInfo bookInfo = new CraftingRecipe.CraftingBookInfo(
					CraftingBookCategory.MISC,
					"hanzi_gongyi_disassemble"
			);
			ItemStackTemplate resultTemplate = ItemStackTemplate.fromNonEmptyStack(bookStack);

			ShapelessRecipe recipe = new ShapelessRecipe(
					commonInfo,
					bookInfo,
					resultTemplate,
					ingredients
			);

			ResourceKey<Recipe<?>> recipeKey = ResourceKey.create(Registries.RECIPE, recipeLocation);

			recipes.add(new RecipeHolder<>(recipeKey, recipe));
		}

		// 遍历所有已注册的汉字物品
		for (int cp : ModMappings.getHanziCodepoints()) {
			String hex = Integer.toHexString(cp);

			String hanziKey = new String(Character.toChars(cp));
			if (!ModMappings.IDS_DATABASE.has(hanziKey)) {
				continue;
			}
			String componentString;
			try {
				componentString = ModMappings.IDS_DATABASE.get(hanziKey).getAsString();
			} catch (Exception e) {
				continue;
			}
			if (componentString == null || componentString.isEmpty()) {
				continue;
			}
			int componentCount = (int) componentString.codePoints().count();
			if (componentCount <= 1) {
				continue;
			}

			Identifier hanziId = Identifier.fromNamespaceAndPath(
					HanziGongyiMod.MOD_ID, hex
			);

			Item hanziItem = BuiltInRegistries.ITEM.getValue(hanziId);
			if (hanziItem == Items.AIR) {
				LOGGER.warn("[hanzigongyi] 拆解配方跳过：汉字物品 {} 未注册", hanziId);
				continue;
			}

			CompoundTag tag = new CompoundTag();
			tag.putString("hanzi_codepoint", hex);
			ItemStack bookStack = createDisassemblyBook(tag);
			if (bookStack.isEmpty()) {
				continue;
			}

			NonNullList<Ingredient> ingredients = NonNullList.create();
			ingredients.add(Ingredient.of(hanziItem));

			Identifier recipeLocation = Identifier.fromNamespaceAndPath(
					HanziGongyiMod.MOD_ID,
					"disassemble_hanzi_" + hex
			);

			Recipe.CommonInfo commonInfo = new Recipe.CommonInfo(true);
			CraftingRecipe.CraftingBookInfo bookInfo = new CraftingRecipe.CraftingBookInfo(
					CraftingBookCategory.MISC,
					"hanzi_gongyi_disassemble"
			);
			ItemStackTemplate resultTemplate = ItemStackTemplate.fromNonEmptyStack(bookStack);

			ShapelessRecipe recipe = new ShapelessRecipe(
					commonInfo,
					bookInfo,
					resultTemplate,
					ingredients
			);

			ResourceKey<Recipe<?>> recipeKey = ResourceKey.create(Registries.RECIPE, recipeLocation);

			recipes.add(new RecipeHolder<>(recipeKey, recipe));
		}

		return recipes;
	}
}