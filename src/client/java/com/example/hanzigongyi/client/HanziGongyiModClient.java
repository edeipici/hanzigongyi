package com.example.hanzigongyi.client;

import com.example.hanzigongyi.network.HanziRequestPayload;
import com.example.hanzigongyi.network.HanziResponsePayload;
import com.example.hanzigongyi.HanziGongyiMod;
import com.example.hanzigongyi.HexUnicodeItem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.resources.language.ClientLanguage;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.Item;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class HanziGongyiModClient implements ClientModInitializer {

	@Override
	public void onInitializeClient() {
//
//		ClientPlayNetworking.registerGlobalReceiver(
//				HanziRequestPayload.TYPE,
//				(payload, context) -> {
//					ResourceManager resourceManager;
//					try (Minecraft client = context.client()) {
//						resourceManager = client.getResourceManager();
//					}
//
//					// 1. 构建中文语言代码列表
//					List<String> languageCodes = List.of("zh_cn");
//
//					// 2. 加载一个独立的“中文语言”实例（不触碰全局 I18n）
//					ClientLanguage zhLanguage = ClientLanguage.loadFrom(
//							resourceManager,
//							languageCodes,
//							false // 中文习惯从左到右，false
//					);
//
//					// 3. 使用这个独立实例解析物品名称
//					Map<String, String> result = new LinkedHashMap<>();
//					for (Item item : BuiltInRegistries.ITEM) {
//						String key = item.getDescriptionId();
//						// 从中文语言实例中获取翻译，而非全局 I18n
//						String name = zhLanguage.getOrDefault(key, key);
//						result.put(key, name);
//					}
//
//					// 同时更新本地缓存，供 HanziItem#getName 使用
//					HanziSyncData.update(result);
//
//					// 4. 回传给服务端
//					ClientPlayNetworking.send(new HanziResponsePayload(result));
//				}
//		);
		// 1. 为所有 HexUnicodeItem 统一挂载动态文字渲染器
		TextItemRenderer renderer = new TextItemRenderer();
		for (Item item : BuiltInRegistries.ITEM) {
			if (item instanceof HexUnicodeItem) {
				BuiltinItemRendererRegistry.INSTANCE.register(item, renderer);
			}
		}

		// 2. 动态生成物品模型
		ModelLoadingPlugin.register(context -> {
			context.resolveModel().register(resolverCtx -> {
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
			});
		});
	}
}