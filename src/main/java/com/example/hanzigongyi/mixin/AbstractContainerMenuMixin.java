package com.example.hanzigongyi.mixin;

import com.example.hanzigongyi.HanziGongyiMod;
import com.example.hanzigongyi.ModMappings;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuMixin {

    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void hanzi$uncraftKnowledgeBook(int slotIndex, int buttonNum, ContainerInput containerInput, Player player, CallbackInfo ci) {
        // 仅处理合成菜单、服务端、合成输出槽
        if (!((AbstractContainerMenu) (Object) this instanceof CraftingMenu menu)
                || !(player instanceof ServerPlayer)
                || slotIndex != 0) {
            return;
        }

        if (containerInput != ContainerInput.PICKUP && containerInput != ContainerInput.QUICK_MOVE) {
            ci.cancel();
            return;
        }

        // 输出必须是知识之书
        ItemStack output = menu.getSlot(slotIndex).getItem();
        if (!output.is(Items.KNOWLEDGE_BOOK)) {
            return;
        }

        // 读取来源标记
        CustomData customData = output.get(DataComponents.CUSTOM_DATA);
        if (customData == null) {
            return;
        }
        CompoundTag tag = customData.copyTag();

        // ===== 分支 1：hanzi_source（原版物品 → 汉字部件） =====
        String vanillaId = String.valueOf(tag.getString("hanzi_source"));
        if (!vanillaId.isEmpty()) {
            String hanziString = ModMappings.VANILLA_TO_HANZI.get(vanillaId);
            if (hanziString == null) {
                return;
            }
            int[] codePoints = hanziString.codePoints().toArray();
            if (codePoints.length == 0) {
                return;
            }
            int times = hanzi$computeUncraftTimes(menu, containerInput);
            hanzi$giveHanziItems(menu, player, codePoints, times, ci);
            return;
        }

        // ===== 分支 2：hanzi_codepoint（汉字物品 → IDS 部件拆解） =====
        String hanziHex = String.valueOf(tag.getString("hanzi_codepoint"));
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

        String ids = String.valueOf(ModMappings.IDS_DATABASE.get(sourceHanzi));
        if (ids == null || ids.isEmpty()) {
            return;
        }

        int[] codePoints = hanzi$extractHanziFromIds(ids);
        if (codePoints.length == 0) {
            return;
        }

        int times = hanzi$computeUncraftTimes(menu, containerInput);
        hanzi$giveHanziItems(menu, player, codePoints, times, ci);
    }

    // ---------------------------------------------------------------------
    // 辅助方法
    // ---------------------------------------------------------------------

    /** 从预处理过的 IDS 描述中提取部件码点 */
    @Unique
    private static int[] hanzi$extractHanziFromIds(String ids) {
        return ids.codePoints().toArray();
    }

    /** 计算本次拆解次数：PICKUP 固定 1；QUICK_MOVE 取输入槽堆叠数最小值。 */
    @Unique
    private static int hanzi$computeUncraftTimes(CraftingMenu menu, ContainerInput containerInput) {
        if (containerInput == ContainerInput.PICKUP) {
            return 1;
        }
        int times = Integer.MAX_VALUE;
        for (int i = 1; i <= 9; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (!stack.isEmpty()) {
                times = Math.min(times, stack.getCount());
            }
        }
        return times == Integer.MAX_VALUE ? 1 : times;
    }

    /** 发放汉字物品，并按 times 扣减 9 个输入槽，最后取消原版逻辑。 */
    @Unique
    private static void hanzi$giveHanziItems(CraftingMenu menu, Player player,
                                             int[] codePoints, int times, CallbackInfo ci) {
        for (int cp : codePoints) {
            String hex = Integer.toHexString(cp);
            Identifier hanziId = Identifier.fromNamespaceAndPath(HanziGongyiMod.MOD_ID, hex);
            Item hanziItem = BuiltInRegistries.ITEM.getValue(hanziId);
            if (hanziItem == Items.AIR) {
                continue;
            }
            ItemStack stack = new ItemStack(hanziItem, times);
            player.getInventory().placeItemBackInInventory(stack);
        }

        for (int i = 1; i <= 9; i++) {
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