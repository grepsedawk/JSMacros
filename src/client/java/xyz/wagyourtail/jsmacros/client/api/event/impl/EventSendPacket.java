package xyz.wagyourtail.jsmacros.client.api.event.impl;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.PacketListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import xyz.wagyourtail.doclet.DocletIgnore;
import xyz.wagyourtail.doclet.DocletReplaceReturn;
import xyz.wagyourtail.jsmacros.client.JsMacrosClient;
import xyz.wagyourtail.jsmacros.client.api.event.filterer.FiltererSendPacket;
import xyz.wagyourtail.jsmacros.client.api.helper.PacketByteBufferHelper;
import xyz.wagyourtail.jsmacros.core.event.BaseEvent;
import xyz.wagyourtail.jsmacros.core.event.Event;
import xyz.wagyourtail.jsmacros.core.library.impl.FReflection;

/**
 * @author Etheradon
 * @since 1.8.4
 */
@Event(value = "SendPacket", cancellable = true, filterer = FiltererSendPacket.class)
@SuppressWarnings("unused")
public class EventSendPacket extends BaseEvent {

    @Nullable
    public Packet<?> packet;
    @DocletReplaceReturn("PacketName")
    public final String type;

    private final RegistryAccess registries;
    private final ConnectionProtocol protocol;

    public EventSendPacket(@NotNull Packet<?> packet) {
        this(packet, Minecraft.getInstance() == null ? null : Minecraft.getInstance().getConnection());
    }

    @DocletIgnore
    public EventSendPacket(@NotNull Packet<?> packet, @Nullable PacketListener listener) {
        super(JsMacrosClient.clientCore);
        this.packet = packet;
        this.type = PacketByteBufferHelper.getPacketName(packet);
        this.registries = listener instanceof ClientPacketListener play ? play.registryAccess()
                : listener instanceof ServerGamePacketListenerImpl server ? server.player.registryAccess()
                : RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
        this.protocol = listener == null ? ConnectionProtocol.PLAY : listener.protocol();
    }

    /**
     * Replaces the packet of this event with a new one of the same type, created from the given
     * arguments. It's recommended to use {@link #getPacketBuffer()} to modify the packet instead.
     *
     * @param args the arguments to pass to the packet's constructor
     * @throws NullPointerException if this.packet is null
     * @since 1.8.4
     */
    public void replacePacket(Object... args) {
        //noinspection DataFlowIssue
        packet = FReflection.newInstance0(packet.getClass(), args);
    }

    /**
     * After modifying the buffer, use {@link PacketByteBufferHelper#toPacket()} to get the modified
     * packet and replace this packet with the modified one.
     *
     * @return a helper for accessing and modifying the packet's data.
     * @since 1.8.4
     */
    public PacketByteBufferHelper getPacketBuffer() {
        return new PacketByteBufferHelper(packet, registries, protocol);
    }

    @Override
    public String toString() {
        return String.format("%s:{\"type\": \"%s\"}", this.getEventName(), type);
    }

}
