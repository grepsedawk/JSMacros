// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.client.api.helper;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.configuration.ClientboundFinishConfigurationPacket;
import net.minecraft.network.protocol.game.ClientboundBundleDelimiterPacket;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.jar.JarFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PacketRegistryTest {
    @Test
    void registersEveryConcreteVanillaPacket() throws Exception {
        PacketByteBufferHelper.init();
        Map<String, Class<? extends Packet<?>>> packets = registry("PACKETS");
        Set<Class<?>> concretePackets = new HashSet<>();
        Path gameJar = Path.of(Packet.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        try (JarFile jar = new JarFile(gameJar.toFile())) {
            for (var entry : jar.stream().filter(entry -> entry.getName().startsWith("net/minecraft/network/protocol/"))
                    .filter(entry -> entry.getName().endsWith(".class")).toList()) {
                String className = entry.getName().substring(0, entry.getName().length() - 6).replace('/', '.');
                Class<?> packetClass = Class.forName(className, false, Packet.class.getClassLoader());
                if (Packet.class.isAssignableFrom(packetClass) && !Modifier.isAbstract(packetClass.getModifiers())
                        && !packetClass.isInterface()) {
                    concretePackets.add(packetClass);
                }
            }
        }
        assertFalse(concretePackets.isEmpty());
        concretePackets.removeAll(packets.values());
        assertTrue(concretePackets.isEmpty(), () -> "Unregistered vanilla packets: " + concretePackets);
        assertTrue(packets.values().stream().allMatch(Packet.class::isAssignableFrom));
    }

    @Test
    void preservesNamesAndHasUnambiguousReverseLookup() throws Exception {
        PacketByteBufferHelper.init();
        Map<String, Class<? extends Packet<?>>> packets = registry("PACKETS");
        Map<Class<? extends Packet<?>>, String> names = registry("PACKET_NAMES");
        assertEquals(packets.size(), new HashSet<>(packets.values()).size(), "Duplicate packet class aliases");
        assertEquals(packets.size(), names.size());
        packets.forEach((name, packetClass) -> assertEquals(name, names.get(packetClass)));
        assertEquals("ReadyS2CPacket", PacketByteBufferHelper.getPacketName(ClientboundFinishConfigurationPacket.INSTANCE));
        assertEquals("BundleDelimiterS2CPacket", PacketByteBufferHelper.getPacketName(new ClientboundBundleDelimiterPacket()));
        assertEquals("ServerboundClientTickEndPacket", PacketByteBufferHelper.getPacketName(ServerboundClientTickEndPacket.INSTANCE));
        assertEquals("net.minecraft.network.protocol.game.ClientboundMoveEntityPacket$PosRot",
                packets.get("EntityS2CPacket$RotateAndMoveRelative").getName());
        assertEquals("net.minecraft.network.protocol.game.ServerboundMovePlayerPacket$PosRot",
                packets.get("PlayerMoveC2SPacket$Full").getName());
        for (Class<? extends Packet<?>> packetClass : packets.values()) {
            if (packetClass.getSimpleName().equals("ServerboundSpectateEntityPacket")
                    || packetClass.getSimpleName().equals("ServerboundSpectatorActionPacket")) {
                assertEquals(packetClass.getSimpleName(), names.get(packetClass));
            }
        }
    }

    @Test
    void initializationIsIdempotent() throws Exception {
        PacketByteBufferHelper.init();
        Map<String, Class<? extends Packet<?>>> packets = registry("PACKETS");
        Map<Class<? extends Packet<?>>, String> names = registry("PACKET_NAMES");
        Map<String, Class<? extends Packet<?>>> expectedPackets = new HashMap<>(packets);
        Map<Class<? extends Packet<?>>, String> expectedNames = new HashMap<>(names);
        PacketByteBufferHelper.init();
        assertEquals(expectedPackets, packets);
        assertEquals(expectedNames, names);
    }

    @SuppressWarnings("unchecked")
    private static <K, V> Map<K, V> registry(String name) throws ReflectiveOperationException {
        Field field = PacketByteBufferHelper.class.getDeclaredField(name);
        field.setAccessible(true);
        return (Map<K, V>) field.get(null);
    }
}
