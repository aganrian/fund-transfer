package com.kopnus.transfer;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.net.URI;
import java.net.http.*;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "app.rate-limit.capacity=1000")
class TransferIT {
    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired TransferService service;
    @Autowired JdbcClient jdbc;
    @Value("${local.server.port}") int port;

    private BigDecimal total() {
        return jdbc.sql("SELECT SUM(balance) FROM accounts").query(BigDecimal.class).single();
    }

    private long transferCount() {
        return jdbc.sql("SELECT COUNT(*) FROM transfers").query(Long.class).single();
    }

    private void runParallel(java.util.List<Callable<TransferResult>> tasks) throws Exception {
        try (var pool = Executors.newFixedThreadPool(20)) {
            for (var future : pool.invokeAll(tasks)) future.get();
        }
    }

    @Test
    void oppositeTransfersKeepTotalAndDoNotDeadlock() throws Exception {
        var before = total();
        var countBefore = transferCount();
        runParallel(IntStream.range(0, 100).<Callable<TransferResult>>mapToObj(i -> () -> {
            boolean even = i % 2 == 0;
            return service.transfer(even ? 1 : 2, UUID.randomUUID().toString(), new TransferRequest(
                    even ? "1000000001" : "2000000002", even ? "2000000002" : "1000000001",
                    new BigDecimal("10.00"), null));
        }).toList());
        assertEquals(0, before.compareTo(total()));
        assertEquals(countBefore + 100, transferCount());
    }

    @Test
    void sameKeyInParallelTransfersOnlyOnce() throws Exception {
        var countBefore = transferCount();
        var request = new TransferRequest("1000000001", "2000000002", new BigDecimal("10.00"), null);
        Callable<TransferResult> task = () -> service.transfer(1, "same-key-0001", request);
        runParallel(IntStream.range(0, 20).mapToObj(i -> task).toList());
        assertEquals(countBefore + 1, transferCount());
    }

    @Test
    void httpRequiresApiKeyAndReplays() throws Exception {
        assertEquals(401, post("salah", "http-key-0001").statusCode());
        var first = post("demo-key-budi", "http-key-0001");
        var second = post("demo-key-budi", "http-key-0001");
        assertEquals(201, first.statusCode());
        assertEquals("true", second.headers().firstValue("Idempotent-Replayed").orElseThrow());
    }

    private HttpResponse<String> post(String apiKey, String key) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/transfers"))
                .header("Content-Type", "application/json")
                .header("X-API-Key", apiKey)
                .header("Idempotency-Key", key)
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"sourceAccount\":\"1000000001\",\"targetAccount\":\"2000000002\",\"amount\":10}"))
                .build();
        try (var client = HttpClient.newHttpClient()) {
            return client.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }
}
