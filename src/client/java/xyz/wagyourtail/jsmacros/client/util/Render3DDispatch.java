// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.client.util;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import xyz.wagyourtail.jsmacros.client.api.classes.render.components.RenderElement;

public final class Render3DDispatch {
    private Render3DDispatch() {
    }

    public static void render(RenderElement element, PoseStack matrices, int light, boolean seeThrough, SubmitNodeCollector collector, float delta) {
        element.render3D(matrices, light, seeThrough, collector, delta);
    }
}
