package xyz.wagyourtail.jsmacros.client.mixin.events;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.wagyourtail.jsmacros.client.util.InventoryClick;

@Mixin(CreativeModeInventoryScreen.class)
public abstract class MixinCreativeModeInventoryScreen {

    @Unique
    private synchronized Slot jsmacros$getSlotFromCreativeSlot(Slot in) {
        return InventoryClick.getSlotFromCreativeSlot(in);
    }

    @Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
    public void beforeMouseClick(Slot slot, int slotId, int button, ContainerInput actionType, CallbackInfo ci) {
        if (slot != null) {
            slotId = jsmacros$getSlotFromCreativeSlot(slot).index;
        }
        if (InventoryClick.shouldCancel((AbstractContainerScreen<?>) (Object) this, slotId, button, actionType)) {
            ci.cancel();
        }
    }

}
