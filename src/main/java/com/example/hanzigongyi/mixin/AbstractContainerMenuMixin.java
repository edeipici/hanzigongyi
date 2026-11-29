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

        // ===== 分支 1：hanzi_source（原版物品 → 汉字部件） =====
        String vanillaId = tag.getString("hanzi_source");
        if (!vanillaId.isEmpty()) {
            String hanziString = ModMappings.VANILLA_TO_HANZI.get(vanillaId);
            if (hanziString == null) {
                return;
            }
            int[] codePoints = hanziString.codePoints()
                    .filter(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN)
                    .distinct()
                    .toArray();
            if (codePoints.length == 0) {
                return;
            }
            int times = hanzi$computeUncraftTimes(menu, clickType);
            hanzi$giveHanziItems(menu, player, codePoints, times, ci);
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
        // 注： IDS_DATABASE 的 key 是汉字字符串。
        String ids = String.valueOf(ModMappings.IDS_DATABASE.get(sourceHanzi));
        if (ids == null || ids.isEmpty()) {
            return;
        }

        int[] codePoints = hanzi$extractHanziFromIds(ids);
        if (codePoints.length == 0) {
            return;
        }

        int times = hanzi$computeUncraftTimes(menu, clickType);
        hanzi$giveHanziItems(menu, player, codePoints, times, ci);
    }

    // ---------------------------------------------------------------------
    // 辅助方法
    // ---------------------------------------------------------------------

    /** 从 IDS 描述中提取汉字部件码点：过滤 ASCII、IDC，再限定 Unicode HAN 脚本，最后去重。 */
    @Unique
    private static int[] hanzi$extractHanziFromIds(String ids) {
        return ids.codePoints()
                .filter(cp -> !hanzi$isAscii(cp))
                .filter(cp -> !hanzi$isIdc(cp))
//                .filter(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN)
                .distinct()
                .toArray();
    }

    /** ASCII 字符：U+0000..U+007F。 */
    @Unique
    private static boolean hanzi$isAscii(int cp) {
        return cp >= 0x0000 && cp <= 0x007F;
    }

    /** IDC（Ideographic Description Characters）：U+2FF0..U+2FFF，以及扩展 U+31EF。 */
    @Unique
    private static boolean hanzi$isIdc(int cp) {
        return (cp >= 0x2FF0 && cp <= 0x2FFF) || cp == 0x31EF;
    }

    /** 计算本次拆解次数：PICKUP 固定 1；QUICK_MOVE 取输入槽堆叠数最小值。 */
    @Unique
    private static int hanzi$computeUncraftTimes(CraftingMenu menu, ClickType clickType) {
        if (clickType == ClickType.PICKUP) {
            return 1;
        }
        int times = Integer.MAX_VALUE;
        for (int i = 1; i <= 9; i++) {
            ItemStack stack = menu.getSlot(i).getItem();
            if (!stack.isEmpty()) {
                times = Math.min(times, stack.getCount());
            }
        }
        // 理论上 QUICK_MOVE 时输出非空必定有输入；保险起见兜底为 1，避免原代码 MAX_VALUE 的隐患
        return times == Integer.MAX_VALUE ? 1 : times;
    }

    /** 发放汉字物品，并按 times 扣减 9 个输入槽，最后取消原版逻辑。 */
    @Unique
    private static void hanzi$giveHanziItems(CraftingMenu menu, Player player,
                                             int[] codePoints, int times, CallbackInfo ci) {
        for (int cp : codePoints) {
            String hex = Integer.toHexString(cp);
            ResourceLocation hanziId = ResourceLocation.fromNamespaceAndPath(HanziGongyiMod.MOD_ID, hex);
            Item hanziItem = BuiltInRegistries.ITEM.get(hanziId);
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