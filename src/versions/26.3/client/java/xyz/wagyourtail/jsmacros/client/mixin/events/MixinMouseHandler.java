package xyz.wagyourtail.jsmacros.client.mixin.events;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xyz.wagyourtail.jsmacros.client.api.event.impl.EventKey;
import xyz.wagyourtail.jsmacros.client.api.event.impl.EventMouseScroll;
import xyz.wagyourtail.jsmacros.client.util.Mc;

@Mixin(MouseHandler.class)
class MixinMouseHandler {

    @Shadow
    @Final
    private Minecraft minecraft;

    @Inject(at = @At("HEAD"), method = "onButton", cancellable = true)
    private void onMouseButton(long window, MouseButtonInfo event, int action, final CallbackInfo info) {
        if (window != minecraft.getWindow().handle()) {
            return;
        }
        if (action == InputConstants.REPEAT) {
            return;
        }
        if (EventKey.parse(InputConstants.Type.MOUSE.getOrCreate(event.button()), action, event.modifiers())) {
            info.cancel();
        }
    }

    @Inject(at = @At("HEAD"), method = "onScroll", cancellable = true)
    private void onMouseScroll(long window, double horizontal, double vertical, CallbackInfo ci) {
        if (window != minecraft.getWindow().handle()) return;
        if (Mc.overlay(minecraft) != null || Mc.screen(minecraft) != null || minecraft.player == null) return;
        if (vertical == 0.0 && horizontal == 0.0) return;
        EventMouseScroll event = new EventMouseScroll(horizontal, vertical);
        event.trigger();
        if (event.isCanceled()) ci.cancel();
    }

}
