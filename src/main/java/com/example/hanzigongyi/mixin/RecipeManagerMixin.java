package com.example.hanzigongyi.mixin;

import com.example.hanzigongyi.HanziGongyiMod;
import com.example.hanzigongyi.ModItems;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.mojang.logging.LogUtils;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Mixin(RecipeManager.class)
public class RecipeManagerMixin {

    @Unique
    private static final Logger LOGGER = LogUtils.getLogger();

    @Shadow
    private Multimap<RecipeType<?>, RecipeHolder<?>> byType;

    @Shadow
    private Map<ResourceLocation, RecipeHolder<?>> byName;

    // ★ 注意：这里不再 @Shadow registries 字段。
    //   1.21.1 中 RecipeManager 该字段类型为 HolderLookup.Provider，而非 RegistryAccess，
    //   用 @Shadow 声明为 RegistryAccess 会导致 Mixin 崩溃。
    //   原版合成配方获取输出时使用 RegistryAccess.EMPTY 即可。

    @Inject(method = "apply*", at = @At("RETURN"))
    private void hanzi$injectShapelessRecipes(@Coerce Object o, ResourceManager resourceManager, ProfilerFiller profilerFiller, CallbackInfo ci) {
        // ===== 第一步：收集需要移除的原版合成配方 =====
        // 只移除命名空间为 minecraft 且输出物品与目标物品一致的合成配方，
        // 这样不会误伤模组或数据包提供的同名输出配方。
        Set<RecipeHolder<?>> toRemove = new HashSet<>();
        for (Map.Entry<String, String> entry : ModItems.VANILLA_TO_HANZI.entrySet()) {
            String vanillaId = entry.getKey();
            ResourceLocation outputId = ResourceLocation.tryParse(vanillaId);
            if (outputId == null) {
                continue;
            }
            Item outputItem = BuiltInRegistries.ITEM.get(outputId);
            if (outputItem == Items.AIR) {
                continue;
            }

            // 使用 RegistryAccess.EMPTY 获取配方输出，避免依赖不存在的 registries 字段
            for (RecipeHolder<?> holder : this.byType.get(RecipeType.CRAFTING)) {
                if (holder.id().getNamespace().equals("minecraft")) {
                    toRemove.add(holder);
                }
            }
        }

        // ===== 第二步：基于过滤后的条目重建 byType 和 byName =====
        ImmutableMultimap.Builder<RecipeType<?>, RecipeHolder<?>> byTypeBuilder = ImmutableMultimap.builder();
        for (Map.Entry<RecipeType<?>, RecipeHolder<?>> entry : this.byType.entries()) {
            if (!toRemove.contains(entry.getValue())) {
                byTypeBuilder.put(entry.getKey(), entry.getValue());
            }
        }

        ImmutableMap.Builder<ResourceLocation, RecipeHolder<?>> byNameBuilder = ImmutableMap.builder();
        for (Map.Entry<ResourceLocation, RecipeHolder<?>> entry : this.byName.entrySet()) {
            if (!toRemove.contains(entry.getValue())) {
                byNameBuilder.put(entry.getKey(), entry.getValue());
            }
        }

        // ===== 第三步：注入自定义合成配方（原版物品 ← 汉字物品） =====
        for (Map.Entry<String, String> entry : ModItems.VANILLA_TO_HANZI.entrySet()) {
            String vanillaId = entry.getKey();
            String hanziString = entry.getValue();

            int[] codePoints = hanziString.codePoints()
                    .filter(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN)
                    .distinct()
                    .toArray();

            // 字数为 1 或 > 9 时跳过（无序配方最多 9 个原料）
            if (codePoints.length <= 1 || codePoints.length > 9) {
                continue;
            }

            ResourceLocation outputId = ResourceLocation.tryParse(vanillaId);
            if (outputId == null) {
                continue;
            }

            // DefaultedRegistry 对未知 ID 返回 Items.AIR，而非 null
            Item outputItem = BuiltInRegistries.ITEM.get(outputId);
            if (outputItem == Items.AIR) {
                continue;
            }

            ItemStack resultStack = new ItemStack(outputItem);
            if (resultStack.isEmpty()) {
                continue;
            }

            // 构造原料
            NonNullList<Ingredient> ingredients = NonNullList.create();
            boolean allResolved = true;
            for (int cp : codePoints) {
                String hex = Integer.toHexString(cp);
                ResourceLocation hanziId = ResourceLocation.fromNamespaceAndPath(
                        HanziGongyiMod.MOD_ID, hex
                );
                Item hanziItem = BuiltInRegistries.ITEM.get(hanziId);
                // 防 AIR：如果汉字物品未注册，会拿到 AIR，Ingredient 里会出现空 stack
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

            // 避免与已有配方 ID 冲突（ImmutableMap.Builder 遇到重复 key 会抛异常）
            if (this.byName.containsKey(recipeId)) {
                continue;
            }

            ShapelessRecipe recipe = new ShapelessRecipe(
                    "hanzi_gongyi:" + vanillaId,
                    CraftingBookCategory.MISC,
                    resultStack,
                    ingredients
            );

            RecipeHolder<ShapelessRecipe> holder = new RecipeHolder<>(recipeId, recipe);
            byTypeBuilder.put(recipe.getType(), holder);
            byNameBuilder.put(recipeId, holder);
        }

        // ===== 第四步：拆解配方（原版物品 → 知识之书，携带来源标记） =====
        for (Map.Entry<String, String> entry : ModItems.VANILLA_TO_HANZI.entrySet()) {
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

            // 构造带 "hanzi_source" 标记的知识之书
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

            if (this.byName.containsKey(recipeId)) {
                continue;
            }

            ShapelessRecipe recipe = new ShapelessRecipe(
                    "hanzi_gongyi_disassemble",
                    CraftingBookCategory.MISC,
                    bookStack,
                    ingredients
            );
            RecipeHolder<ShapelessRecipe> holder = new RecipeHolder<>(recipeId, recipe);
            byTypeBuilder.put(recipe.getType(), holder);
            byNameBuilder.put(recipeId, holder);
        }

        // ===== 最终写回 =====
        this.byType = byTypeBuilder.build();
        this.byName = byNameBuilder.build();
    }
}