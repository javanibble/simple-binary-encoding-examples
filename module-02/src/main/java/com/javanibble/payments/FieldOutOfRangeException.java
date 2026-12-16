package com.javanibble.payments;

/**
 * Thrown when a value lies outside the {@code minValue}/{@code maxValue} the schema declares for its field.
 * <p>
 * The generated encoder only reports those limits; it writes any value it is given. This exception is how the
 * domain codec enforces them, and its fields let a test assert on the exact limit that was broken (Module 2.5).
 */
public class FieldOutOfRangeException extends IllegalArgumentException {

    private final String field;
    private final long value;
    private final long min;
    private final long max;

    public FieldOutOfRangeException(String field, long value, long min, long max) {
        super(field + " must be between " + min + " and " + max + ": " + value);
        this.field = field;
        this.value = value;
        this.min = min;
        this.max = max;
    }

    public String getField() {
        return field;
    }

    public long getValue() {
        return value;
    }

    public long getMin() {
        return min;
    }

    public long getMax() {
        return max;
    }
}
