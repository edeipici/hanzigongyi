package com.example.hanzigongyi.mixin;

import com.example.hanzigongyi.ModMappings;
import com.example.hanzigongyi.ModRecipes;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeMap;
import net.minecraft.world.item.crafting.RecipeType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Mixin(RecipeManager.class)
public class RecipeManagerMixin {

    // 1.21.2+ 唯一的配方存储字段，替代原有的 byType / byName
    @Shadow
    private RecipeMap recipes;
    @Final
    @Shadow
    private HolderLookup.Provider registries;  // 新增：Shadow RecipeManager 的私有字段

    @Inject(method = "apply*", at = @At("RETURN"))
    private void hanzi$filterAndInjectRecipes(@Coerce Object recipeMapArg,
                                              ResourceManager resourceManager,
                                              ProfilerFiller profilerFiller,
                                              CallbackInfo ci) {
        // ===== 第一步：收集需要移除的原版合成配方 =====
        // 保持原逻辑语义：VANILLA_TO_HANZI 非空时，移除所有 minecraft 命名空间的合成配方
        Set<RecipeHolder<?>> toRemove = new HashSet<>();
        if (!ModMappings.VANILLA_TO_HANZI.isEmpty()) {
            for (RecipeHolder<?> holder : this.recipes.values()) {
                if (holder.value().getType() == RecipeType.CRAFTING
                        && holder.id().identifier().getNamespace().equals("minecraft")) {
                    toRemove.add(holder);
                }
            }
        }

        // ===== 第二步：基于过滤后的剩余配方重建列表 =====
        List<RecipeHolder<?>> rebuilt = new ArrayList<>(this.recipes.values().size());
        for (RecipeHolder<?> holder : this.recipes.values()) {
            if (!toRemove.contains(holder)) {
                rebuilt.add(holder);
            }
        }

        // ===== 第三步：注入 ModRecipes 生成的配方，按 ResourceKey 去重 =====
        Set<ResourceKey<Recipe<?>>> seenKeys = new HashSet<>();
        for (RecipeHolder<?> h : rebuilt) {
            seenKeys.add(h.id());
        }
        // 把 registries 传给 ModRecipes.generateAll
        for (RecipeHolder<?> holder : ModRecipes.generateAll(this.registries)) {
            if (seenKeys.add(holder.id())) {
                rebuilt.add(holder);
            }
        }

        this.recipes = RecipeMap.create(rebuilt);
    }
}