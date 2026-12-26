package com.kopnus.transfer;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

record TransferRequest(
        @NotBlank @Pattern(regexp = "\\d{10,20}") String sourceAccount,
        @NotBlank @Pattern(regexp = "\\d{10,20}") String targetAccount,
        @NotNull @DecimalMin("1.00") @Digits(integer = 15, fraction = 2) BigDecimal amount,
        @Size(max = 140) String note) {
}

record TransferResponse(long transferId, String sourceAccount, String targetAccount,
                        BigDecimal amount, String note, OffsetDateTime createdAt) {
}

record TransferResult(TransferResponse transfer, boolean replayed) {
}

record Account(long id, long customerId, String accountNumber, BigDecimal balance) {
}

record IdempotencyRecord(String requestHash, Long transferId) {
}
