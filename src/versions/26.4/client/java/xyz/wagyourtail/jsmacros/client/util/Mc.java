// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.client.util;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.ArgumentType;
import io.netty.buffer.ByteBuf;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementTree;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.arguments.TeamColorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.network.protocol.game.ServerboundPunchPacket;
import net.minecraft.network.protocol.login.ClientboundKeyPacket;
import net.minecraft.network.protocol.login.ClientboundSetupCompressionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import xyz.wagyourtail.jsmacros.core.MethodWrapper;

import java.io.File;
import java.security.PublicKey;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

public final class Mc {
    public static final String HUD_SET_TITLE = "Lnet/minecraft/client/gui/Hud;setTitle(Lnet/minecraft/network/chat/Component;)V";
    public static final String HUD_SET_SUBTITLE = "Lnet/minecraft/client/gui/Hud;setSubtitle(Lnet/minecraft/network/chat/Component;)V";
    public static final String HUD_SET_OVERLAY_MESSAGE = "Lnet/minecraft/client/gui/Hud;setOverlayMessage(Lnet/minecraft/network/chat/Component;Z)V";

    private Mc() {
    }

    public static Screen screen(Minecraft mc) {
        return mc.gui.screen();
    }

    public static void setScreen(Minecraft mc, Screen screen) {
        mc.gui.setScreen(screen);
    }

    public static Overlay overlay(Minecraft mc) {
        return mc.gui.overlay();
    }

    public static BossHealthOverlay bossOverlay(Minecraft mc) {
        return mc.gui.hud.getBossOverlay();
    }

    public static PlayerTabOverlay tabList(Minecraft mc) {
        return mc.gui.hud.getTabList();
    }

    public static ChatComponent chat(Minecraft mc) {
        return mc.gui.hud.getChat();
    }

    public static void setTitle(Minecraft mc, Component title) {
        mc.gui.hud.setTitle(title);
    }

    public static void setSubtitle(Minecraft mc, Component subtitle) {
        mc.gui.hud.setSubtitle(subtitle);
    }

    public static void setTitleTimes(Minecraft mc, int fadeIn, int stay, int fadeOut) {
        mc.gui.hud.setTimes(fadeIn, stay, fadeOut);
    }

    public static void setOverlayMessage(Minecraft mc, Component message, boolean tinted) {
        mc.gui.hud.setOverlayMessage(message, tinted);
    }

    public static ToastManager toastManager(Minecraft mc) {
        return mc.gui.toastManager();
    }

    public static void addSystemToast(Minecraft mc, ToastManager toasts, Component title, Component description) {
        SystemToast.add(toasts, SystemToast.SystemToastId.PERIODIC_NOTIFICATION, title, description);
    }

    public static Camera mainCamera(Minecraft mc) {
        return mc.gameRenderer.mainCamera();
    }

    public static RenderTarget mainRenderTarget(Minecraft mc) {
        return mc.gameRenderer.mainRenderTarget();
    }

    public static ArgumentType<?> colorArgument() {
        return TeamColorArgument.teamColor();
    }

    public static boolean isInstantaneous(MobEffect effect) {
        return effect.isInstantaneous();
    }

    public static String speleothemThickness(BlockState state) {
        return state.getValue(BlockStateProperties.SPELEOTHEM_THICKNESS).getSerializedName();
    }

    public static Item whiteBanner() {
        return Items.BANNER.white();
    }

    public static ChatFormatting formattingById(int id) {
        return id >= 0 && id < ChatFormatting.values().length ? ChatFormatting.values()[id] : null;
    }

    public static int formattingColor(ChatFormatting formatting) {
        TextColor color = TextColor.fromLegacyFormat(formatting);
        return color == null ? -1 : color.getValue();
    }

    public static RegistryFriendlyByteBuf registryBuffer(RegistryFriendlyByteBuf source, ByteBuf bytes) {
        return new RegistryFriendlyByteBuf(bytes, source.registries(), source.ids());
    }

    public static <T> void writeCollection(FriendlyByteBuf buf, Collection<T> collection, MethodWrapper<FriendlyByteBuf, T, ?, ?> writer) {
        buf.writeVarInt(collection.size());
        for (T value : collection) {
            writer.accept(buf, value);
        }
    }

    public static <T> List<T> readList(FriendlyByteBuf buf, MethodWrapper<FriendlyByteBuf, ?, T, ?> reader) {
        int size = buf.readVarInt();
        List<T> values = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            values.add(reader.apply(buf));
        }
        return values;
    }

    public static void writeIntList(FriendlyByteBuf buf, Collection<Integer> list) {
        buf.writeVarInt(list.size());
        for (int value : list) {
            buf.writeVarInt(value);
        }
    }

    public static IntList readIntList(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        IntList values = new IntArrayList(size);
        for (int i = 0; i < size; i++) {
            values.add(buf.readVarInt());
        }
        return values;
    }

    public static <K, V> void writeMap(FriendlyByteBuf buf, Map<K, V> map, MethodWrapper<FriendlyByteBuf, K, ?, ?> keyWriter, MethodWrapper<FriendlyByteBuf, V, ?, ?> valueWriter) {
        buf.writeVarInt(map.size());
        for (Map.Entry<K, V> entry : map.entrySet()) {
            keyWriter.accept(buf, entry.getKey());
            valueWriter.accept(buf, entry.getValue());
        }
    }

    public static <K, V> Map<K, V> readMap(FriendlyByteBuf buf, MethodWrapper<FriendlyByteBuf, ?, K, ?> keyReader, MethodWrapper<FriendlyByteBuf, ?, V, ?> valueReader) {
        int size = buf.readVarInt();
        Map<K, V> values = new HashMap<>(size);
        for (int i = 0; i < size; i++) {
            values.put(keyReader.apply(buf), valueReader.apply(buf));
        }
        return values;
    }

    public static void writeInstant(FriendlyByteBuf buf, Instant instant) {
        ByteBufCodecs.INSTANT.encode(buf, instant);
    }

    public static Instant readInstant(FriendlyByteBuf buf) {
        return ByteBufCodecs.INSTANT.decode(buf);
    }

    public static void writePublicKey(FriendlyByteBuf buf, PublicKey key) {
        ByteBufCodecs.X509_RSA_PUBLIC_KEY.encode(buf, key);
    }

    public static PublicKey readPublicKey(FriendlyByteBuf buf) {
        return ByteBufCodecs.X509_RSA_PUBLIC_KEY.decode(buf);
    }

    public static void writeBlockHitResult(FriendlyByteBuf buf, BlockHitResult hitResult) {
        BlockHitResult.STREAM_CODEC.encode(buf, hitResult);
    }

    public static BlockHitResult readBlockHitResult(FriendlyByteBuf buf) {
        return BlockHitResult.STREAM_CODEC.decode(buf);
    }

    public static Class<? extends Packet<?>> swingPacket() {
        return ServerboundPunchPacket.class;
    }

    public static Class<? extends Packet<?>> loginHelloPacket() {
        return ClientboundKeyPacket.class;
    }

    public static Class<? extends Packet<?>> loginCompressionPacket() {
        return ClientboundSetupCompressionPacket.class;
    }

    public static int takeItemEntityId(ClientboundTakeItemEntityPacket packet) {
        return packet.itemId();
    }

    public static int takeItemPlayerId(ClientboundTakeItemEntityPacket packet) {
        return packet.playerId();
    }

    public static int takeItemAmount(ClientboundTakeItemEntityPacket packet) {
        return packet.amount();
    }

    public static int chunkX(ClientboundLevelChunkWithLightPacket packet) {
        return packet.x();
    }

    public static int chunkZ(ClientboundLevelChunkWithLightPacket packet) {
        return packet.z();
    }

    public static BlockPos immutablePos(BlockPos pos) {
        return pos.immutable();
    }

    public static void setVisible(AbstractWidget widget, boolean visible) {
        widget.setVisible(visible);
    }

    public static Stream<AdvancementNode> advancementTasks(AdvancementTree tree) {
        return StreamSupport.stream(tree.tasks().spliterator(), false);
    }

    public static AABB cullingBox(Display display) {
        return display.getInterpolatedBoundingBox(0);
    }

    public static void openFile(File file) {
        Blaze3D.openUri(file.toURI());
    }

    public static InputConstants.Type keyboardInputType() {
        return InputConstants.Type.KEYBOARD;
    }

    public static Identifier lootKey(Holder<LootTable> lootTable) {
        return lootTable.unwrapKey().orElseThrow().identifier();
    }
}
