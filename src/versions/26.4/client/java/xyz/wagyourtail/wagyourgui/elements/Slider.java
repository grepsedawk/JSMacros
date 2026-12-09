package xyz.wagyourtail.wagyourgui.elements;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import xyz.wagyourtail.jsmacros.client.util.Clamp;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.function.Consumer;

/**
 * @author Etheradon
 * @since 1.8.4
 */
public class Slider extends AbstractWidget {
    private static final Identifier TEXTURE = Identifier.parse("widget/slider");
    private static final Identifier HIGHLIGHTED_TEXTURE = Identifier.parse("widget/slider_highlighted");
    private static final Identifier HANDLE_TEXTURE = Identifier.parse("widget/slider_handle");
    private static final Identifier HANDLE_HIGHLIGHTED_TEXTURE = Identifier.parse("widget/slider_handle_highlighted");

    private int steps;
    private double value;
    private final Consumer<Slider> action;

    public Slider(int x, int y, int width, int height, Component text, double value, Consumer<Slider> action, int steps) {
        super(x, y, width, height, text);
        this.action = action;
        this.steps = (steps > 1 ? steps : 2) - 1;
        this.value = roundValue(value);
    }

    public Slider(int x, int y, int width, int height, Component text, double value, Consumer<Slider> action) {
        this(x, y, width, height, text, value, action, 2);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        var keyCode = event.key();
        if (keyCode == InputConstants.KEY_LEFT) {
            setValue(value + (double) (1 / steps));
        } else if (keyCode == InputConstants.KEY_RIGHT) {
            setValue(value - (double) (1 / steps));
        }
        return false;
    }

    public double roundValue(double value) {
        return (double) Math.round(value * steps) / steps;
    }

    private void setValueFromMouse(double mouseX) {
        setValue((mouseX - (double) (getX() + 4)) / (double) (width - 8));
    }

    private void applyValue() {
        action.accept(this);
    }

    public double getValue() {
        return value;
    }

    public void setValue(double mouseX) {
        double temp = value;
        value = roundValue(Clamp.clamp(mouseX, 0.0D, 1.0D));
        if (temp != value) {
            applyValue();
        }
    }

    public int getSteps() {
        return steps + 1;
    }

    public void setSteps(int steps) {
        this.steps = steps - 1;
    }

    private Identifier getTexture() {
        return this.isFocused() && !this.isFocused() ? HIGHLIGHTED_TEXTURE : TEXTURE;
    }

    private Identifier getHandleTexture() {
        return !this.isHovered && !this.isFocused() ? HANDLE_TEXTURE : HANDLE_HIGHLIGHTED_TEXTURE;
    }

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor context) {
        int mouseX = context.mouseX();
        int mouseY = context.mouseY();
        float delta = context.partialTicks();
        //context.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        context.blitSprite(GuiPipeline.TEXTURED, this.getTexture(), this.getX(), this.getY(), this.getWidth(), this.getHeight());
        context.blitSprite(GuiPipeline.TEXTURED, this.getHandleTexture(), this.getX() + (int)(this.value * (double)(this.width - 8)), this.getY(), 8, this.getHeight());
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        setValueFromMouse(event.x());
    }

    @Override
    public void onRelease(MouseButtonEvent event) {
        super.playDownSound(Minecraft.getInstance().getSoundManager());
    }

    @Override
    protected void onDrag(MouseButtonEvent event, double deltaX, double deltaY) {
        setValueFromMouse(event.x());
        super.onDrag(event, deltaX, deltaY);
    }

    public void setMessage(String message) {
        setMessage(Component.literal(message));
    }

    @Override
    public void setMessage(Component message) {
        super.setMessage(message);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput builder) {

    }

}
