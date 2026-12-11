package xyz.wagyourtail.jsmacros.client.util;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;

public final class InventorySlotIndex {
    private InventorySlotIndex() {
    }

    public static void draw(GuiGraphicsExtractor context, AbstractContainerMenu menu, Slot slot, int x, int y) {
        if (!slot.isActive()) return;

        int index = menu.slots.indexOf(slot);
        context.text(Minecraft.getInstance().font, String.valueOf(index), x, y, 0xCCFFFFFF, false);
    }
}
