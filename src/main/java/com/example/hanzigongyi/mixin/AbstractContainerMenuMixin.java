package com.example.hanzigongyi.mixin;

import com.example.hanzigongyi.HanziGongyiMod;
import com.example.hanzigongyi.ModMappings;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier; // 26.1: ResourceLocation → Identifier
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput; // 26.1: ClickType → ContainerInput
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Optional;

@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuMixin {

    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void uncraftKnowledgeBook(int slotIndex, int buttonNum, ContainerInput containerInput,
                                      Player player, CallbackInfo ci) {
        if (!(player instanceof ServerPlayer) || slotIndex != 0) {
            return;
        }

        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;

        int inputSlotCount = getInputSlotCount(menu);
        if (inputSlotCount == 0) {
            return;
        }

        if (containerInput != ContainerInput.PICKUP && containerInput != ContainerInput.QUICK_MOVE) {
            ci.cancel();
            return;
        }

        ItemStack output = menu.getSlot(slotIndex).getItem();
        if (!output.is(Items.KNOWLEDGE_BOOK)) {
            return;
        }

        CustomData customData = output.get(DataComponents.CUSTOM_DATA);
        if (customData == null) {
            return;
        }
        CompoundTag tag = customData.copyTag();

        // ===== 分支 1：hanzi_source（原版物品 → 汉字部件） =====
        String vanillaId = tag.getStringOr("hanzi_source","");
        if (!vanillaId.isEmpty()) {
            String hanziString = ModMappings.VANILLA_TO_HANZI.get(vanillaId);
            if (hanziString == null) {
                return;
            }
            int[] codePoints = hanziString.codePoints().toArray();
            if (codePoints.length == 0) {
                return;
            }
            int times = computeUncraftTimes(menu, containerInput, inputSlotCount);
            giveHanziItems(menu, player, codePoints, times, inputSlotCount, ci);
            return;
        }

        // ===== 分支 2：hanzi_codepoint（汉字物品 → IDS 部件拆解） =====
        String hanziHex = tag.getStringOr("hanzi_codepoint","");
        if (hanziHex.isEmpty()) {
            return;
        }

        int sourceCp;
        try {
            sourceCp = Integer.parseInt(hanziHex, 16);
        } catch (NumberFormatException e) {
            return;
        }
        if (!Character.isValidCodePoint(sourceCp)) {
            return;
        }
        String sourceHanzi = new String(Character.toChars(sourceCp));

        // 修复：JsonElement 必须用 getAsString()，且要判空
        com.google.gson.JsonElement element = ModMappings.IDS_DATABASE.get(sourceHanzi);
        if (element == null || element.isJsonNull()) {
            return;
        }
        String ids;
        try {
            ids = element.getAsString();
        } catch (Exception e) {
            return;
        }
        if (ids == null || ids.isEmpty()) {
            return;
        }

        int[] codePoints = extractHanziFromIds(ids);
        if (codePoints.length == 0) {
            return;
        }

        int times = computeUncraftTimes(menu, containerInput, inputSlotCount);
        giveHanziItems(menu, player, codePoints, times, inputSlotCount, ci);
    }

    @Unique
    private static int getInputSlotCount(AbstractContainerMenu menu) {
        if (menu instanceof CraftingMenu) {
            return 9;
        }
        if (menu instanceof InventoryMenu) {
            return 4;
        }
        return 0;
    }

    @Unique
    private static int[] extractHanziFromIds(String ids) {
        return ids.codePoints().toArray();
    }

    @Unique
    private static int computeUncraftTimes(AbstractContainerMenu menu, ContainerInput clickType,
                                           int inputSlotCount) {
        if (clickType == ContainerInput.PICKUP) {
            return 1;
        }
        int times = Integer.MAX_VALUE;
        for (int i = 1; i <= inputSlotCount; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (!stack.isEmpty()) {
                times = Math.min(times, stack.getCount());
            }
        }
        return times == Integer.MAX_VALUE ? 1 : times;
    }

    @Unique
    private static void giveHanziItems(AbstractContainerMenu menu, Player player,
                                       int[] codePoints, int times, int inputSlotCount,
                                       CallbackInfo ci) {
        for (int cp : codePoints) {
            String hex = Integer.toHexString(cp);
            // 26.1: ResourceLocation → Identifier
            Identifier hanziId = Identifier.fromNamespaceAndPath(
                    HanziGongyiMod.MOD_ID, hex);
            Optional<Holder.Reference<Item>> holder = BuiltInRegistries.ITEM.get(hanziId);
            if (holder.isEmpty()) {
                continue; // 注册表中不存在该 ID
            }
            Item hanziItem = holder.get().value(); // 从 Holder 中取出 Item
            if (hanziItem == Items.AIR) {
                continue;
            }
            ItemStack stack = new ItemStack(hanziItem, times);
            player.getInventory().placeItemBackInInventory(stack);
        }

        for (int i = 1; i <= inputSlotCount; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (!stack.isEmpty()) {
                ItemStack remaining = stack.copy();
                remaining.shrink(times);
                menu.getSlot(i).set(remaining);
            }
        }

        menu.broadcastChanges();
        ci.cancel();
    }
}