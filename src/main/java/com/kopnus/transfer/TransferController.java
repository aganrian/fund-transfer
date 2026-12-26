package com.kopnus.transfer;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
class TransferController {
    private final TransferService service;

    TransferController(TransferService service) {
        this.service = service;
    }

    @PostMapping("/api/v1/transfers")
    ResponseEntity<TransferResponse> transfer(
            @RequestAttribute("customerId") Long customerId,
            @RequestHeader("Idempotency-Key") String key,
            @Valid @RequestBody TransferRequest request) {
        if (!key.matches("[A-Za-z0-9_-]{8,64}")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Format Idempotency-Key tidak valid");
        }
        TransferResult result = service.transfer(customerId, key, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("Idempotent-Replayed", String.valueOf(result.replayed()))
                .body(result.transfer());
    }
}
