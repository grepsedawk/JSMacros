// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.client.api.helper;

import io.netty.buffer.Unpooled;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.BundleDelimiterPacket;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ClientboundStoreCookiePacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.GamePacketTypes;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.login.LoginProtocols;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.jar.JarFile;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class PacketConversionTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        PacketByteBufferHelper.init();
    }

    @Test
    void roundTripsPacketThroughBuffer() {
        var helper = new PacketByteBufferHelper(new ServerboundSetCarriedItemPacket(4));
        var packet = assertInstanceOf(ServerboundSetCarriedItemPacket.class, helper.toPacket());
        assertEquals(4, packet.getSlot());
    }

    @Test
    void decodesModifiedBufferByNameAndClass() {
        var helper = new PacketByteBufferHelper(new ServerboundSetCarriedItemPacket(4));
        assertEquals(4, helper.readShort());
        helper.clear().writeShort(7);
        var byName = assertInstanceOf(ServerboundSetCarriedItemPacket.class, helper.toPacket("UpdateSelectedSlotC2SPacket"));
        assertEquals(7, byName.getSlot());
        var byClass = new PacketByteBufferHelper().writeShort(2).toPacket(ServerboundSetCarriedItemPacket.class);
        assertEquals(2, assertInstanceOf(ServerboundSetCarriedItemPacket.class, byClass).getSlot());
    }

    @Test
    void roundTripsRegistryDependentPacket() {
        Holder<SoundEvent> sound = SoundEvents.UI_BUTTON_CLICK;
        var helper = new PacketByteBufferHelper(new ClientboundSoundPacket(sound, SoundSource.MASTER, 1, 2, 3, 0.5F, 1.5F, 42));
        var packet = assertInstanceOf(ClientboundSoundPacket.class, helper.toPacket());
        assertEquals(sound.unwrapKey(), packet.getSound().unwrapKey());
        assertEquals(SoundSource.MASTER, packet.getSource());
        assertEquals(42, packet.getSeed());
    }

    @Test
    void usesPacketCodecRatherThanAuxiliaryCodec() {
        Identifier key = Identifier.fromNamespaceAndPath("jsmacros", "cookie");
        byte[] payload = {1, 2, 3};
        var helper = new PacketByteBufferHelper(new ClientboundStoreCookiePacket(key, payload));
        var packet = assertInstanceOf(ClientboundStoreCookiePacket.class, helper.reset().toPacket());
        assertEquals(key, packet.key());
        assertArrayEquals(payload, packet.payload());
    }

    @Test
    void rejectsUnknownPacketNames() {
        var helper = new PacketByteBufferHelper();
        assertThrows(IllegalArgumentException.class, () -> helper.toPacket("NotAPacket"));
        assertThrows(IllegalArgumentException.class, () -> helper.sendPacket("NotAPacket"));
        assertThrows(IllegalArgumentException.class, () -> helper.receivePacket("NotAPacket"));
    }

    @Test
    void keepsPacketsWithoutStandaloneCodec() {
        var bundle = new ClientboundBundlePacket(List.of());
        var helper = new PacketByteBufferHelper(bundle);
        assertSame(bundle, helper.toPacket());
        assertEquals(0, helper.getRaw().readableBytes());
        assertThrows(UnsupportedOperationException.class, () -> new PacketByteBufferHelper().toPacket(ClientboundBundlePacket.class));
    }

    @Test
    void resetKeepsRegistryBuffer() {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));
        buffer.writeShort(9);
        var helper = new PacketByteBufferHelper(buffer);
        assertEquals(9, helper.readShort());
        helper.writeShort(5).reset();
        assertInstanceOf(RegistryFriendlyByteBuf.class, helper.getRaw());
        assertEquals(2, helper.getRaw().readableBytes());
        assertEquals(9, helper.readShort());
    }

    @Test
    void resolvesEveryConcreteWirePacket() throws Exception {
        var helper = new PacketByteBufferHelper();
        Set<String> problems = new TreeSet<>();
        for (Class<? extends Packet<?>> packetClass : concretePacketClasses()) {
            boolean bundleContainer = BundlePacket.class.isAssignableFrom(packetClass);
            boolean bundle = bundleContainer || BundleDelimiterPacket.class.isAssignableFrom(packetClass);
            if (bundleContainer) {
                if (helper.getPacketId(packetClass) != -1 || helper.isClientbound(packetClass) || helper.isServerbound(packetClass)) {
                    problems.add("bundle container reported as a wire packet: " + packetClass.getName());
                }
            } else if (helper.getPacketId(packetClass) < 0 || helper.isClientbound(packetClass) == helper.isServerbound(packetClass)) {
                problems.add("no protocol info: " + packetClass.getName());
            }
            if (PacketProtocols.hasCodec(packetClass) == bundle) {
                problems.add((bundle ? "unexpected codec: " : "no codec: ") + packetClass.getName());
            }
        }
        assertTrue(problems.isEmpty(), () -> String.join("\n", problems));
    }

    @SuppressWarnings("unchecked")
    private static List<Class<? extends Packet<?>>> concretePacketClasses() throws Exception {
        Path gameJar = Path.of(Packet.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        List<Class<? extends Packet<?>>> packets = new ArrayList<>();
        try (JarFile jar = new JarFile(gameJar.toFile())) {
            for (var entry : jar.stream().filter(entry -> entry.getName().startsWith("net/minecraft/network/protocol/"))
                    .filter(entry -> entry.getName().endsWith(".class")).toList()) {
                String className = entry.getName().substring(0, entry.getName().length() - 6).replace('/', '.');
                Class<?> packetClass = Class.forName(className, false, Packet.class.getClassLoader());
                if (Packet.class.isAssignableFrom(packetClass) && !Modifier.isAbstract(packetClass.getModifiers())
                        && !packetClass.isInterface()) {
                    packets.add((Class<? extends Packet<?>>) packetClass);
                }
            }
        }
        assertFalse(packets.isEmpty());
        return packets;
    }

    @Test
    void reportsPacketMetadataFromProtocols() {
        var helper = new PacketByteBufferHelper();

        assertTrue(helper.isServerbound(ServerboundSetCarriedItemPacket.class));
        assertFalse(helper.isClientbound(ServerboundSetCarriedItemPacket.class));
        assertEquals(ConnectionProtocol.PLAY.ordinal(), helper.getNetworkStateId(ServerboundSetCarriedItemPacket.class));
        assertEquals(protocolId(GameProtocols.SERVERBOUND_TEMPLATE, new ServerboundSetCarriedItemPacket(0).type()),
                helper.getPacketId(ServerboundSetCarriedItemPacket.class));

        assertTrue(helper.isClientbound(ClientboundSoundPacket.class));
        assertFalse(helper.isServerbound(ClientboundSoundPacket.class));
        assertEquals(protocolId(GameProtocols.CLIENTBOUND_TEMPLATE, GamePacketTypes.CLIENTBOUND_SOUND),
                helper.getPacketId(ClientboundSoundPacket.class));

        assertEquals(ConnectionProtocol.PLAY.ordinal(), helper.getNetworkStateId(ClientboundKeepAlivePacket.class));
        assertEquals(protocolId(GameProtocols.CLIENTBOUND_TEMPLATE, new ClientboundKeepAlivePacket(0).type()),
                helper.getPacketId(ClientboundKeepAlivePacket.class));

        assertTrue(helper.isServerbound(ServerboundHelloPacket.class));
        assertEquals(ConnectionProtocol.LOGIN.ordinal(), helper.getNetworkStateId(ServerboundHelloPacket.class));
        assertEquals(protocolId(LoginProtocols.SERVERBOUND_TEMPLATE, new ServerboundHelloPacket("jsmacros", UUID.randomUUID()).type()),
                helper.getPacketId(ServerboundHelloPacket.class));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void reportsUnknownPacketClassesAsUnknown() {
        var helper = new PacketByteBufferHelper();
        Class<? extends Packet<?>> notInProtocol = (Class) Packet.class;
        assertEquals(-1, helper.getPacketId(notInProtocol));
        assertEquals(-1, helper.getNetworkStateId(notInProtocol));
        assertFalse(helper.isClientbound(notInProtocol));
        assertFalse(helper.isServerbound(notInProtocol));
    }

    private static int protocolId(ProtocolInfo.DetailsProvider protocol, PacketType<?> type) {
        AtomicInteger found = new AtomicInteger(-1);
        protocol.details().listPackets((candidate, id) -> {
            if (candidate.equals(type)) {
                found.set(id);
            }
        });
        assertNotEquals(-1, found.get());
        return found.get();
    }
}
