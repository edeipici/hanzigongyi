package com.example.hanzigongyi.mixin;

import com.example.hanzigongyi.ModMappings;
import com.example.hanzigongyi.ModRecipes;
import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Mixin(RecipeManager.class)
public class RecipeManagerMixin {

    @Shadow
    private Multimap<RecipeType<?>, RecipeHolder<?>> byType;

    @Shadow
    private Map<ResourceLocation, RecipeHolder<?>> byName;

    @Inject(method = "apply*", at = @At("RETURN"))
    private void hanzi$filterAndInjectRecipes(@Coerce Object o,
                                              ResourceManager resourceManager,
                                              ProfilerFiller profilerFiller,
                                              CallbackInfo ci) {
        // ===== 第一步：收集需要移除的原版合成配方 =====
        // 只移除命名空间为 minecraft 且属于合成配方类型的条目，
        // 不误伤模组 / 数据包提供的同输出配方。
        Set<RecipeHolder<?>> toRemove = new HashSet<>();
        for (Map.Entry<String, String> entry : ModMappings.VANILLA_TO_HANZI.entrySet()) {
            String vanillaId = entry.getKey();
            ResourceLocation outputId = ResourceLocation.tryParse(vanillaId);
            if (outputId == null) {
                continue;
            }
            Item outputItem = BuiltInRegistries.ITEM.get(outputId);
            if (outputItem == Items.AIR) {
                continue;
            }

            for (RecipeHolder<?> holder : this.byType.get(RecipeType.CRAFTING)) {
                if (holder.id().getNamespace().equals("minecraft")) {
                    toRemove.add(holder);
                }
            }
        }

        // ===== 第二步：基于过滤后的条目重建 byType / byName =====
        ImmutableMultimap.Builder<RecipeType<?>, RecipeHolder<?>> byTypeBuilder = ImmutableMultimap.builder();
        for (Map.Entry<RecipeType<?>, RecipeHolder<?>> entry : this.byType.entries()) {
            if (!toRemove.contains(entry.getValue())) {
                byTypeBuilder.put(entry.getKey(), entry.getValue());
            }
        }

        ImmutableMap.Builder<ResourceLocation, RecipeHolder<?>> byNameBuilder = ImmutableMap.builder();
        Set<ResourceLocation> seenIds = new HashSet<>();
        for (Map.Entry<ResourceLocation, RecipeHolder<?>> entry : this.byName.entrySet()) {
            if (!toRemove.contains(entry.getValue())) {
                byNameBuilder.put(entry.getKey(), entry.getValue());
                seenIds.add(entry.getKey());
            }
        }

        // ===== 第三步：把 ModRecipes 生成的配方写入，跳过 ID 冲突 =====
        for (RecipeHolder<?> holder : ModRecipes.generateAll()) {
            // ImmutableMap.Builder 遇到重复 key 会抛异常，这里主动跳过
            if (!seenIds.add(holder.id())) {
                continue;
            }
            byTypeBuilder.put(holder.value().getType(), holder);
            byNameBuilder.put(holder.id(), holder);
        }

        // ===== 最终写回 =====
        this.byType = byTypeBuilder.build();
        this.byName = byNameBuilder.build();
    }
}