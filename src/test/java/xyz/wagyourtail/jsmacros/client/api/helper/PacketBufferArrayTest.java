// SPDX-License-Identifier: MIT
package xyz.wagyourtail.jsmacros.client.api.helper;

import io.netty.handler.codec.DecoderException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PacketBufferArrayTest {
    @Test
    void boundedReadConsumesExactlyOneArray() {
        long[] values = {Long.MIN_VALUE, 0, Long.MAX_VALUE};
        var buffer = new PacketByteBufferHelper().writeLongArray(values).writeLongArray(new long[0]).writeInt(42);
        assertArrayEquals(values, buffer.readLongArray(values.length));
        assertArrayEquals(new long[0], buffer.readLongArray(0));
        assertEquals(42, buffer.readInt());
    }

    @Test
    void rejectsOversizedAndMalformedArraysBeforeReadingElements() {
        var buffer = new PacketByteBufferHelper().writeLongArray(new long[]{7, 8});
        assertThrows(DecoderException.class, () -> buffer.readLongArray(1));
        assertEquals(7, buffer.readLong());
        assertThrows(DecoderException.class, () -> new PacketByteBufferHelper().writeVarInt(-1).readLongArray(2));
        assertThrows(DecoderException.class, () -> new PacketByteBufferHelper().writeVarInt(2).writeLong(7).readLongArray(2));
    }
}
