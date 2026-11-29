package com.example.hanzigongyi.mixin;

import com.example.hanzigongyi.HanziGongyiMod;
import com.example.hanzigongyi.ModItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuMixin {

    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void hanzi$uncraftKnowledgeBook(int slotId, int button, ClickType clickType, Player player, CallbackInfo ci) {
        // 仅处理合成菜单、服务端、合成输出槽
        if (!((AbstractContainerMenu) (Object) this instanceof CraftingMenu menu)
                || !(player instanceof ServerPlayer)
                || slotId != 0) {
            return;
        }

        if (clickType != ClickType.PICKUP && clickType != ClickType.QUICK_MOVE) {
            ci.cancel();
            return;
        }

        // 输出必须是知识之书
        ItemStack output = menu.getSlot(slotId).getItem();
        if (!output.is(Items.KNOWLEDGE_BOOK)) {
            return;
        }

        // 读取来源标记
        CustomData customData = output.get(DataComponents.CUSTOM_DATA);
        if (customData == null) {
            return;
        }
        CompoundTag tag = customData.copyTag();
        String vanillaId = tag.getString("hanzi_source");
        if (vanillaId.isEmpty()) {
            return;
        }

        // 反查汉字字符串
        String hanziString = ModItems.VANILLA_TO_HANZI.get(vanillaId);
        if (hanziString == null) {
            return;
        }

        int[] codePoints = hanziString.codePoints()
                .filter(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN)
                .distinct()
                .toArray();

        // 计算拆解次数
        int uncraftTimes = Integer.MAX_VALUE;
        if (clickType == ClickType.PICKUP) {
            uncraftTimes = 1;
        } else {
            for (int i = 1; i <= 9; i++) {
                ItemStack stack = menu.getSlot(i).getItem();
                if (!stack.isEmpty()) {
                    uncraftTimes = Math.min(uncraftTimes, stack.getCount());
                }
            }
        }

        // 解析对应的汉字物品
        for (int cp : codePoints) {
            String hex = Integer.toHexString(cp);
            ResourceLocation hanziId = ResourceLocation.fromNamespaceAndPath(HanziGongyiMod.MOD_ID, hex);
            Item hanziItem = BuiltInRegistries.ITEM.get(hanziId);
            if (hanziItem == Items.AIR) {
                continue;
            }
            ItemStack stack = new ItemStack(hanziItem, uncraftTimes);
            player.getInventory().placeItemBackInInventory(stack);
        }

        // 所有槽位物品减去拆解次数
        for (int i = 1; i <= 9; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (!stack.isEmpty()) {
                ItemStack remaining = stack.copy();
                remaining.shrink(uncraftTimes);
                menu.getSlot(i).set(remaining);
            }
        }

        menu.broadcastChanges();
        ci.cancel();
    }
}