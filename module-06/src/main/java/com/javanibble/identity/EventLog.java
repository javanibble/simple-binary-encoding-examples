package com.javanibble.identity;

import java.nio.ByteOrder;
import java.util.Objects;
import java.util.function.Consumer;

import org.agrona.DirectBuffer;
import org.agrona.ExpandableArrayBuffer;

/**
 * An in-memory, append-only log of identity events: many SBE messages in one buffer.
 * <p>
 * SBE messages carry no total length, so each one is written as a frame: a little-endian int32 length, then the
 * message (Module 6.3). The length lets a reader step over a message it cannot decode – a template id from a newer
 * sender, say – instead of losing its place in the stream.
 * <pre>
 * | length (4) | header (8) | body ... | length (4) | header (8) | body ... |
 * </pre>
 * Not thread-safe.
 */
public final class EventLog {

    public static final int FRAME_HEADER_LENGTH = Integer.BYTES;

    private final ExpandableArrayBuffer buffer = new ExpandableArrayBuffer(1024);
    private final IdentityEventCodec codec = new IdentityEventCodec();
    private int size;
    private int count;

    /** Appends one framed event; returns the frame's total length, length prefix included. */
    public int append(IdentityEvent event) {
        int messageLength = codec.encode(event, buffer, size + FRAME_HEADER_LENGTH);
        return writeFrame(messageLength);
    }

    /** Appends a message that is already encoded, such as one from another producer. */
    public int appendRaw(DirectBuffer source, int offset, int length) {
        Objects.requireNonNull(source, "source");
        buffer.putBytes(size + FRAME_HEADER_LENGTH, source, offset, length);
        return writeFrame(length);
    }

    /** Decodes every frame in order; frames the codec does not know are skipped and counted, not fatal. */
    public ReadSummary readAll(Consumer<IdentityEvent> sink) {
        Objects.requireNonNull(sink, "sink");
        int position = 0;
        int delivered = 0;
        int skipped = 0;
        while (position < size) {
            int messageLength = buffer.getInt(position, ByteOrder.LITTLE_ENDIAN);
            try {
                sink.accept(codec.decode(buffer, position + FRAME_HEADER_LENGTH));
                delivered++;
            } catch (UnknownMessageException e) {
                skipped++;
            }
            position += FRAME_HEADER_LENGTH + messageLength; // the frame length, not the decoder, moves us on
        }
        return new ReadSummary(delivered, skipped);
    }

    /** The log's bytes; valid from 0 to {@link #size()}. */
    public DirectBuffer buffer() {
        return buffer;
    }

    /** The number of bytes used. */
    public int size() {
        return size;
    }

    /** The number of frames appended. */
    public int count() {
        return count;
    }

    private int writeFrame(int messageLength) {
        buffer.putInt(size, messageLength, ByteOrder.LITTLE_ENDIAN);
        int frameLength = FRAME_HEADER_LENGTH + messageLength;
        size += frameLength;
        count++;
        return frameLength;
    }

    /**
     * What {@link #readAll} found.
     *
     * @param delivered events decoded and passed to the sink
     * @param skipped   frames whose message was not understood
     */
    public record ReadSummary(int delivered, int skipped) {
    }
}
