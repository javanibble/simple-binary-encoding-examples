package com.javanibble.transfers;

/**
 * The payment scheme that carries a transfer.
 * <p>
 * The domain keeps its own enum instead of passing the generated {@code Scheme} around, so the wire format can
 * change without touching business code. {@link TransferCodec} maps between the two (Module 3.3).
 */
public enum PaymentScheme {
    SEPA_CREDIT_TRANSFER,
    SEPA_INSTANT,
    SWIFT
}
