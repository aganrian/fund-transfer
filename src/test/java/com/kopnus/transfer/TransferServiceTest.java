package com.kopnus.transfer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TransferServiceTest {
    private final TransferRepository repo = mock(TransferRepository.class);
    private final TransferService service = new TransferService(repo);
    private final TransferRequest request =
            new TransferRequest("1000000001", "2000000002", new BigDecimal("100.00"), null);

    @BeforeEach
    void setUp() {
        when(repo.claimKey(anyLong(), anyString(), anyString())).thenReturn(true);
        when(repo.lockAccounts(anyString(), anyString())).thenReturn(List.of(
                new Account(1, 1, "1000000001", new BigDecimal("500.00")),
                new Account(2, 2, "2000000002", new BigDecimal("0.00"))));
    }

    @Test
    void movesBalanceAndWritesLedger() {
        when(repo.insertTransfer(1, 2, request.amount(), null)).thenReturn(9L);
        assertFalse(service.transfer(1, "key-0001", request).replayed());
        verify(repo).updateBalance(1, new BigDecimal("400.00"));
        verify(repo).updateBalance(2, new BigDecimal("100.00"));
        verify(repo).insertLedger(9, 1, new BigDecimal("-100.00"), new BigDecimal("400.00"));
    }

    @Test
    void rejectsInsufficientBalance() {
        var big = new TransferRequest("1000000001", "2000000002", new BigDecimal("900.00"), null);
        assertThrows(ApiException.class, () -> service.transfer(1, "key-0001", big));
        verify(repo, never()).updateBalance(anyLong(), any());
    }

    @Test
    void rejectsAccountOwnedByOthers() {
        assertThrows(ApiException.class, () -> service.transfer(2, "key-0001", request));
        verify(repo, never()).updateBalance(anyLong(), any());
    }

    @Test
    void rejectsSameKeyWithDifferentPayload() {
        when(repo.claimKey(anyLong(), anyString(), anyString())).thenReturn(false);
        when(repo.findKey(1, "key-0001")).thenReturn(new IdempotencyRecord("lain", 9L));
        assertThrows(ApiException.class, () -> service.transfer(1, "key-0001", request));
    }
}
