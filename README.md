# Fund Transfer API

Java 21, Spring Boot 4.2, PostgreSQL 17, Flyway, Docker Compose.

## Menjalankan
    docker compose up --build
API: `POST http://localhost:8080/api/v1/transfers` (contoh di `requests.http`).

Pengembangan lokal (JDK 21 + Maven): `docker compose up -d db` lalu `mvn spring-boot:run`.

## Test
    mvn test     # unit test, tanpa Docker
    mvn verify   # plus integration test (Testcontainers, perlu Docker)

## Arsitektur
ApiKeyFilter (auth + rate limit) -> TransferController (validasi) -> TransferService (aturan bisnis, transaksi) -> TransferRepository (SQL via JdbcClient) -> PostgreSQL.

- **Concurrency:** `SELECT ... FOR UPDATE` berurutan berdasarkan id (anti deadlock), `lock_timeout` 5 detik, `CHECK (balance >= 0)`.
- **Idempotency:** primary key `(customer_id, idempotency_key)` + hash request, satu transaksi dengan perpindahan saldo. Request gagal di-rollback sehingga boleh diulang.
- **Rate limiting:** token bucket 10 request/menit per nasabah (per IP jika key salah).
- **Keamanan:** API key (disimpan sebagai hash), cek kepemilikan rekening asal, query berparameter.
- **Error:** format Problem Details; 400, 401, 404, 422, 429, 500, 503.

## Tabel
| Tabel | Isi |
|---|---|
| customers | nasabah dan hash API key |
| accounts | rekening dan saldo |
| transfers | riwayat transfer |
| ledger_entries | debit/kredit, append-only (trigger + function) |
| idempotency_keys | proteksi request ganda |

Script database: `src/main/resources/db/migration`.

### Kolom
- customers: id (PK), name, api_key_hash (unik)
- accounts: id (PK), customer_id (FK), account_number (unik), balance NUMERIC(19,2) >= 0
- transfers: id (PK), source_account_id (FK), target_account_id (FK), amount > 0, note, created_at
- ledger_entries: id (PK), transfer_id (FK), account_id (FK), amount, balance_after, created_at
- idempotency_keys: customer_id + idempotency_key (PK), request_hash, transfer_id (FK), created_at

## Data demo
| Nasabah | API key | Rekening | Saldo awal |
|---|---|---|---|
| Budi | demo-key-budi | 1000000001 | 1.000.000 |
| Siti | demo-key-siti | 2000000002 | 500.000 |

## Batasan (untuk production)
Rate limiter in-memory (gunakan Redis untuk multi-instance), API key statis (gunakan OAuth2/JWT), HTTPS di gateway, satu mata uang (IDR), idempotency key belum punya masa berlaku.
