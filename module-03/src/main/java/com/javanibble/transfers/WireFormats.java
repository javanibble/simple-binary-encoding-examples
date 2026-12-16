package com.javanibble.transfers;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/**
 * Conversions between Java value types and the SBE wire conventions used in Module 3.2.
 * <p>
 * Every conversion is exact or throws: a value that does not fit is never rounded or wrapped silently, because the
 * generated encoders would write the wrong number without complaint.
 */
public final class WireFormats {

    /** The largest date a uint16 day count can hold; 65535 is the null value. */
    public static final LocalDate MAX_DATE = LocalDate.ofEpochDay(65_534);

    private static final long NANOS_PER_SECOND = 1_000_000_000L;

    private WireFormats() {
    }

    /** 12.5 → 1250 for the Money composite, whose exponent is fixed at -2. Throws if cents would be lost. */
    public static long toMinorUnits(BigDecimal amount) {
        Objects.requireNonNull(amount, "amount");
        return amount.setScale(2, RoundingMode.UNNECESSARY).unscaledValue().longValueExact();
    }

    public static BigDecimal fromMinorUnits(long mantissa, byte exponent) {
        return BigDecimal.valueOf(mantissa, -exponent);
    }

    /** The mantissa of a floating decimal: 1.0825 → 10825 (with exponent -4). */
    public static long mantissa(BigDecimal value) {
        return value.unscaledValue().longValueExact();
    }

    /** The exponent of a floating decimal: 1.0825 → -4. Throws if it does not fit an int8. */
    public static byte exponent(BigDecimal value) {
        int exponent = -value.scale();
        if (exponent < Byte.MIN_VALUE || exponent > Byte.MAX_VALUE) {
            throw new ArithmeticException("exponent out of int8 range: " + exponent);
        }
        return (byte) exponent;
    }

    /** Nanoseconds since the epoch. A long holds about 292 years of them, so this throws after 2262-04-11. */
    public static long toEpochNanos(Instant instant) {
        return Math.addExact(Math.multiplyExact(instant.getEpochSecond(), NANOS_PER_SECOND), instant.getNano());
    }

    public static Instant fromEpochNanos(long nanos) {
        return Instant.ofEpochSecond(Math.floorDiv(nanos, NANOS_PER_SECOND), Math.floorMod(nanos, NANOS_PER_SECOND));
    }

    /** Days since 1970-01-01 as a uint16 value. Throws before 1970 and after {@link #MAX_DATE}. */
    public static int toEpochDay16(LocalDate date) {
        long day = date.toEpochDay();
        if (day < 0 || day > MAX_DATE.toEpochDay()) {
            throw new ArithmeticException("date out of uint16 day range: " + date);
        }
        return (int) day;
    }

    public static LocalDate fromEpochDay16(int day) {
        return LocalDate.ofEpochDay(day);
    }
}
