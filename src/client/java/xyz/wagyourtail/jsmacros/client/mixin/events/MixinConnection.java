package xyz.wagyourtail.jsmacros.client.mixin.events;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.netty.channel.Channel;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelHandlerContext;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import xyz.wagyourtail.jsmacros.client.api.event.impl.EventRecvPacket;
import xyz.wagyourtail.jsmacros.client.api.event.impl.EventSendPacket;

/**
 * @author Etheradon
 * @since 1.8.4
 */
@Mixin(Connection.class)
public class MixinConnection {

    @Shadow
    private Channel channel;

    @WrapMethod(method = "channelRead0(Lio/netty/channel/ChannelHandlerContext;Lnet/minecraft/network/protocol/Packet;)V")
    private void onReceivePacket(ChannelHandlerContext channelHandlerContext, Packet<?> packet, Operation<Void> original) {
        if (!channel.isOpen()) {
            original.call(channelHandlerContext, packet);
            return;
        }
        EventRecvPacket event = new EventRecvPacket(packet, ((Connection) (Object) this).getPacketListener());
        event.trigger();
        Packet<?> forwarded = event.packet;
        if (event.isCanceled() || forwarded == null) {
            return;
        }
        original.call(channelHandlerContext, forwarded);
    }

    @WrapMethod(method = "sendPacket")
    private void onSendPacket(Packet<?> packet, ChannelFutureListener listener, boolean flush, Operation<Void> original) {
        EventSendPacket event = new EventSendPacket(packet, ((Connection) (Object) this).getPacketListener());
        event.trigger();
        Packet<?> forwarded = event.packet;
        if (event.isCanceled() || forwarded == null) {
            return;
        }
        original.call(forwarded, listener, flush);
    }

}
