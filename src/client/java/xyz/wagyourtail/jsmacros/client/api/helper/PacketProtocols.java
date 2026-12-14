// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.client.api.helper;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.PacketType;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ClientboundShowDialogPacket;
import net.minecraft.network.protocol.common.CommonPacketTypes;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.configuration.ConfigurationPacketTypes;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.network.protocol.cookie.CookiePacketTypes;
import net.minecraft.network.protocol.game.GamePacketTypes;
import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.network.protocol.handshake.HandshakePacketTypes;
import net.minecraft.network.protocol.handshake.HandshakeProtocols;
import net.minecraft.network.protocol.login.LoginPacketTypes;
import net.minecraft.network.protocol.login.LoginProtocols;
import net.minecraft.network.protocol.ping.PingPacketTypes;
import net.minecraft.network.protocol.status.StatusPacketTypes;
import net.minecraft.network.protocol.status.StatusProtocols;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

final class PacketProtocols {
    private static final List<String> PREFERRED_CODEC_FIELDS = List.of("STREAM_CODEC", "GAMEPLAY_STREAM_CODEC");
    private static final Map<Class<?>, Optional<StreamCodec<RegistryFriendlyByteBuf, Packet<?>>>> CODECS = new ConcurrentHashMap<>();

    private PacketProtocols() {
    }

    record Info(ConnectionProtocol protocol, PacketFlow flow, int id) {
    }

    @Nullable
    public static Info info(Class<?> packetClass) {
        List<Info> infos = Infos.BY_CLASS.get(packetClass);
        return infos == null ? null : infos.getFirst();
    }

    public static boolean hasCodec(Class<?> packetClass) {
        return CODECS.computeIfAbsent(packetClass, PacketProtocols::findCodec).isPresent();
    }

    public static void encode(RegistryFriendlyByteBuf buffer, Packet<?> packet, ConnectionProtocol protocol) {
        codec(packet.getClass(), protocol).encode(buffer, packet);
    }

    public static Packet<?> decode(RegistryFriendlyByteBuf buffer, Class<?> packetClass, ConnectionProtocol protocol) {
        return codec(packetClass, protocol).decode(buffer);
    }

    static boolean supports(Class<?> packetClass, ConnectionProtocol protocol, PacketFlow flow) {
        if (packetClass == ClientboundBundlePacket.class) {
            return protocol == ConnectionProtocol.PLAY && flow == PacketFlow.CLIENTBOUND;
        }
        return Infos.BY_CLASS.getOrDefault(packetClass, List.of()).stream()
                .anyMatch(info -> info.protocol() == protocol && info.flow() == flow);
    }

    static void requireCompatible(Class<?> packetClass, ConnectionProtocol protocol, PacketFlow flow) {
        if (!supports(packetClass, protocol, flow)) {
            throw new IllegalArgumentException("Packet " + packetClass.getName() + " is not " + flow + " in " + protocol);
        }
    }

    static RegistryFriendlyByteBuf registryBuffer(FriendlyByteBuf buffer) {
        return buffer instanceof RegistryFriendlyByteBuf registryBuffer ? registryBuffer : new RegistryFriendlyByteBuf(buffer, registryAccess());
    }

    static RegistryAccess registryAccess() {
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener connection = mc == null ? null : mc.getConnection();
        return connection != null ? connection.registryAccess() : RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static StreamCodec<RegistryFriendlyByteBuf, Packet<?>> codec(Class<?> packetClass, ConnectionProtocol protocol) {
        if (protocol == ConnectionProtocol.CONFIGURATION) {
            if (packetClass == ClientboundShowDialogPacket.class) {
                return (StreamCodec) ClientboundShowDialogPacket.CONTEXT_FREE_STREAM_CODEC;
            }
            if (packetClass == ClientboundCustomPayloadPacket.class) {
                return (StreamCodec) ClientboundCustomPayloadPacket.CONFIG_STREAM_CODEC;
            }
        }
        return CODECS.computeIfAbsent(packetClass, PacketProtocols::findCodec).orElseThrow(
                () -> new UnsupportedOperationException("No stream codec found for packet " + packetClass.getName()));
    }

    // Several packets declare extra codecs (configuration variants, payload codecs); the play codec is the default.
    @SuppressWarnings("unchecked")
    private static Optional<StreamCodec<RegistryFriendlyByteBuf, Packet<?>>> findCodec(Class<?> packetClass) {
        List<Field> candidates = new ArrayList<>();
        for (Field field : packetClass.getDeclaredFields()) {
            int modifiers = field.getModifiers();
            if (Modifier.isPublic(modifiers) && Modifier.isStatic(modifiers) && field.getType() == StreamCodec.class
                    && typeArgument(field, 1) == packetClass) {
                candidates.add(field);
            }
        }
        Field codecField = candidates.stream()
                .filter(field -> PREFERRED_CODEC_FIELDS.contains(field.getName()))
                .min(Comparator.comparingInt(field -> PREFERRED_CODEC_FIELDS.indexOf(field.getName())))
                .orElse(candidates.size() == 1 ? candidates.get(0) : null);
        if (codecField == null) {
            return Optional.empty();
        }
        try {
            return Optional.of((StreamCodec<RegistryFriendlyByteBuf, Packet<?>>) codecField.get(null));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    @Nullable
    private static Type typeArgument(Field field, int index) {
        if (field.getGenericType() instanceof ParameterizedType type && type.getActualTypeArguments().length > index) {
            Type argument = type.getActualTypeArguments()[index];
            return argument instanceof ParameterizedType parameterized ? parameterized.getRawType() : argument;
        }
        return null;
    }

    private static final class Infos {
        private static final Map<Class<?>, List<Info>> BY_CLASS = build();

        // Shared packets keep the first protocol listed, so play wins over configuration, login, and status.
        private static Map<Class<?>, List<Info>> build() {
            Map<PacketType<?>, Class<?>> classes = new HashMap<>();
            for (Class<?> holder : List.of(GamePacketTypes.class, CommonPacketTypes.class, CookiePacketTypes.class, PingPacketTypes.class,
                    ConfigurationPacketTypes.class, LoginPacketTypes.class, StatusPacketTypes.class, HandshakePacketTypes.class)) {
                for (Field field : holder.getFields()) {
                    if (Modifier.isStatic(field.getModifiers()) && field.getType() == PacketType.class
                            && typeArgument(field, 0) instanceof Class<?> packetClass) {
                        try {
                            classes.put((PacketType<?>) field.get(null), packetClass);
                        } catch (IllegalAccessException e) {
                            throw new IllegalStateException(e);
                        }
                    }
                }
            }
            Map<Class<?>, List<Info>> infos = new HashMap<>();
            for (ProtocolInfo.DetailsProvider protocol : List.of(
                    GameProtocols.CLIENTBOUND_TEMPLATE, GameProtocols.SERVERBOUND_TEMPLATE,
                    ConfigurationProtocols.CLIENTBOUND_TEMPLATE, ConfigurationProtocols.SERVERBOUND_TEMPLATE,
                    LoginProtocols.CLIENTBOUND_TEMPLATE, LoginProtocols.SERVERBOUND_TEMPLATE,
                    StatusProtocols.CLIENTBOUND_TEMPLATE, StatusProtocols.SERVERBOUND_TEMPLATE,
                    HandshakeProtocols.SERVERBOUND_TEMPLATE)) {
                ProtocolInfo.Details details = protocol.details();
                details.listPackets((type, id) -> {
                    Class<?> packetClass = classes.get(type);
                    if (packetClass != null) {
                        infos.computeIfAbsent(packetClass, key -> new ArrayList<>()).add(new Info(details.id(), details.flow(), id));
                    }
                });
            }
            return Map.copyOf(infos);
        }
    }
}
