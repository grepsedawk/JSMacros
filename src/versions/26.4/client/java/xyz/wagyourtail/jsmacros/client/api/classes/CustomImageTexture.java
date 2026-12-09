// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.client.api.classes;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import java.nio.file.Path;

final class CustomImageTexture implements TextureProvider<CustomImageTexture.Lease, TextureResources> {
    private final NativeImage pixels;
    private final TextureResources texture;
    private int references;
    private boolean closed;

    CustomImageTexture(String name, int width, int height) {
        pixels = new NativeImage(width, height, true);
        GpuDevice device = RenderSystem.getDevice();
        GpuTexture gpuTexture = device.createTexture(() -> name, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, GpuFormat.RGBA8_UNORM, width, height, 1, 1);
        texture = new TextureResources(gpuTexture, device.createTextureView(gpuTexture), RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST));
    }

    void register(Identifier identifier) {
        var manager = Minecraft.getInstance().getTextureManager();
        manager.registerProvider(identifier, this);
        manager.getTexture(identifier);
    }

    NativeImage pixels() {
        return pixels;
    }

    void upload() {
        pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), texture.texture());
    }

    @Override
    public Lease prepareState(ResourceManager resourceManager, Identifier identifier) {
        return missingState();
    }

    @Override
    public Lease missingState() {
        return new Lease(tryRetain());
    }

    @Override
    public TextureResources createTexture(Lease state, Identifier identifier) {
        if (!tryRetain()) throw new IllegalStateException("Texture is closed");
        return texture;
    }

    @Override
    public void dumpContents(Identifier identifier, Path path, TextureResources handle) {
        handle.dumpContents(identifier, path);
    }

    @Override
    public void releaseTexture(TextureResources handle) {
        release();
    }

    private synchronized boolean tryRetain() {
        if (closed) return false;
        references++;
        return true;
    }

    private synchronized void release() {
        if (--references == 0) {
            closed = true;
            Minecraft.getInstance().execute(() -> {
                texture.close();
                pixels.close();
            });
        }
    }

    final class Lease implements TextureProvider.IntermediaryResources {
        private final boolean retained;

        private Lease(boolean retained) {
            this.retained = retained;
        }

        @Override
        public void close() {
            if (retained) release();
        }
    }
}
