// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.client.api.classes;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

final class CustomImageTexture {
    private final DynamicTexture texture;

    CustomImageTexture(String name, int width, int height) {
        texture = new DynamicTexture(name, width, height, true);
    }

    void register(Identifier identifier) {
        Minecraft.getInstance().getTextureManager().register(identifier, texture);
    }

    NativeImage pixels() {
        return texture.getPixels();
    }

    void upload() {
        texture.upload();
    }
}
