package xyz.wagyourtail.jsmacros.client.mixin.access;

import net.minecraft.client.gui.components.AbstractCycleButton;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.function.Function;

/**
 * @author Etheradon
 * @since 1.8.4
 */
@Mixin(AbstractCycleButton.class)
public interface MixinCyclingButton<T> {

    @Invoker
    void invokeCycleValue(int amount);

    @Invoker
    Component invokeCreateLabelForValue(T value);

    @Accessor
    Function<T, Component> getValueStringifier();

}
