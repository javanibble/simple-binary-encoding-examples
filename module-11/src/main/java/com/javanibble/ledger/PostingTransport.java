package com.javanibble.ledger;

import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.ReadableByteChannel;
import java.nio.channels.WritableByteChannel;
import java.util.Objects;

import org.agrona.concurrent.UnsafeBuffer;

/**
 * Sends postings over any NIO channel – a socket, a pipe or a file – through one off-heap buffer.
 * <p>
 * The {@link UnsafeBuffer} and the direct {@link ByteBuffer} share the same memory (Module 11.2). SBE writes
 * through the {@code UnsafeBuffer}, which never moves the {@code ByteBuffer}'s position or limit, so the transport
 * sets them itself before every channel call. Because every posting has the same length, a reader knows exactly how
 * many bytes to wait for.
 */
public final class PostingTransport {

    private final ByteBuffer frame = ByteBuffer.allocateDirect(PostingCodec.ENCODED_LENGTH);
    private final UnsafeBuffer buffer = new UnsafeBuffer(frame);
    private final PostingCodec codec = new PostingCodec();

    /** Writes one posting, looping until the channel has taken every byte. */
    public void send(Posting posting, WritableByteChannel channel) throws IOException {
        Objects.requireNonNull(channel, "channel");
        int length = codec.encode(posting, buffer, 0);
        frame.clear().limit(length);
        while (frame.hasRemaining()) {
            channel.write(frame);
        }
    }

    /** Reads exactly one posting, looping until it has every byte. */
    public Posting receive(ReadableByteChannel channel) throws IOException {
        Objects.requireNonNull(channel, "channel");
        frame.clear();
        while (frame.hasRemaining()) {
            if (channel.read(frame) < 0) {
                throw new EOFException("Channel closed after " + frame.position() + " of " + frame.limit() + " bytes");
            }
        }
        return codec.decode(buffer, 0);
    }
}
