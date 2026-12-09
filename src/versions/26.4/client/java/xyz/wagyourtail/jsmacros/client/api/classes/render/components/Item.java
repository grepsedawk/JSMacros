package xyz.wagyourtail.jsmacros.client.api.classes.render.components;

import net.minecraft.client.renderer.BindGroupLayouts;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2fStack;
import org.joml.Quaternionf;
import xyz.wagyourtail.doclet.DocletIgnore;
import xyz.wagyourtail.doclet.DocletReplaceParams;
import xyz.wagyourtail.jsmacros.client.api.classes.RegistryHelper;
import xyz.wagyourtail.jsmacros.client.api.classes.render.IDraw2D;
import xyz.wagyourtail.jsmacros.client.api.classes.render.SurfaceItemSeeThroughScope;
import xyz.wagyourtail.jsmacros.client.api.helper.inventory.ItemStackHelper;

/**
 * @author Wagyourtail
 * @since 1.0.5
 */
@SuppressWarnings("unused")
public class Item implements RenderElement, Alignable<Item> {

    private static final int DEFAULT_ITEM_SIZE = 16;
    private static final float FLAT_ITEM_DEPTH_SCALE = 0.001f;
    private static final float OVERLAY_TEXT_Z_OFFSET = 0.02f;
    private static final RenderPipeline OVERLAY_SEE_THROUGH = RenderPipeline.builder()
            .withBindGroupLayout(BindGroupLayouts.GLOBALS)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withVertexShader("core/position_color")
            .withFragmentShader("core/position_color")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withCull(false)
            .withLocation("pipeline/jsmacros/item_overlay_see_through")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .build();
    private static final RenderPipeline OVERLAY = RenderPipeline.builder()
            .withBindGroupLayout(BindGroupLayouts.GLOBALS)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
            .withVertexShader("core/position_color")
            .withFragmentShader("core/position_color")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withCull(false)
            .withLocation("pipeline/jsmacros/item_overlay")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .build();
    private static final RenderType OVERLAY_SEE_THROUGH_TYPE = RenderType.create(
            "jsmacros_item_overlay_see_through",
            RenderSetup.nonOitBuilder(OVERLAY_SEE_THROUGH).createRenderSetup());
    private static final RenderType OVERLAY_TYPE = RenderType.create(
            "jsmacros_item_overlay",
            RenderSetup.nonOitBuilder(OVERLAY).createRenderSetup());
    private static final Minecraft mc = Minecraft.getInstance();

    @Nullable
    public IDraw2D<?> parent;
    public ItemStack item;
    public String ovText;
    public boolean overlay;
    public double scale;
    public float rotation;
    public boolean rotateCenter;
    public int x;
    public int y;
    public int zIndex;

    @DocletReplaceParams("x: int, y: int, zIndex: int, id: CanOmitNamespace<ItemId>, overlay: boolean, scale: double, rotation: float")
    public Item(int x, int y, int zIndex, String id, boolean overlay, double scale, float rotation) {
        this(x, y, zIndex, new ItemStackHelper(id, 1), overlay, scale, rotation);
    }

    public Item(int x, int y, int zIndex, ItemStackHelper i, boolean overlay, double scale, float rotation) {
        this(x, y, zIndex, i, overlay, scale, rotation, null);
    }

    public Item(int x, int y, int zIndex, ItemStackHelper itemStack, boolean overlay, double scale, float rotation, String ovText) {
        this.x = x;
        this.y = y;
        this.item = itemStack.getRaw();
        this.overlay = overlay;
        this.scale = scale;
        this.rotation = rotation;
        this.zIndex = zIndex;
        this.ovText = ovText;
    }

    /**
     * @param i
     * @return
     * @since 1.0.5 [citation needed]
     */
    public Item setItem(ItemStackHelper i) {
        if (i != null) {
            this.item = i.getRaw();
        } else {
            this.item = null;
        }
        return this;
    }

    /**
     * @param id
     * @param count
     * @return
     * @since 1.0.5 [citation needed]
     */
    @DocletReplaceParams("id: CanOmitNamespace<ItemId>, count: int")
    public Item setItem(String id, int count) {
        this.item = new ItemStack(BuiltInRegistries.ITEM.getValue(RegistryHelper.parseIdentifier(id)), count);
        return this;
    }

    /**
     * @return
     * @since 1.0.5 [citation needed]
     */
    public ItemStackHelper getItem() {
        return new ItemStackHelper(item);
    }

    /**
     * @param x the new x position of this element
     * @return self for chaining.
     * @since 1.8.4
     */
    public Item setX(int x) {
        this.x = x;
        return this;
    }

    /**
     * @return the x position of this element.
     * @since 1.8.4
     */
    public int getX() {
        return x;
    }

    /**
     * @param y the new y position of this element
     * @return self for chaining.
     * @since 1.8.4
     */
    public Item setY(int y) {
        this.y = y;
        return this;
    }

    /**
     * @return the y position of this element.
     * @since 1.8.4
     */
    public int getY() {
        return y;
    }

    /**
     * @param x
     * @param y
     * @return
     * @since 1.0.5
     */
    public Item setPos(int x, int y) {
        this.x = x;
        this.y = y;
        return this;
    }

    /**
     * @param scale
     * @return
     * @throws IllegalArgumentException
     * @since 1.2.6
     */
    public Item setScale(double scale) throws IllegalArgumentException {
        if (scale == 0) {
            throw new IllegalArgumentException("Scale can't be 0");
        }
        this.scale = scale;
        return this;
    }

    /**
     * @return the scale of this item.
     * @since 1.8.4
     */
    public double getScale() {
        return scale;
    }

    /**
     * @param rotation
     * @return
     * @since 1.2.6
     */
    public Item setRotation(double rotation) {
        this.rotation = Mth.wrapDegrees((float) rotation);
        return this;
    }

    /**
     * @return the rotation of this item.
     * @since 1.8.4
     */
    public float getRotation() {
        return rotation;
    }

    /**
     * @param rotateCenter whether the item should be rotated around its center
     * @return self for chaining.
     * @since 1.8.4
     */
    public Item setRotateCenter(boolean rotateCenter) {
        this.rotateCenter = rotateCenter;
        return this;
    }

    /**
     * @return {@code true} if this item should be rotated around its center, {@code false}
     * otherwise.
     * @since 1.8.4
     */
    public boolean isRotatingCenter() {
        return rotateCenter;
    }

    /**
     * @param overlay
     * @return
     * @since 1.2.0
     */
    public Item setOverlay(boolean overlay) {
        this.overlay = overlay;
        return this;
    }

    /**
     * @return {@code true}, if the overlay, i.e. the durability bar, and the overlay text or
     * item count should be shown, {@code false} otherwise.
     * @since 1.8.4
     */
    public boolean shouldShowOverlay() {
        return overlay;
    }

    /**
     * @param ovText
     * @return
     * @since 1.2.0
     */
    public Item setOverlayText(String ovText) {
        this.ovText = ovText;
        return this;
    }

    /**
     * @return the overlay text of this item.
     * @since 1.8.4
     */
    public String getOverlayText() {
        return ovText;
    }

    /**
     * @param zIndex the new z-index of this item
     * @return self for chaining.
     * @since 1.8.4
     */
    public Item setZIndex(int zIndex) {
        this.zIndex = zIndex;
        return this;
    }

    @Override
    public int getZIndex() {
        return zIndex;
    }

    @Override
    public void jsmacros_render2D(GuiGraphicsExtractor drawContext, int mouseX, int mouseY, float delta) {
        render(drawContext, mouseX, mouseY, delta, false);
    }

    @Override
    @DocletIgnore
    public void render3D(PoseStack matrixStack, int light, boolean seeThrough, SubmitNodeCollector collector, float delta) {
        if (item == null) {
            return;
        }
        matrixStack.pushPose();
        matrixStack.translate(x, y, 0);
        matrixStack.scale((float) scale, (float) scale, 1);
        if (rotateCenter) {
            matrixStack.translate(DEFAULT_ITEM_SIZE / 2d, DEFAULT_ITEM_SIZE / 2d, 0);
            matrixStack.rotate(new Quaternionf().rotateLocalZ((float) Math.toRadians(rotation)));
            matrixStack.translate(-DEFAULT_ITEM_SIZE / 2d, -DEFAULT_ITEM_SIZE / 2d, 0);
        } else {
            matrixStack.rotate(new Quaternionf().rotateLocalZ((float) Math.toRadians(rotation)));
        }

        ItemStackRenderState renderState = new ItemStackRenderState();
        mc.getItemModelResolver().updateForTopItem(renderState, item, ItemDisplayContext.GUI, mc.level, mc.player, 0);

        try (SurfaceItemSeeThroughScope ignored = SurfaceItemSeeThroughScope.enter(seeThrough)) {
            matrixStack.pushPose();
            matrixStack.translate(DEFAULT_ITEM_SIZE / 2d, DEFAULT_ITEM_SIZE / 2d, 0);
            matrixStack.scale(1, -1, 1);
            matrixStack.scale(DEFAULT_ITEM_SIZE, DEFAULT_ITEM_SIZE, DEFAULT_ITEM_SIZE);
            matrixStack.scale(1, 1, FLAT_ITEM_DEPTH_SCALE);
            renderState.submit(matrixStack, collector, light, OverlayTexture.NO_OVERLAY, 0);

            matrixStack.popPose();

            if (overlay) {
                matrixStack.pushPose();
                matrixStack.translate(0, 0, OVERLAY_TEXT_Z_OFFSET);
                if (item.isBarVisible()) {
                    submitOverlayQuad(matrixStack, collector, seeThrough, 2, 13, 13, 2, 0xFF000000);
                    submitOverlayQuad(matrixStack, collector, seeThrough, 2, 13, item.getBarWidth(), 1,
                            0xFF000000 | item.getBarColor());
                }
                if (mc.player != null) {
                    float cooldown = mc.player.getCooldowns().getCooldownPercent(item, delta);
                    if (cooldown > 0) {
                        int top = Mth.floor(16.0f * (1.0f - cooldown));
                        int bottom = top + Mth.ceil(16.0f * cooldown);
                        submitOverlayQuad(matrixStack, collector, seeThrough, 0, top, 16, bottom - top, 0x7FFFFFFF);
                    }
                }
                matrixStack.popPose();

                String text = ovText != null ? ovText : (item.getCount() > 1 ? String.valueOf(item.getCount()) : null);
                if (text != null) {
                    Font font = mc.font;
                    // Text offset
                    float tx = DEFAULT_ITEM_SIZE + 1 - font.width(text);
                    float ty = 9;
                    matrixStack.pushPose();
                    matrixStack.translate(0, 0, OVERLAY_TEXT_Z_OFFSET);
                    collector.submitText(matrixStack, tx, ty, Component.literal(text).getVisualOrderText(), true,
                            seeThrough ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.POLYGON_OFFSET,
                            light, 0xFFFFFFFF, 0, 0);
                    matrixStack.popPose();
                }
            }
        }

        matrixStack.popPose();
    }

    @DocletIgnore
    public void render3DBack(PoseStack matrixStack, int light, boolean seeThrough, SubmitNodeCollector collector, float delta) {
        if (item == null || !overlay) {
            return;
        }
        String text = ovText != null ? ovText : (item.getCount() > 1 ? String.valueOf(item.getCount()) : null);
        if (text == null) {
            return;
        }

        Font font = mc.font;
        float tx = DEFAULT_ITEM_SIZE + 1 - font.width(text);
        float ty = 9;

        matrixStack.pushPose();
        matrixStack.translate(x, y, 0);
        matrixStack.scale((float) scale, (float) scale, 1);
        if (rotateCenter) {
            matrixStack.translate(DEFAULT_ITEM_SIZE / 2d, DEFAULT_ITEM_SIZE / 2d, 0);
        }
        matrixStack.rotate(new Quaternionf().rotateLocalZ((float) Math.toRadians(rotation)));
        if (rotateCenter) {
            matrixStack.translate(-DEFAULT_ITEM_SIZE / 2d, -DEFAULT_ITEM_SIZE / 2d, 0);
        }
        matrixStack.translate(0, 0, -OVERLAY_TEXT_Z_OFFSET);
        matrixStack.translate(tx + font.width(text) / 2d, ty + font.lineHeight / 2d, 0);
        matrixStack.rotate(new Quaternionf().rotateLocalY((float) Math.PI));
        matrixStack.translate(-tx - font.width(text) / 2d, -ty - font.lineHeight / 2d, 0);
        try (SurfaceItemSeeThroughScope ignored = SurfaceItemSeeThroughScope.enter(seeThrough)) {
            collector.submitText(matrixStack, tx, ty, Component.literal(text).getVisualOrderText(), true,
                    seeThrough ? Font.DisplayMode.SEE_THROUGH : Font.DisplayMode.POLYGON_OFFSET,
                    light, 0xFFFFFFFF, 0, 0);
        }
        matrixStack.popPose();
    }

    private static void submitOverlayQuad(PoseStack matrixStack, SubmitNodeCollector collector, boolean seeThrough,
                                          int x, int y, int width, int height, int color) {
        if (width <= 0 || height <= 0) {
            return;
        }
        float a = ((color >>> 24) & 0xFF) / 255.0f;
        float r = ((color >>> 16) & 0xFF) / 255.0f;
        float g = ((color >>> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;
        RenderType renderType = seeThrough ? OVERLAY_SEE_THROUGH_TYPE : OVERLAY_TYPE;
        collector.submitCustomGeometry(matrixStack, renderType, (pose, vertices) -> {
            vertices.addVertex(pose, x, y, 0).setColor(r, g, b, a);
            vertices.addVertex(pose, x + width, y, 0).setColor(r, g, b, a);
            vertices.addVertex(pose, x + width, y + height, 0).setColor(r, g, b, a);
            vertices.addVertex(pose, x, y + height, 0).setColor(r, g, b, a);
        });
    }

    @DocletIgnore
    public void render(GuiGraphicsExtractor drawContext, int mouseX, int mouseY, float delta, boolean is3dRender) {
        if (item == null) {
            return;
        }
        Matrix3x2fStack matrices = drawContext.pose();
        matrices.pushMatrix();
        setupMatrix(matrices, x, y, (float) scale, rotation, DEFAULT_ITEM_SIZE, DEFAULT_ITEM_SIZE, rotateCenter);
        Font textRenderer = Minecraft.getInstance().font;
        if (is3dRender) {
            // The item has an offset of 100 and item texts of 200. This will make them render at the correct position
            // by translating them back and scaling the item down to be flat
            // Translate by -0.1 = scaleZ * 100 to get it to the render in the plane
            matrices.translate(0, 0, matrices);
            // Don't make this to small, otherwise there will be z-fighting for items like anvils
            final float scaleZ = 0.001f;
            matrices.scale(1, 1, matrices);
            drawContext.item(item, x, y);
            matrices.scale(1, 1, matrices);
        } else {
            drawContext.item(item, x, y);
        }
        if (overlay) {
            if (is3dRender) {
                matrices.translate(0, 0, matrices);
            }
            drawContext.itemDecorations(mc.font, item, x, y, ovText);
        }
        matrices.popMatrix();
    }

    public Item setParent(IDraw2D<?> parent) {
        this.parent = parent;
        return this;
    }

    @Override
    public int getScaledWidth() {
        return (int) (scale * DEFAULT_ITEM_SIZE);
    }

    @Override
    public int getParentWidth() {
        return parent != null ? parent.getWidth() : mc.getWindow().getGuiScaledWidth();
    }

    @Override
    public int getScaledHeight() {
        return (int) (scale * DEFAULT_ITEM_SIZE);
    }

    @Override
    public int getParentHeight() {
        return parent != null ? parent.getHeight() : mc.getWindow().getGuiScaledHeight();
    }

    @Override
    public int getScaledLeft() {
        return x;
    }

    @Override
    public int getScaledTop() {
        return y;
    }

    @Override
    public Item moveTo(int x, int y) {
        return setPos(x, y);
    }

    /**
     * @author Etheradon
     * @since 1.8.4
     */
    public static final class Builder extends RenderElementBuilder<Item> implements Alignable<Builder> {
        private int x = 0;
        private int y = 0;
        private ItemStackHelper itemStack = new ItemStackHelper(ItemStack.EMPTY);
        private String ovText;
        private boolean overlay = false;
        private double scale = 1;
        private float rotation = 0;
        private boolean rotateCenter = true;
        private int zIndex = 0;

        public Builder(IDraw2D<?> draw2D) {
            super(draw2D);
        }

        /**
         * @param x the x position of the item
         * @return self for chaining.
         * @since 1.8.4
         */
        public Builder x(int x) {
            this.x = x;
            return this;
        }

        /**
         * @return the x position of the item.
         * @since 1.8.4
         */
        public int getX() {
            return x;
        }

        /**
         * @param y the y position of the item
         * @return self for chaining.
         * @since 1.8.4
         */
        public Builder y(int y) {
            this.y = y;
            return this;
        }

        /**
         * @return the y position of the item.
         * @since 1.8.4
         */
        public int getY() {
            return y;
        }

        /**
         * @param x the x position of the item
         * @param y the y position of the item
         * @return self for chaining.
         * @since 1.8.4
         */
        public Builder pos(int x, int y) {
            this.x = x;
            this.y = y;
            return this;
        }

        /**
         * @param item the item to draw
         * @return self for chaining.
         * @since 1.8.4
         */
        public Builder item(ItemStackHelper item) {
            if (item != null) {
                this.itemStack = item.copy();
            }
            return this;
        }

        /**
         * @param id the id of the item to draw
         * @return self for chaining.
         * @since 1.8.4
         */
        @DocletReplaceParams("id: CanOmitNamespace<ItemId>")
        public Builder item(String id) {
            this.itemStack = new ItemStackHelper(BuiltInRegistries.ITEM.getValue(RegistryHelper.parseIdentifier(id))
                    .getDefaultInstance());
            return this;
        }

        /**
         * @param id    the id of the item to draw
         * @param count the stack size
         * @return self for chaining.
         * @since 1.8.4
         */
        @DocletReplaceParams("id: ItemId, count: int")
        public Builder item(String id, int count) {
            this.itemStack = new ItemStackHelper(id, count);
            return this;
        }

        /**
         * @return the item to be drawn.
         * @since 1.8.4
         */
        public ItemStackHelper getItem() {
            return itemStack.copy();
        }

        /**
         * This also sets the overlay to be shown.
         *
         * @param overlayText the overlay text
         * @return self for chaining.
         * @since 1.8.4
         */
        public Builder overlayText(String overlayText) {
            this.ovText = overlayText;
            this.overlay = true;
            return this;
        }

        /**
         * @return the overlay text.
         * @since 1.8.4
         */
        public String getOverlayText() {
            return ovText;
        }

        /**
         * @param visible whether the overlay should be visible or not
         * @return self for chaining.
         * @since 1.8.4
         */
        public Builder overlayVisible(boolean visible) {
            this.overlay = visible;
            return this;
        }

        /**
         * @return {@code true} if the overlay should be visible, {@code false} otherwise.
         * @since 1.8.4
         */
        public boolean isOverlayVisible() {
            return overlay;
        }

        /**
         * @param scale the scale of the item
         * @return self for chaining.
         * @since 1.8.4
         */
        public Builder scale(double scale) {
            if (scale <= 0) {
                throw new IllegalArgumentException("Scale must be greater than 0");
            }
            this.scale = scale;
            return this;
        }

        /**
         * @return the scale of the item.
         * @since 1.8.4
         */
        public double getScale() {
            return scale;
        }

        /**
         * @param rotation the rotation (clockwise) of the item in degrees
         * @return self for chaining.
         * @since 1.8.4
         */
        public Builder rotation(double rotation) {
            this.rotation = (float) rotation;
            return this;
        }

        /**
         * @return the rotation (clockwise) of the item in degrees.
         * @since 1.8.4
         */
        public float getRotation() {
            return rotation;
        }

        /**
         * @param rotateCenter whether the item should be rotated around its center
         * @return self for chaining.
         * @since 1.8.4
         */
        public Builder rotateCenter(boolean rotateCenter) {
            this.rotateCenter = rotateCenter;
            return this;
        }

        /**
         * @return {@code true} if this item should be rotated around its center, {@code false}
         * otherwise.
         * @since 1.8.4
         */
        public boolean isRotatingCenter() {
            return rotateCenter;
        }

        /**
         * @param zIndex the z-index of the item
         * @return self for chaining.
         * @since 1.8.4
         */
        public Builder zIndex(int zIndex) {
            this.zIndex = zIndex;
            return this;
        }

        /**
         * @return the z-index of the item.
         * @since 1.8.4
         */
        public int getZIndex() {
            return zIndex;
        }

        @Override
        protected Item createElement() {
            return new Item(x, y, zIndex, itemStack, overlay, scale, rotation, ovText).setRotateCenter(rotateCenter)
                    .setParent(parent);
        }

        @Override
        public int getScaledWidth() {
            return (int) (DEFAULT_ITEM_SIZE * scale);
        }

        @Override
        public int getParentWidth() {
            return parent.getWidth();
        }

        @Override
        public int getScaledHeight() {
            return (int) (DEFAULT_ITEM_SIZE * scale);
        }

        @Override
        public int getParentHeight() {
            return parent.getHeight();
        }

        @Override
        public int getScaledLeft() {
            return x;
        }

        @Override
        public int getScaledTop() {
            return y;
        }

        @Override
        public Builder moveTo(int x, int y) {
            return pos(x, y);
        }

    }

}
