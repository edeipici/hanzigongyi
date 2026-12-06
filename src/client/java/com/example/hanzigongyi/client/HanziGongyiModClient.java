package com.example.hanzigongyi.client;

import com.example.hanzigongyi.HanziGongyiMod;
import com.example.hanzigongyi.item.HexUnicodeItem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

public class HanziGongyiModClient implements ClientModInitializer {

	@Override
	public void onInitializeClient() {
		// 1. 为所有 HexUnicodeItem 统一挂载动态文字渲染器
		TextItemRenderer renderer = new TextItemRenderer();
		for (Item item : BuiltInRegistries.ITEM) {
			if (item instanceof HexUnicodeItem) {
				BuiltinItemRendererRegistry.INSTANCE.register(item, renderer);
			}
		}

		// 2. 动态生成物品模型
		ModelLoadingPlugin.register(context -> context.resolveModel().register(resolverCtx -> {
            ResourceLocation id = resolverCtx.id();
            if (!id.getNamespace().equals(HanziGongyiMod.MOD_ID)) return null;

            String path = id.getPath();
            if (!path.startsWith("item/")) return null;

            ResourceLocation itemId = ResourceLocation.fromNamespaceAndPath(
                    id.getNamespace(), path.substring("item/".length()));
            Item item = BuiltInRegistries.ITEM.get(itemId);

            if (item instanceof HexUnicodeItem) {
                return BlockModel.fromString("{\"parent\":\"builtin/entity\"}");
            }
            return null;
        }));
	}
}