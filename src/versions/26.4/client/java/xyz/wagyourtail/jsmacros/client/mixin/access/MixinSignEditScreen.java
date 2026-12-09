package xyz.wagyourtail.jsmacros.client.mixin.access;

import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.SignText;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import xyz.wagyourtail.jsmacros.client.access.ISignEditScreen;

@Mixin(AbstractSignEditScreen.class)
public abstract class MixinSignEditScreen implements ISignEditScreen {

    @Shadow
    @Final
    private String[] messages;

    @Shadow
    @Final
    private SignText.Mutable text;

    @Shadow
    @Final
    private AbstractSignEditScreen.SignLineEditBox[] signLines;

    @Override
    public void jsmacros_setLine(int line, String text) {
        String value = text == null ? "" : text;
        AbstractSignEditScreen.SignLineEditBox box = this.signLines[line];
        if (box != null) {
            box.setValue(value);
        } else {
            this.messages[line] = value;
            this.text.setLine(line, Component.literal(value));
        }
    }

    @Override
    public void jsmacros_fixSelection() {
        for (AbstractSignEditScreen.SignLineEditBox box : this.signLines) {
            if (box != null && box.isFocused()) box.moveCursorToEnd(false);
        }
    }

}
