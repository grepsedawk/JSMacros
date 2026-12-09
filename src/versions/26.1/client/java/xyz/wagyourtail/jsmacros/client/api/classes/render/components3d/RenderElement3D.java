package xyz.wagyourtail.jsmacros.client.api.classes.render.components3d;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import xyz.wagyourtail.jsmacros.client.util.ImmediateSubmitNodeCollector;
import org.jetbrains.annotations.NotNull;
import xyz.wagyourtail.doclet.DocletIgnore;

public interface RenderElement3D<T extends RenderElement3D<?>> extends Comparable<RenderElement3D<?>> {

    @DocletIgnore
    default void render(PoseStack matrices, SubmitNodeCollector collector, float tickDelta) {
        if (ImmediateSubmitNodeCollector.isForwardedBy(collector, this)) {
            throw new AbstractMethodError(getClass().getName() + " must implement render");
        }
        render(matrices, ImmediateSubmitNodeCollector.bufferSource(collector), collector, tickDelta);
    }

    @DocletIgnore
    default void render(PoseStack matrices, MultiBufferSource buffers, SubmitNodeCollector collector, float tickDelta) {
        render(matrices, new ImmediateSubmitNodeCollector(collector, buffers, this), tickDelta);
    }

    @Override
    default int compareTo(@NotNull RenderElement3D o) {
        int i = this.getClass().getCanonicalName().compareTo(o.getClass().getCanonicalName());
        if (i == 0) {
            i = this.compareToSame((T) o);
        }
        return i;
    }

    int compareToSame(T other);
}