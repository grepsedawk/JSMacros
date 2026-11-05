// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.client.util;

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
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.network.protocol.game.ServerboundSwingPacket;
import net.minecraft.network.protocol.login.ClientboundHelloPacket;
import net.minecraft.network.protocol.login.ClientboundLoginCompressionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Util;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Display;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import xyz.wagyourtail.jsmacros.client.mixin.access.MixinAdvancementTree;
import xyz.wagyourtail.jsmacros.core.MethodWrapper;

import java.io.File;
import java.security.PublicKey;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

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
        return new RegistryFriendlyByteBuf(bytes, source.registryAccess());
    }

    public static <T> void writeCollection(FriendlyByteBuf buf, Collection<T> collection, MethodWrapper<FriendlyByteBuf, T, ?, ?> writer) {
        buf.writeCollection(collection, writer::accept);
    }

    public static <T> List<T> readList(FriendlyByteBuf buf, MethodWrapper<FriendlyByteBuf, ?, T, ?> reader) {
        return buf.readList(reader::apply);
    }

    public static void writeIntList(FriendlyByteBuf buf, Collection<Integer> list) {
        buf.writeIntIdList(new IntArrayList(list));
    }

    public static IntList readIntList(FriendlyByteBuf buf) {
        return buf.readIntIdList();
    }

    public static <K, V> void writeMap(FriendlyByteBuf buf, Map<K, V> map, MethodWrapper<FriendlyByteBuf, K, ?, ?> keyWriter, MethodWrapper<FriendlyByteBuf, V, ?, ?> valueWriter) {
        buf.writeMap(map, keyWriter::accept, valueWriter::accept);
    }

    public static <K, V> Map<K, V> readMap(FriendlyByteBuf buf, MethodWrapper<FriendlyByteBuf, ?, K, ?> keyReader, MethodWrapper<FriendlyByteBuf, ?, V, ?> valueReader) {
        return buf.readMap(keyReader::apply, valueReader::apply);
    }

    public static void writeInstant(FriendlyByteBuf buf, Instant instant) {
        buf.writeInstant(instant);
    }

    public static Instant readInstant(FriendlyByteBuf buf) {
        return buf.readInstant();
    }

    public static void writePublicKey(FriendlyByteBuf buf, PublicKey key) {
        buf.writePublicKey(key);
    }

    public static PublicKey readPublicKey(FriendlyByteBuf buf) {
        return buf.readPublicKey();
    }

    public static void writeBlockHitResult(FriendlyByteBuf buf, BlockHitResult hitResult) {
        buf.writeBlockHitResult(hitResult);
    }

    public static BlockHitResult readBlockHitResult(FriendlyByteBuf buf) {
        return buf.readBlockHitResult();
    }

    public static Class<? extends Packet<?>> swingPacket() {
        return ServerboundSwingPacket.class;
    }

    public static Class<? extends Packet<?>> loginHelloPacket() {
        return ClientboundHelloPacket.class;
    }

    public static Class<? extends Packet<?>> loginCompressionPacket() {
        return ClientboundLoginCompressionPacket.class;
    }

    public static int takeItemEntityId(ClientboundTakeItemEntityPacket packet) {
        return packet.getItemId();
    }

    public static int takeItemPlayerId(ClientboundTakeItemEntityPacket packet) {
        return packet.getPlayerId();
    }

    public static int takeItemAmount(ClientboundTakeItemEntityPacket packet) {
        return packet.getAmount();
    }

    public static int chunkX(ClientboundLevelChunkWithLightPacket packet) {
        return packet.getX();
    }

    public static int chunkZ(ClientboundLevelChunkWithLightPacket packet) {
        return packet.getZ();
    }

    public static BlockPos immutablePos(BlockPos pos) {
        return new BlockPos(pos);
    }

    public static void setVisible(AbstractWidget widget, boolean visible) {
        widget.visible = visible;
    }

    public static Stream<AdvancementNode> advancementTasks(AdvancementTree tree) {
        return ((MixinAdvancementTree) tree).getTasks().stream();
    }

    public static AABB cullingBox(Display display) {
        return display.getBoundingBoxForCulling();
    }

    public static void openFile(File file) {
        Util.getPlatform().openFile(file);
    }

    public static InputConstants.Type keyboardInputType() {
        return InputConstants.Type.KEYSYM;
    }

    public static Identifier lootKey(ResourceKey<LootTable> lootTable) {
        return lootTable.identifier();
    }
}
