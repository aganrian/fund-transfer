package com.kopnus.transfer;

import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class TransferService {
    private final TransferRepository repo;

    TransferService(TransferRepository repo) {
        this.repo = repo;
    }

    /** Satu transaksi: jika gagal, saldo dan idempotency key ikut di-rollback. */
    @Transactional
    public TransferResult transfer(long customerId, String key, TransferRequest req) {
        if (req.sourceAccount().equals(req.targetAccount())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "Rekening asal dan tujuan harus berbeda");
        }
        String hash = Hashes.sha256(String.join("|", req.sourceAccount(), req.targetAccount(),
                req.amount().stripTrailingZeros().toPlainString(), String.valueOf(req.note())));

        if (!repo.claimKey(customerId, key, hash)) {
            IdempotencyRecord existing = repo.findKey(customerId, key);
            if (!existing.requestHash().equals(hash)) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT,
                        "Idempotency-Key sudah dipakai untuk request yang berbeda");
            }
            return new TransferResult(repo.findTransfer(existing.transferId()), true);
        }

        var accounts = repo.lockAccounts(req.sourceAccount(), req.targetAccount()).stream()
                .collect(Collectors.toMap(Account::accountNumber, Function.identity()));
        Account source = accounts.get(req.sourceAccount());
        Account target = accounts.get(req.targetAccount());

        // Pesan sama untuk "tidak ada" dan "bukan milik Anda" agar rekening tidak bisa ditebak.
        if (source == null || source.customerId() != customerId) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Rekening asal tidak ditemukan");
        }
        if (target == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Rekening tujuan tidak ditemukan");
        }
        if (source.balance().compareTo(req.amount()) < 0) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "Saldo tidak mencukupi");
        }

        var sourceBalance = source.balance().subtract(req.amount());
        var targetBalance = target.balance().add(req.amount());
        repo.updateBalance(source.id(), sourceBalance);
        repo.updateBalance(target.id(), targetBalance);
        long id = repo.insertTransfer(source.id(), target.id(), req.amount(), req.note());
        repo.insertLedger(id, source.id(), req.amount().negate(), sourceBalance);
        repo.insertLedger(id, target.id(), req.amount(), targetBalance);
        repo.completeKey(customerId, key, id);
        return new TransferResult(repo.findTransfer(id), false);
    }
}
