package xyz.wagyourtail.jsmacros.client.mixin.events;

import net.minecraft.client.gui.components.inventory.SlotWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.wagyourtail.jsmacros.client.api.event.impl.inventory.EventClickSlot;
import xyz.wagyourtail.jsmacros.client.api.event.impl.inventory.EventDropSlot;

import java.lang.reflect.Field;
import java.util.Arrays;

@Mixin(CreativeModeInventoryScreen.class)
public abstract class MixinCreativeModeInventoryScreen {

    @Unique
    private static Class<? extends Slot> jsmacros$lockableSlot;

    @Unique
    private static Class<? extends Slot> jsmacros$creativeSlot;

    @Unique
    private static Field jsmacros$slotInCreativeSlot;

    @Unique
    private synchronized Slot jsmacros$getSlotFromCreativeSlot(Slot in) {
        if (in.getClass().equals(Slot.class)) {
            return in;
        }
        boolean lockable = in.getClass().equals(jsmacros$lockableSlot);
        boolean creative = in.getClass().equals(jsmacros$creativeSlot);
        if (lockable) {
            return in;
        }
        if (creative) {
            try {
                return (Slot) jsmacros$slotInCreativeSlot.get(in);
            } catch (IllegalAccessException e) {
                throw new RuntimeException(e);
            }
        }
        if (jsmacros$lockableSlot == null || jsmacros$creativeSlot == null) {
            // define creative/lockable slot classes
            try {
                Class<? extends Slot> unknown = in.getClass();
                Field slotField = Arrays.stream(unknown.getDeclaredFields())
                        .filter(e -> e.getType().equals(Slot.class))
                        .findFirst()
                        .orElse(null);
                if (slotField == null) {
                    jsmacros$lockableSlot = unknown;
                } else {
                    jsmacros$slotInCreativeSlot = slotField;
                    jsmacros$slotInCreativeSlot.setAccessible(true);
                    jsmacros$creativeSlot = unknown;
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return jsmacros$getSlotFromCreativeSlot(in);
        }
        throw new NullPointerException("Unknown slot class");
    }

    @Inject(method = "slotClicked", at = @At("HEAD"), cancellable = true)
    public void beforeMouseClick(SlotWidget slotWidget, int slotId, int button, ContainerInput actionType, CallbackInfo ci) {
        if (slotWidget != null) {
            slotId = jsmacros$getSlotFromCreativeSlot(slotWidget.slot()).index;
        }
        EventClickSlot event = new EventClickSlot((AbstractContainerScreen<?>) (Object) this, actionType.ordinal(), button, slotId);
        event.trigger();
        if (event.isCanceled()) {
            ci.cancel();
            return;
        }
        if (actionType == ContainerInput.THROW || slotId == -999) {
            EventDropSlot eventDrop = new EventDropSlot((AbstractContainerScreen<?>) (Object) this, slotId, button == 1);
            eventDrop.trigger();
            if (eventDrop.isCanceled()) {
                ci.cancel();
            }
        }
    }

}
