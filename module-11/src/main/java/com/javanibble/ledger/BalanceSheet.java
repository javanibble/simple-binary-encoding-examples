package com.javanibble.ledger;

import org.agrona.DirectBuffer;
import org.agrona.collections.Long2LongHashMap;

import com.javanibble.ledger.sbe.EntrySide;
import com.javanibble.ledger.sbe.LedgerPostingDecoder;
import com.javanibble.ledger.sbe.MessageHeaderDecoder;

/**
 * Running balances per account, kept up to date without allocating a single object per posting.
 * <p>
 * It is the hot path of Module 11.4: one reused flyweight reads each posting in place, the generated enum is a
 * constant, and Agrona's {@link Long2LongHashMap} stores {@code long} keys and values without boxing. Size it for
 * the expected number of accounts, because only growing the map allocates. The map cannot store its own
 * "missing value", so that is {@code Long.MIN_VALUE} rather than a zero balance, which is a real balance.
 */
public final class BalanceSheet implements PostingVisitor {

    private static final long NO_BALANCE = Long.MIN_VALUE;

    private final MessageHeaderDecoder header = new MessageHeaderDecoder();
    private final LedgerPostingDecoder posting = new LedgerPostingDecoder();
    private final Long2LongHashMap balances;
    private long applied;

    public BalanceSheet(int expectedAccounts) {
        // the last argument makes the map reuse its iterators, so even iterating allocates nothing
        this.balances = new Long2LongHashMap(expectedAccounts * 2, 0.65f, NO_BALANCE, true);
    }

    @Override
    public void onPosting(DirectBuffer buffer, int offset) {
        posting.wrapAndApplyHeader(buffer, offset, header);
        long amount = posting.amountCents();
        long signed = posting.side() == EntrySide.CREDIT ? amount : -amount;
        long accountId = posting.accountId();
        balances.put(accountId, balance(accountId) + signed);
        applied++;
    }

    /** The balance in cents; zero for an account with no postings. */
    public long balance(long accountId) {
        long balance = balances.get(accountId);
        return balance == NO_BALANCE ? 0L : balance;
    }

    public int accounts() {
        return balances.size();
    }

    public long postingsApplied() {
        return applied;
    }
}
