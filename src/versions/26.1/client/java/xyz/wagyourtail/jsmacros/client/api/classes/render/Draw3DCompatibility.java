// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.client.api.classes.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import xyz.wagyourtail.doclet.DocletIgnore;
import xyz.wagyourtail.jsmacros.client.util.ImmediateSubmitNodeCollector;

public interface Draw3DCompatibility {
    @DocletIgnore
    void render(PoseStack matrices, SubmitNodeCollector collector, float tickDelta);

    @DocletIgnore
    default void render(PoseStack matrices, MultiBufferSource buffers, SubmitNodeCollector collector, float tickDelta) {
        render(matrices, new ImmediateSubmitNodeCollector(collector, buffers), tickDelta);
    }
}
