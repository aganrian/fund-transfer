package com.kopnus.transfer;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class TransferRepository {
    private final JdbcClient jdbc;

    TransferRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<Long> findCustomerId(String apiKeyHash) {
        return jdbc.sql("SELECT id FROM customers WHERE api_key_hash = ?")
                .param(apiKeyHash).query(Long.class).optional();
    }

    /** false jika key sudah dipakai. Insert paralel akan menunggu transaksi pertama selesai. */
    boolean claimKey(long customerId, String key, String hash) {
        return jdbc.sql("""
                INSERT INTO idempotency_keys (customer_id, idempotency_key, request_hash)
                VALUES (?, ?, ?) ON CONFLICT DO NOTHING""")
                .params(customerId, key, hash).update() == 1;
    }

    IdempotencyRecord findKey(long customerId, String key) {
        return jdbc.sql("""
                SELECT request_hash, transfer_id FROM idempotency_keys
                WHERE customer_id = ? AND idempotency_key = ?""")
                .params(customerId, key)
                .query((rs, n) -> new IdempotencyRecord(rs.getString(1), rs.getLong(2)))
                .single();
    }

    void completeKey(long customerId, String key, long transferId) {
        jdbc.sql("UPDATE idempotency_keys SET transfer_id = ? WHERE customer_id = ? AND idempotency_key = ?")
                .params(transferId, customerId, key).update();
    }

    /** Kunci baris selalu berurutan berdasarkan id untuk mencegah deadlock. */
    List<Account> lockAccounts(String first, String second) {
        return jdbc.sql("""
                SELECT id, customer_id, account_number, balance FROM accounts
                WHERE account_number IN (?, ?) ORDER BY id FOR UPDATE""")
                .params(first, second)
                .query((rs, n) -> new Account(rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getBigDecimal(4)))
                .list();
    }

    void updateBalance(long accountId, BigDecimal balance) {
        jdbc.sql("UPDATE accounts SET balance = ? WHERE id = ?").params(balance, accountId).update();
    }

    long insertTransfer(long sourceId, long targetId, BigDecimal amount, String note) {
        return jdbc.sql("""
                INSERT INTO transfers (source_account_id, target_account_id, amount, note)
                VALUES (?, ?, ?, ?) RETURNING id""")
                .param(sourceId).param(targetId).param(amount).param(note)
                .query(Long.class).single();
    }

    void insertLedger(long transferId, long accountId, BigDecimal amount, BigDecimal balanceAfter) {
        jdbc.sql("INSERT INTO ledger_entries (transfer_id, account_id, amount, balance_after) VALUES (?, ?, ?, ?)")
                .params(transferId, accountId, amount, balanceAfter).update();
    }

    TransferResponse findTransfer(long id) {
        return jdbc.sql("""
                SELECT t.id, s.account_number, d.account_number, t.amount, t.note, t.created_at
                FROM transfers t
                JOIN accounts s ON s.id = t.source_account_id
                JOIN accounts d ON d.id = t.target_account_id
                WHERE t.id = ?""")
                .param(id)
                .query((rs, n) -> new TransferResponse(rs.getLong(1), rs.getString(2), rs.getString(3),
                        rs.getBigDecimal(4), rs.getString(5), rs.getObject(6, OffsetDateTime.class)))
                .single();
    }
}
