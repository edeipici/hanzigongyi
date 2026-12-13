package com.example.hanzigongyi.client;

import com.example.hanzigongyi.HanziGongyiMod;
import com.example.hanzigongyi.item.HexUnicodeItem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelModifier;
import net.minecraft.client.renderer.special.SpecialModelRenderers;
import net.minecraft.client.renderer.item.SpecialModelWrapper;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;

public class HanziGongyiModClient implements ClientModInitializer {

    private static final Logger LOGGER = LoggerFactory.getLogger("hanzigongyi-client");

    private static final Identifier TEXT_ITEM_TYPE =
            Identifier.fromNamespaceAndPath(HanziGongyiMod.MOD_ID, "text_item");

    @Override
    public void onInitializeClient() {
//        // 1. 注册自定义 SpecialModelRenderer 类型 (保持不变)
//        SpecialModelRenderers.ID_MAPPER.put(
//                TEXT_ITEM_TYPE,
//                TextItemRenderer.Unbaked.MAP_CODEC
//        );
//
//        // 2. 动态替换物品模型
//        ModelLoadingPlugin.register(pluginContext -> {
//            pluginContext.modifyItemModelBeforeBake().register((currentModel, modifierContext) -> {
//                Identifier itemId = modifierContext.itemId();
//                Item item = BuiltInRegistries.ITEM.getValue(itemId);
//                if (!(item instanceof HexUnicodeItem)) {
//                    return currentModel;
//                }
//
//                // base 参数使用当前物品已加载的模型
//                // transformation 参数用 Optional.empty() 表示不附加额外变换
//                // specialModel 参数是你的渲染器
//                return new SpecialModelWrapper.Unbaked(
//                        // 注意：这里需要的是 Identifier，而不是 UnbakedModel。
//                        // 但 currentModel 是 ItemModel.Unbaked，并不直接包含 Identifier。
//                        // 你需要传入一个基础的模型 Identifier，例如：
//                        Identifier.withDefaultNamespace("builtin/generated"),
//                        Optional.empty(),
//                        TextItemRenderer.Unbaked.INSTANCE
//                );
//            });
//        });
    }
}