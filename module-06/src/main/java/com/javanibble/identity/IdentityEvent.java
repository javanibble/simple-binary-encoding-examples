package com.javanibble.identity;

import java.time.Instant;

/**
 * Something that happened to a user's identity. Each permitted record is one message in the schema, with its own
 * template id (Module 6.1).
 * <p>
 * The interface is sealed, so a {@code switch} over the events is checked for completeness by the compiler: adding
 * a fifth message type breaks the build in every place that must handle it (Module 6.2).
 */
public sealed interface IdentityEvent permits LoginSucceeded, LoginFailed, TokenIssued, SessionEnded {

    /** When the event happened, to the millisecond. */
    Instant at();
}
