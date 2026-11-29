package com.example.hanzigongyi;

import com.mojang.logging.LogUtils;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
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
					.distinct()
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

	// ===== 拆解配方：原版物品或汉字物品 → 带 hanzi_source 标记的知识之书 =====
	private static List<RecipeHolder<?>> generateDisassembleRecipes() {
		List<RecipeHolder<?>> recipes = new ArrayList<>();

		for (Map.Entry<String, String> entry : ModMappings.VANILLA_TO_HANZI.entrySet()) {
			String vanillaId = entry.getKey();
			String hanziString = entry.getValue();

			int[] codePoints = hanziString.codePoints()
					.filter(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN)
					.distinct()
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

			ItemStack bookStack = new ItemStack(Items.KNOWLEDGE_BOOK);
			CompoundTag tag = new CompoundTag();
			tag.putString("hanzi_source", vanillaId);
			bookStack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));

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
			ResourceLocation hanziId = ResourceLocation.fromNamespaceAndPath(
					HanziGongyiMod.MOD_ID, hex
			);

			Item hanziItem = BuiltInRegistries.ITEM.get(hanziId);
			if (hanziItem == Items.AIR) {
				LOGGER.warn("[hanzi_gongyi] 拆解配方跳过：汉字物品 {} 未注册", hanziId);
				continue;
			}

			// 输出：知识之书，用自定义数据标记"来源汉字"
			ItemStack bookStack = new ItemStack(Items.KNOWLEDGE_BOOK);
			CompoundTag tag = new CompoundTag();
			// hanzi_codepoint：与汉字物品 ID 一致的十六进制码点，便于程序反查
			tag.putString("hanzi_codepoint", hex);
			bookStack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));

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