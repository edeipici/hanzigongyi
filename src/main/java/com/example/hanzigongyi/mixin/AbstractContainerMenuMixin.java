package com.example.hanzigongyi.mixin;

import com.example.hanzigongyi.HanziGongyiMod;
import com.example.hanzigongyi.ModMappings;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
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

@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuMixin {

    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void hanzi$uncraftKnowledgeBook(int slotId, int button, ClickType clickType,
                                            Player player, CallbackInfo ci) {
        // 只处理服务端 + 结果槽 (槽位 0)
        if (!(player instanceof ServerPlayer) || slotId != 0) {
            return;
        }

        AbstractContainerMenu menu = (AbstractContainerMenu) (Object) this;

        // 只处理合成菜单：工作台(3x3) 与 生存物品栏(2x2)
        int inputSlotCount = hanzi$getInputSlotCount(menu);
        if (inputSlotCount == 0) {
            return;
        }

        // 拦截非 PICKUP/QUICK_MOVE，避免通过数字键/拖拽等方式复制物品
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

        // ===== 分支 1：hanzi_source（原版物品 → 汉字部件） =====
        String vanillaId = tag.getString("hanzi_source");
        if (!vanillaId.isEmpty()) {
            String hanziString = ModMappings.VANILLA_TO_HANZI.get(vanillaId);
            if (hanziString == null) {
                return;
            }
            int[] codePoints = hanziString.codePoints()
//                    .filter(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN)
                    .toArray();
            if (codePoints.length == 0) {
                return;
            }
            int times = hanzi$computeUncraftTimes(menu, clickType, inputSlotCount);
            hanzi$giveHanziItems(menu, player, codePoints, times, inputSlotCount, ci);
            return;
        }

        // ===== 分支 2：hanzi_codepoint（汉字物品 → IDS 部件拆解） =====
        String hanziHex = tag.getString("hanzi_codepoint");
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

        // 在 IDS_DATABASE 中查找该汉字对应的 IDS 描述
        // 注意：原来用 String.valueOf(...) 会把 null 变成 "null" 字符串，这里修正为直接判空
        String ids = String.valueOf(ModMappings.IDS_DATABASE.get(sourceHanzi));
        if (ids == null || ids.isEmpty()) {
            return;
        }

        int[] codePoints = hanzi$extractHanziFromIds(ids);
        if (codePoints.length == 0) {
            return;
        }

        int times = hanzi$computeUncraftTimes(menu, clickType, inputSlotCount);
        hanzi$giveHanziItems(menu, player, codePoints, times, inputSlotCount, ci);
    }

    // ---------------------------------------------------------------------
    // 辅助方法
    // ---------------------------------------------------------------------

    /**
     * 返回合成输入槽数量；非合成菜单返回 0。
     * 两种菜单的输入槽都从槽位 1 开始连续排列：
     *  - CraftingMenu: 槽 1..9  (3x3)
     *  - InventoryMenu: 槽 1..4 (2x2)
     */
    @Unique
    private static int hanzi$getInputSlotCount(AbstractContainerMenu menu) {
        if (menu instanceof CraftingMenu) {
            return 9;
        }
        if (menu instanceof InventoryMenu) {
            return 4;
        }
        return 0;
    }

    /** 从预处理过的 IDS 描述中提取部件码点 */
    @Unique
    private static int[] hanzi$extractHanziFromIds(String ids) {
        return ids.codePoints().toArray();
    }

    /** 计算本次拆解次数：PICKUP 固定 1；QUICK_MOVE 取输入槽堆叠数最小值。 */
    @Unique
    private static int hanzi$computeUncraftTimes(AbstractContainerMenu menu, ClickType clickType,
                                                 int inputSlotCount) {
        if (clickType == ClickType.PICKUP) {
            return 1;
        }
        int times = Integer.MAX_VALUE;
        for (int i = 1; i <= inputSlotCount; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (!stack.isEmpty()) {
                times = Math.min(times, stack.getCount());
            }
        }
        // 理论上 QUICK_MOVE 时输出非空必定有输入；兜底为 1，避免 MAX_VALUE 的隐患
        return times == Integer.MAX_VALUE ? 1 : times;
    }

    /** 发放汉字物品，并按 times 扣减输入槽，最后取消原版逻辑。 */
    @Unique
    private static void hanzi$giveHanziItems(AbstractContainerMenu menu, Player player,
                                             int[] codePoints, int times, int inputSlotCount,
                                             CallbackInfo ci) {
        for (int cp : codePoints) {
            String hex = Integer.toHexString(cp);
            ResourceLocation hanziId = ResourceLocation.fromNamespaceAndPath(
                    HanziGongyiMod.MOD_ID, hex);
            Item hanziItem = BuiltInRegistries.ITEM.get(hanziId);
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