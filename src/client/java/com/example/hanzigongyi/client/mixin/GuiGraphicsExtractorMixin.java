package com.example.hanzigongyi.client.mixin;

import com.example.hanzigongyi.HanziGongyiMod;
import com.example.hanzigongyi.client.ItemNameTextRenderer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsExtractorMixin {
    @Inject(
            method = "item(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/item/ItemStack;III)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void itemNameGlyphs$renderTextInsteadOfModel(
            LivingEntity owner, Level level, ItemStack itemStack,
            int x, int y, int seed, CallbackInfo ci
    ) {
        // 空槽或非本模组物品：一律交回原版渲染
        if (itemStack.isEmpty() || !isModItem(itemStack)) {
            return;
        }
        ci.cancel();
        ItemNameTextRenderer.renderNameText((GuiGraphicsExtractor) (Object) this, itemStack, x, y);
    }

    @Unique
    private static boolean isModItem(ItemStack stack) {
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return HanziGongyiMod.MOD_ID.equals(id.getNamespace());
    }
}