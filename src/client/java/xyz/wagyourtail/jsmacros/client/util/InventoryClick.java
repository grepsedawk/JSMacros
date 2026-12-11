package xyz.wagyourtail.jsmacros.client.util;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import xyz.wagyourtail.jsmacros.client.api.event.impl.inventory.EventClickSlot;
import xyz.wagyourtail.jsmacros.client.api.event.impl.inventory.EventDropSlot;

import java.lang.reflect.Field;
import java.util.Arrays;

public final class InventoryClick {
    private static Class<? extends Slot> lockableSlot;
    private static Class<? extends Slot> creativeSlot;
    private static Field slotInCreativeSlot;

    private InventoryClick() {
    }

    public static boolean shouldCancel(AbstractContainerScreen<?> screen, int slotId, int button, ContainerInput actionType) {
        EventClickSlot event = new EventClickSlot(screen, actionType.ordinal(), button, slotId);
        event.trigger();
        if (event.isCanceled()) {
            return true;
        }
        if (actionType == ContainerInput.THROW || slotId == -999) {
            EventDropSlot eventDrop = new EventDropSlot(screen, slotId, button == 1);
            eventDrop.trigger();
            return eventDrop.isCanceled();
        }
        return false;
    }

    public static Slot getSlotFromCreativeSlot(Slot in) {
        if (in.getClass().equals(Slot.class)) {
            return in;
        }
        boolean lockable = in.getClass().equals(lockableSlot);
        boolean creative = in.getClass().equals(creativeSlot);
        if (lockable) {
            return in;
        }
        if (creative) {
            try {
                return (Slot) slotInCreativeSlot.get(in);
            } catch (IllegalAccessException e) {
                throw new RuntimeException(e);
            }
        }
        if (lockableSlot == null || creativeSlot == null) {
            try {
                Class<? extends Slot> unknown = in.getClass();
                Field slotField = Arrays.stream(unknown.getDeclaredFields())
                        .filter(e -> e.getType().equals(Slot.class))
                        .findFirst()
                        .orElse(null);
                if (slotField == null) {
                    lockableSlot = unknown;
                } else {
                    slotInCreativeSlot = slotField;
                    slotInCreativeSlot.setAccessible(true);
                    creativeSlot = unknown;
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return getSlotFromCreativeSlot(in);
        }
        throw new NullPointerException("Unknown slot class");
    }
}
