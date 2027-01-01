package com.example.hanzigongyi.client.mixin;

import com.example.hanzigongyi.client.ItemNameTextRenderer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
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
    private void renderTextInsteadOfModel(
            LivingEntity owner, Level level, ItemStack itemStack,
            int x, int y, int seed, CallbackInfo ci
    ) {
        // 空槽或非本模组物品：一律交回原版渲染
        if (!ItemNameTextRenderer.isModItem(itemStack)) {
            return;
        }
        ci.cancel();
        ItemNameTextRenderer.renderNameText((GuiGraphicsExtractor) (Object) this, itemStack, x, y);
    }
}