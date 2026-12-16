package com.javanibble.transfers;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

import org.agrona.DirectBuffer;
import org.agrona.MutableDirectBuffer;

import com.javanibble.transfers.sbe.CreditTransferDecoder;
import com.javanibble.transfers.sbe.CreditTransferEncoder;
import com.javanibble.transfers.sbe.CurrencyCode;
import com.javanibble.transfers.sbe.MessageHeaderDecoder;
import com.javanibble.transfers.sbe.MessageHeaderEncoder;
import com.javanibble.transfers.sbe.PartyDecoder;
import com.javanibble.transfers.sbe.PartyEncoder;
import com.javanibble.transfers.sbe.Scheme;
import com.javanibble.transfers.sbe.TransferFlagsDecoder;
import com.javanibble.transfers.sbe.TransferFlagsEncoder;

/**
 * Converts {@link CreditTransfer} values to and from SBE messages.
 * <p>
 * Design choices that make it a good subject for the lessons:
 * <ul>
 *   <li>Composite setters return the composite, not the message, so the encoder is held in a local variable and
 *       each composite is filled in its own statement (Module 3.1).</li>
 *   <li>It maps the generated enums to domain enums with exhaustive {@code switch} expressions: a new wire value
 *       fails to compile here instead of leaking into business code (Module 3.3).</li>
 *   <li>The set is cleared before any bit is set, because the buffer may still hold an older message (Module 3.4).</li>
 *   <li>It writes both parties through one helper, as the {@code Party} composite is reused by reference
 *       (Module 3.5).</li>
 * </ul>
 */
public final class TransferCodec {

    private final MessageHeaderEncoder headerEncoder = new MessageHeaderEncoder();
    private final CreditTransferEncoder encoder = new CreditTransferEncoder();
    private final MessageHeaderDecoder headerDecoder = new MessageHeaderDecoder();
    private final CreditTransferDecoder decoder = new CreditTransferDecoder();

    /** Writes the header and the transfer at {@code offset}; returns the number of bytes written. */
    public int encode(CreditTransfer transfer, MutableDirectBuffer buffer, int offset) {
        Objects.requireNonNull(transfer, "transfer");
        Objects.requireNonNull(buffer, "buffer");
        CurrencyCode currency = CurrencyCode.valueOf(transfer.currency()); // throws for a currency the schema lacks

        CreditTransferEncoder message = encoder.wrapAndApplyHeader(buffer, offset, headerEncoder)
            .transferId(transfer.transferId());
        message.amount().mantissa(WireFormats.toMinorUnits(transfer.amount()));
        message.currency(currency);
        message.fxRate()
            .mantissa(WireFormats.mantissa(transfer.fxRate()))
            .exponent(WireFormats.exponent(transfer.fxRate()));
        message.scheme(toWire(transfer.scheme()));
        writeFlags(message.flags(), transfer.options());
        message.createdAt().time(WireFormats.toEpochNanos(transfer.createdAt()));
        message.executionDate(WireFormats.toEpochDay16(transfer.executionDate()));
        writeParty(message.route().debtor(), transfer.debtor());
        writeParty(message.route().creditor(), transfer.creditor());

        return MessageHeaderEncoder.ENCODED_LENGTH + message.encodedLength();
    }

    /** Reads the transfer at {@code offset}. */
    public CreditTransfer decode(DirectBuffer buffer, int offset) {
        Objects.requireNonNull(buffer, "buffer");
        CreditTransferDecoder message = decoder.wrapAndApplyHeader(buffer, offset, headerDecoder);

        return new CreditTransfer(
            message.transferId(),
            WireFormats.fromMinorUnits(message.amount().mantissa(), message.amount().exponent()),
            message.currency().name(),
            WireFormats.fromMinorUnits(message.fxRate().mantissa(), message.fxRate().exponent()),
            fromWire(message.scheme()),
            readFlags(message.flags()),
            WireFormats.fromEpochNanos(message.createdAt().time()),
            WireFormats.fromEpochDay16(message.executionDate()),
            readParty(message.route().debtor()),
            readParty(message.route().creditor()));
    }

    static Scheme toWire(PaymentScheme scheme) {
        return switch (scheme) {
            case SEPA_CREDIT_TRANSFER -> Scheme.SEPA_CT;
            case SEPA_INSTANT -> Scheme.SEPA_INST;
            case SWIFT -> Scheme.SWIFT;
        };
    }

    static PaymentScheme fromWire(Scheme scheme) {
        return switch (scheme) {
            case SEPA_CT -> PaymentScheme.SEPA_CREDIT_TRANSFER;
            case SEPA_INST -> PaymentScheme.SEPA_INSTANT;
            case SWIFT -> PaymentScheme.SWIFT;
            case NULL_VAL -> throw new IllegalArgumentException("scheme is not set");
        };
    }

    private static void writeFlags(TransferFlagsEncoder flags, Set<TransferOption> options) {
        flags.clear()
            .urgent(options.contains(TransferOption.URGENT))
            .instant(options.contains(TransferOption.INSTANT))
            .payeeConfirmed(options.contains(TransferOption.PAYEE_CONFIRMED))
            .sanctionsChecked(options.contains(TransferOption.SANCTIONS_CHECKED));
    }

    private static Set<TransferOption> readFlags(TransferFlagsDecoder flags) {
        EnumSet<TransferOption> options = EnumSet.noneOf(TransferOption.class);
        if (flags.urgent()) {
            options.add(TransferOption.URGENT);
        }
        if (flags.instant()) {
            options.add(TransferOption.INSTANT);
        }
        if (flags.payeeConfirmed()) {
            options.add(TransferOption.PAYEE_CONFIRMED);
        }
        if (flags.sanctionsChecked()) {
            options.add(TransferOption.SANCTIONS_CHECKED);
        }
        return options;
    }

    private static void writeParty(PartyEncoder encoder, Party party) {
        encoder.iban(party.iban()).bic(party.bic()).country(party.country());
    }

    private static Party readParty(PartyDecoder decoder) {
        return new Party(decoder.iban(), decoder.bic(), decoder.country());
    }
}
