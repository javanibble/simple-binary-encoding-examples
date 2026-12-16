package com.javanibble.ledger;

import org.agrona.DirectBuffer;
import org.agrona.MutableDirectBuffer;

import com.javanibble.ledger.sbe.EntrySide;
import com.javanibble.ledger.sbe.LedgerPostingDecoder;
import com.javanibble.ledger.sbe.LedgerPostingEncoder;
import com.javanibble.ledger.sbe.MessageHeaderDecoder;
import com.javanibble.ledger.sbe.MessageHeaderEncoder;

/**
 * Encodes and decodes {@link Posting}s with the generated big-endian codecs.
 * <p>
 * The flyweights are created once and reused, so a codec allocates nothing except the {@code Posting} that
 * {@link #decode} returns (Module 11.4 shows how to avoid even that). A codec is not thread-safe.
 */
public final class PostingCodec {

    /** Every posting is this long on the wire, header included: 8 + 33 = 41 bytes. */
    public static final int ENCODED_LENGTH = MessageHeaderEncoder.ENCODED_LENGTH + LedgerPostingEncoder.BLOCK_LENGTH;

    private final MessageHeaderEncoder headerEncoder = new MessageHeaderEncoder();
    private final MessageHeaderDecoder headerDecoder = new MessageHeaderDecoder();
    private final LedgerPostingEncoder encoder = new LedgerPostingEncoder();
    private final LedgerPostingDecoder decoder = new LedgerPostingDecoder();

    /** Writes the posting, header included, and returns {@link #ENCODED_LENGTH}. */
    public int encode(Posting posting, MutableDirectBuffer buffer, int offset) {
        encoder.wrapAndApplyHeader(buffer, offset, headerEncoder)
                .postingId(posting.postingId())
                .accountId(posting.accountId())
                .amountCents(posting.amountCents())
                .side(toWire(posting.side()))
                .postedAtNanos(posting.postedAtNanos());
        return ENCODED_LENGTH;
    }

    /** Reads the posting whose header starts at {@code offset}. */
    public Posting decode(DirectBuffer buffer, int offset) {
        decoder.wrapAndApplyHeader(buffer, offset, headerDecoder);
        return new Posting(
                decoder.postingId(),
                decoder.accountId(),
                decoder.amountCents(),
                fromWire(decoder.side()),
                decoder.postedAtNanos());
    }

    /** The generated wire enum for a domain side. */
    static EntrySide toWire(Side side) {
        return side == Side.CREDIT ? EntrySide.CREDIT : EntrySide.DEBIT;
    }

    /** The domain side for a generated wire enum. */
    static Side fromWire(EntrySide side) {
        return side == EntrySide.CREDIT ? Side.CREDIT : Side.DEBIT;
    }
}
