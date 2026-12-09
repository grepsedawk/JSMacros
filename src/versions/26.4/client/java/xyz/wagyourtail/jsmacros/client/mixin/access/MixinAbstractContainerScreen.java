package xyz.wagyourtail.jsmacros.client.mixin.access;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.inventory.SlotGroup;
import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.wagyourtail.jsmacros.client.JsMacrosClient;
import xyz.wagyourtail.jsmacros.client.access.IInventory;
import xyz.wagyourtail.jsmacros.client.config.ClientConfigV2;

import java.util.List;

@Mixin(AbstractContainerScreen.class)
public class MixinAbstractContainerScreen<T extends AbstractContainerMenu> extends Screen implements IInventory {

    protected MixinAbstractContainerScreen(Component title) {
        super(title);
    }

    @Shadow
    @Final
    private List<SlotGroup> slotGroups;

    @Shadow
    @Final
    protected T menu;

    @Shadow
    protected int leftPos;

    @Shadow
    protected int topPos;

    @Override
    public int jsmacros$getX() {
        return leftPos;
    }

    @Override
    public int jsmacros$getY() {
        return topPos;
    }

    @Override
    public Slot jsmacros_getSlotUnder(double x, double y) {
        for (SlotGroup group : slotGroups) {
            for (SlotWidget widget : group.children()) {
                if (widget.slot().isActive() && widget.isMouseOver(x, y)) {
                    return widget.slot();
                }
            }
        }
        return null;
    }

    @Inject(method = "extractSlots", at = @At("TAIL"))
    private void onDrawSlots(GuiGraphicsExtractor context, CallbackInfo ci) {
        if (!JsMacrosClient.clientCore.config.getOptions(ClientConfigV2.class).showSlotIndexes) return;

        for (SlotGroup group : slotGroups) {
            for (SlotWidget widget : group.children()) {
                Slot slot = widget.slot();
                if (!slot.isActive()) continue;

                int index = menu.slots.indexOf(slot);
                context.text(Minecraft.getInstance().font, String.valueOf(index), widget.getX(), widget.getY(), 0xCCFFFFFF, false);
            }
        }
    }

}
