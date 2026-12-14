// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.client.api.helper;

import com.mojang.serialization.Lifecycle;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundShowDialogPacket;
import net.minecraft.network.protocol.common.custom.BrandPayload;
import net.minecraft.network.protocol.configuration.ClientboundFinishConfigurationPacket;
import net.minecraft.network.protocol.game.ClientboundBundleDelimiterPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundLoginPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.CommonPlayerSpawnInfo;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.NoticeDialog;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import xyz.wagyourtail.jsmacros.client.util.Mc;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class PacketContextTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void joinPacketRetainsCapturedDimensionRegistryThroughDecodeAndReset() throws Exception {
        String lookupMethod = Arrays.stream(VanillaRegistries.class.getMethods())
                .anyMatch(method -> method.getName().equals("createWorldLookup")) ? "createWorldLookup" : "createLookup";
        var lookup = (HolderLookup.Provider) VanillaRegistries.class.getMethod(lookupMethod).invoke(null);
        var dimension = lookup.lookupOrThrow(Registries.DIMENSION_TYPE).listElements().findFirst().orElseThrow();
        var registry = new MappedRegistry<DimensionType>(Registries.DIMENSION_TYPE, Lifecycle.stable());
        var capturedDimension = registry.register(dimension.key(), dimension.value(), RegistrationInfo.BUILT_IN);
        registry.freeze();
        RegistryAccess registries = new RegistryAccess.ImmutableRegistryAccess(Stream.concat(
                builtins().registries(), Stream.of(new RegistryAccess.RegistryEntry<>(Registries.DIMENSION_TYPE, registry)))).freeze();
        ClientboundLoginPacket packet = joinPacket(capturedDimension);
        var helper = new PacketByteBufferHelper(packet, registries, ConnectionProtocol.PLAY);

        assertTrue(builtins().lookup(Registries.DIMENSION_TYPE).isEmpty());
        assertSame(capturedDimension, assertInstanceOf(ClientboundLoginPacket.class, helper.toPacket())
                .commonPlayerSpawnInfo().dimensionType());
        assertSame(capturedDimension, assertInstanceOf(ClientboundLoginPacket.class, helper.reset().toPacket())
                .commonPlayerSpawnInfo().dimensionType());
    }

    @Test
    void configurationDialogUsesContextFreeBytes() {
        var dialog = new NoticeDialog(new CommonDialogData(Component.literal("Test"), Optional.empty(), true, false,
                DialogAction.CLOSE, List.of(), List.of()), NoticeDialog.DEFAULT_ACTION);
        var packet = new ClientboundShowDialogPacket(Holder.direct(dialog));
        var expected = Unpooled.buffer();
        ClientboundShowDialogPacket.CONTEXT_FREE_STREAM_CODEC.encode(expected, packet);
        var helper = new PacketByteBufferHelper(packet, builtins(), ConnectionProtocol.CONFIGURATION);

        assertArrayEquals(ByteBufUtil.getBytes(expected), ByteBufUtil.getBytes(helper.getRaw()));
        var decoded = assertInstanceOf(ClientboundShowDialogPacket.class, helper.toPacket());
        assertEquals("Test", decoded.dialog().value().common().title().getString());
        assertEquals("Test", assertInstanceOf(ClientboundShowDialogPacket.class, helper.reset().toPacket())
                .dialog().value().common().title().getString());
    }

    @Test
    void configurationPayloadMatchesConfigurationCodec() {
        var packet = new ClientboundCustomPayloadPacket(new BrandPayload("test"));
        var expected = new RegistryFriendlyByteBuf(Unpooled.buffer(), builtins());
        ClientboundCustomPayloadPacket.CONFIG_STREAM_CODEC.encode(expected, packet);
        var helper = new PacketByteBufferHelper(packet, builtins(), ConnectionProtocol.CONFIGURATION);

        assertArrayEquals(ByteBufUtil.getBytes(expected), ByteBufUtil.getBytes(helper.getRaw()));
        assertEquals(packet.payload(), assertInstanceOf(ClientboundCustomPayloadPacket.class, helper.toPacket()).payload());
        assertEquals(packet.payload(), assertInstanceOf(ClientboundCustomPayloadPacket.class, helper.reset().toPacket()).payload());
    }

    @Test
    void resetCopiesReadablePayloadWithoutOverwritingCallerHeader() {
        var source = new RegistryFriendlyByteBuf(Unpooled.buffer(), builtins());
        source.writeInt(0x12345678).writeShort(9);
        source.readerIndex(4);
        var helper = new PacketByteBufferHelper(source);
        helper.readShort();
        int readerIndex = source.readerIndex();
        int writerIndex = source.writerIndex();

        helper.reset();
        assertNotSame(source, helper.getRaw());
        assertEquals(0x12345678, source.getInt(0));
        assertEquals(readerIndex, source.readerIndex());
        assertEquals(writerIndex, source.writerIndex());
        assertEquals(9, helper.readShort());
        helper.getRaw().setShort(0, 5);
        assertEquals(9, source.getShort(4));
    }

    @Test
    void resetOfReadOnlyRegistryBufferProducesWritableIndependentCopy() {
        var bytes = Unpooled.buffer().writeInt(0x12345678).writeShort(9);
        bytes.readerIndex(4);
        var source = new RegistryFriendlyByteBuf(bytes.asReadOnly(), builtins());
        var helper = new PacketByteBufferHelper(source);

        helper.reset();
        assertFalse(helper.getRaw().isReadOnly());
        helper.getRaw().setShort(0, 5);
        assertEquals(5, helper.readShort());
        assertEquals(0x12345678, source.getInt(0));
        assertEquals(9, source.getShort(4));
    }

    @Test
    void resetPreservesSourceRegistryAndSeparateIdMap() throws Exception {
        var sounds = new MappedRegistry<SoundEvent>(Registries.SOUND_EVENT, Lifecycle.stable());
        var sound = sounds.register(ResourceKey.create(Registries.SOUND_EVENT,
                Identifier.fromNamespaceAndPath("test", "captured")),
                SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("test", "captured")), RegistrationInfo.BUILT_IN);
        sounds.freeze();
        RegistryAccess registries = new RegistryAccess.ImmutableRegistryAccess(List.of(sounds)).freeze();
        var source = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
        try {
            var registryProvider = RegistryFriendlyByteBuf.class.getMethod("registries").getReturnType();
            var idProvider = RegistryFriendlyByteBuf.class.getMethod("ids").getReturnType();
            source = RegistryFriendlyByteBuf.class.getConstructor(ByteBuf.class, registryProvider, idProvider)
                    .newInstance(Unpooled.buffer(), RegistryAccess.EMPTY, registries);
        } catch (NoSuchMethodException ignored) {
        }
        var packet = new ClientboundSoundPacket(sound, SoundSource.MASTER, 1, 2, 3, 1, 1, 42);
        ClientboundSoundPacket.STREAM_CODEC.encode(source, packet);
        var helper = new PacketByteBufferHelper(source);
        helper.reset();

        assertSame(sound, assertInstanceOf(ClientboundSoundPacket.class, helper.toPacket(ClientboundSoundPacket.class)).getSound());
        assertSame(sound, ClientboundSoundPacket.STREAM_CODEC.decode(
                Mc.registryBuffer(source, helper.reset().getRaw().copy())).getSound());
    }

    @Test
    void noArgReceiveReplaysEditedBytesAtEofWithoutMovingCursor() {
        var helper = new RecordingHelper(new ClientboundKeepAlivePacket(1));
        assertEquals(1, helper.readLong());
        helper.getRaw().setLong(0, 9);
        int cursor = helper.readerIndex();

        assertSame(helper, helper.receivePacket());
        assertEquals(9, assertInstanceOf(ClientboundKeepAlivePacket.class, helper.dispatched).getId());
        assertEquals(cursor, helper.readerIndex());
    }

    @Test
    void noArgSendReplaysEditedBytesAtEofWithoutMovingCursor() {
        var helper = new RecordingHelper(new ServerboundSetCarriedItemPacket(1));
        assertEquals(1, helper.readShort());
        helper.getRaw().setShort(0, 9);
        int cursor = helper.readerIndex();

        assertSame(helper, helper.sendPacket());
        assertEquals(9, assertInstanceOf(ServerboundSetCarriedItemPacket.class, helper.dispatched).getSlot());
        assertEquals(cursor, helper.readerIndex());
    }

    @Test
    void failedReplayRestoresCursorAndDoesNotDispatch() {
        var helper = new RecordingHelper(new ClientboundKeepAlivePacket(1));
        helper.getRaw().setIndex(1, 2);

        assertThrows(IndexOutOfBoundsException.class, helper::receivePacket);
        assertEquals(1, helper.readerIndex());
        assertNull(helper.dispatched);
    }

    @Test
    void directReceiveRejectsBundleDelimiterWithoutChangingWireMetadata() {
        var helper = new PacketByteBufferHelper(new ClientboundBundleDelimiterPacket());

        assertThrows(UnsupportedOperationException.class, helper::receivePacket);
        assertTrue(helper.getPacketId(ClientboundBundleDelimiterPacket.class) >= 0);
        assertTrue(helper.isClientbound(ClientboundBundleDelimiterPacket.class));
        assertDoesNotThrow(() -> PacketProtocols.requireCompatible(ClientboundBundlePacket.class,
                ConnectionProtocol.PLAY, PacketFlow.CLIENTBOUND));
    }

    @Test
    void dispatchRejectsWrongFlowAndNonPlayPacketsBeforeTouchingConnection() {
        assertThrows(IllegalArgumentException.class,
                () -> new PacketByteBufferHelper(new ServerboundSetCarriedItemPacket(1)).receivePacket());
        assertThrows(IllegalArgumentException.class,
                () -> new PacketByteBufferHelper(new ClientboundKeepAlivePacket(1)).sendPacket());
        assertThrows(IllegalArgumentException.class,
                () -> new PacketByteBufferHelper(ClientboundFinishConfigurationPacket.INSTANCE).receivePacket());
        assertThrows(IllegalArgumentException.class,
                () -> new PacketByteBufferHelper(new ServerboundHelloPacket("test", java.util.UUID.randomUUID())).sendPacket());
        assertDoesNotThrow(() -> PacketProtocols.requireCompatible(ClientboundKeepAlivePacket.class,
                ConnectionProtocol.PLAY, PacketFlow.CLIENTBOUND));
        assertDoesNotThrow(() -> PacketProtocols.requireCompatible(ClientboundKeepAlivePacket.class,
                ConnectionProtocol.CONFIGURATION, PacketFlow.CLIENTBOUND));
    }

    private static RegistryAccess builtins() {
        return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    private static ClientboundLoginPacket joinPacket(Holder<DimensionType> dimension) throws Exception {
        RecordComponent[] spawnFields = CommonPlayerSpawnInfo.class.getRecordComponents();
        Object[] spawnValues = new Object[spawnFields.length];
        for (int i = 0; i < spawnFields.length; i++) {
            spawnValues[i] = switch (spawnFields[i].getName()) {
                case "dimensionType" -> dimension;
                case "dimension" -> Level.OVERWORLD;
                case "seed" -> 42L;
                case "gameType" -> GameType.SURVIVAL;
                case "previousGameType" -> spawnFields[i].getType() == Optional.class ? Optional.empty() : GameType.SURVIVAL;
                case "lastDeathLocation" -> Optional.empty();
                case "isDebug", "isFlat" -> false;
                case "portalCooldown", "seaLevel" -> 0;
                default -> throw new AssertionError(spawnFields[i].getName());
            };
        }
        var spawn = CommonPlayerSpawnInfo.class.getConstructor(Arrays.stream(spawnFields).map(RecordComponent::getType)
                .toArray(Class<?>[]::new)).newInstance(spawnValues);
        RecordComponent[] fields = ClientboundLoginPacket.class.getRecordComponents();
        Object[] values = new Object[fields.length];
        for (int i = 0; i < fields.length; i++) {
            values[i] = switch (fields[i].getName()) {
                case "commonPlayerSpawnInfo" -> spawn;
                case "levels" -> Set.of(Level.OVERWORLD);
                case "playerId", "maxPlayers", "chunkRadius", "simulationDistance" -> 1;
                case "hardcore", "reducedDebugInfo", "showDeathScreen", "doLimitedCrafting", "onlineMode", "enforcesSecureChat" -> false;
                default -> throw new AssertionError(fields[i].getName());
            };
        }
        return ClientboundLoginPacket.class.getConstructor(Arrays.stream(fields).map(RecordComponent::getType)
                .toArray(Class<?>[]::new)).newInstance(values);
    }

    private static final class RecordingHelper extends PacketByteBufferHelper {
        private Packet<?> dispatched;

        private RecordingHelper(Packet<?> packet) {
            super(packet);
        }

        @Override
        void handle(Packet<?> packet) {
            dispatched = packet;
        }

        @Override
        void send(Packet<?> packet) {
            dispatched = packet;
        }
    }
}
