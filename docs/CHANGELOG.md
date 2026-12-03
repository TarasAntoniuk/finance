# Changelog

All notable changes to the Financial Accounting System are documented in this file.

The project follows modular development: **Core Module** (foundation), **Banking Module** (transactions), and **Security Module** (authentication & authorization).

---

## Version History

### Platform, Banking and Security

#### [0.0.8] - Unreleased
**Spring Boot 4.2, purchases and counterparty settlements, balance correctness, production hardening**

**Added — Purchases and Settlements:**
- **Item catalog** (`/api/items`) — services and goods with UN/ECE Recommendation 20 unit codes and EN 16931 VAT category and rate; the rate must match the category (#47).
- **Counterparty settlements** (`/api/settlements`) — append-only movements plus open items per invoice; payments settle listed invoices, otherwise the oldest due date first, and the remainder becomes a prepayment; reversal is refused while other documents depend on a document; all postings for one counterparty are serialised by a row lock (#48).
- **Purchase invoices** (`/api/purchase-invoices`) — EN 16931 fields; totals and the VAT breakdown are computed from the lines, VAT rounded once per category and rate; posting opens the debt and consumes prepayments (#49).
- **Supplier payments in settlements** — `SUPPLIER_PAYMENT` and `CONTRACTOR_PAYMENT` reduce the supplier's debt, with optional explicit invoice allocations stored on the payment (#50, #52).
- **Sales invoices** (`/api/sales-invoices`) — invoices issued to customers under a `CUSTOMER` contract, with the same lines, totals and VAT breakdown as purchase invoices. The first posting assigns a gapless number per organization and year (`SI-2026-00001`), kept after unposting; a numbered draft cannot be deleted. Posting opens the customer's debt and consumes the customer's advances under the contract. New `GET /api/settlements/receivables`; `/payables` now lists supplier contracts only. Migration V5.
- **Warehouses and lots** (`/api/warehouses`, `/api/inventory/reports`) — warehouses per organization. A posted purchase invoice receives its goods lines into the invoice's warehouse: the invoice becomes the lot of each item, at the net cost in the accounting policy currency. Stock is kept in append-only movements plus current lot balances. Reports give balances at a date and turnovers for a period, grouped by any of warehouse, item and lot. Unposting is refused while goods of the lot were issued. Goods lines must use the item's unit. Migration V6.
- **FIFO issue by sales invoices** — a posted sales invoice issues its goods lines from the invoice's warehouse, oldest lot first, using lots received on or before the invoice date. Each goods line keeps its cost of goods; the invoice shows the total. Not enough stock answers 422; unposting returns the goods to their lots. Migration V7.
- **Reservations on sales invoice drafts** — `POST /api/sales-invoices/{id}/reserve` and `/release` hold goods per warehouse and item; editing or deleting the draft releases them, posting uses them up. Other documents can reserve or issue only free stock (on hand − reserved), else 422. A purchase invoice cannot be unposted below the reservations (409). New `GET /api/inventory/stock` shows on hand, reserved and free. Migration V8.
- **Customer receipts and refunds** — a `CUSTOMER_PAYMENT` receipt needs a `CUSTOMER` contract and settles the customer's sales invoices: the ones listed in its optional `allocations`, otherwise the oldest due date first; the remainder is the customer's advance. New payment type `CUSTOMER_REFUND` returns unused advances; a refund above them answers 409. Plain `REFUND` stays outside settlements. Migration V9.
- **Contracts** (`/api/contracts`) — typed (`SUPPLIER` / `CUSTOMER`) contracts per organization and counterparty. Settlements are kept per contract, and purchase invoices, supplier payments and supplier refunds must reference an active `SUPPLIER` contract. `GET /api/settlements/balances` shows balances by counterparty, contract and settlement document. Migration V4 moves existing documents to a "MAIN" contract.
- **Supplier refunds in settlements** — new receipt type `SUPPLIER_REFUND` closes the supplier's unused prepayments, oldest first; a refund above them is refused with 409 until credit notes exist. Plain `REFUND` stays outside settlements.
- **OpenAPI** — every endpoint documents 401/403/400/404 with the shared `ErrorResponse` schema, the purchase invoice has a request example, bank posting rules (409/422) are described accurately, and the API version comes from the build.

**Changed — Schema management:**
- **Flyway migrations** replace `ddl-auto=update`. `V1` is the baseline schema; existing databases are baselined on first start, Hibernate validates the entities against the schema, and tests build their database from the migrations.

**Fixed — Banking:**
- **Unpost did not invalidate balance snapshots.** The reversal event carries the original date, but only `post` invalidated snapshots. Unposting an old document after the nightly recalculation left its amount in the balance. Invalidation now happens in the single method that writes events, for post, reversal and repost alike (#38).
- **Snapshot invalidation used a "document older than one hour" rule.** A document dated just before midnight and posted after the nightly snapshot was never counted. The rule is now "any event behind an existing snapshot" (#38).
- **One failure rolled back the whole nightly snapshot run**, including the "snapshot already exists" case the job treated as harmless. Each account now runs in its own transaction (#39).
- **The nightly job processed counterparty-held accounts**, resolving an organization by the counterparty's id. Only organization accounts are processed now (#39).
- **Recalculation skipped the snapshot of the backdated day itself** (#39).
- **Concurrent posting.** A double-clicked post wrote two events, and two simultaneous payments could overdraw the account. Post and unpost now lock the document row and the bank account row (#40).
- **The balance could go negative** through a backdated payment, a payment ahead of a posted future-dated payment, or the unpost of a receipt that funded a later payment. The balance may now never be negative on any date; the check is one indexed SQL query (about 1.5 ms for a typical payment on 1M events) (#46).

**Fixed — API and Security:**
- **Auth rate limit was one global bucket**; five requests from anyone locked sign-in for everyone. It is now per client address (#37).
- **Client address was spoofable** through the leftmost `X-Forwarded-For` value. The forwarded-header strategy is now `web-server` (Tomcat `RemoteIpValve`) (#37).
- **Malformed JSON and unsupported media types returned 500** with the parser message. They now return 400 and 415. Spring MVC exceptions keep their status, integrity violations return 409, and the catch-all logs at ERROR and returns a generic message (#36, #41).

**Changed:**
- Spring Boot 3.5.11 → 4.2.0: Spring Framework 7.1, Spring Security 7.2, Hibernate 7.4, Jackson 3, Tomcat 11, Testcontainers 2, JUnit Jupiter 6. IDE vulnerability warnings on `pom.xml` dropped from 57 to 1 (test scope) (#35).
- ECB client moved from the deprecated `RestTemplate` to `RestClient` (#35).
- Production profile: no SQL or DEBUG logging, `include-message=never`, `open-in-view=false`, no explicit dialect; the Hibernate statistics endpoint exists only in the `dev` profile (#42).
- Repository hygiene: `.mcp.json` untracked, debug workflows and the unused `AbstractSnapshotScheduler` removed, `exeption` packages renamed, English-only comments (#43).
- Documentation aligned with the code (#44); the coverage gate now actually runs in CI (#45); Markdown line breaks fixed (#51).
- Coverage: 1320+ test methods across 90 test files.

---

### Security Module

#### [0.0.7] - September 2026 ✅
**Security Hardening**

**Fixed:**
- **Cross-organization data exposure (P1 IDOR)** — any authenticated user could read another organization's data. Reads are now filtered by the caller's active organization in `OrganizationService`, `BankAccountService`, `AccountingPolicyService`, `BankReceiptService`, `BankPaymentService`, `AccountBalanceReportService` and `AccountTurnoverReportService`. ADMIN remains unrestricted; a caller with no active organization receives 403.
- **Authorization gaps** — only `/api/v1/**` was covered by method-based role rules. Everything else (`/api/banks`, `/api/currencies`, `/api/countries`, `/api/exchange-rates`, `/api/organizations`, `/api/counterparties`, `/api/accounting-policies`, `/api/bank-accounts`) fell through to `anyRequest().authenticated()`, so a GUEST could create a bank or delete a currency.
- **Service-layer denials returned 500** instead of 403 — `AccessDeniedException` reached the catch-all `@ExceptionHandler(Exception.class)`.
- **Missing refresh cookie returned 500** instead of 401, leaking the framework message `Required cookie 'refresh_token' ... is not present`. `@CookieValue` is now optional and raises `InvalidTokenException`.
- **Session renewal was broken end to end.** The client still expected a refresh token in the response body, stored the resulting `undefined` as a truthy string, and sent it as an `X-Refresh-Token` header — a header absent from the CORS allowlist, so Spring rejected the preflight with 403 and no `Access-Control-Allow-Origin`. Every refresh failed, tokens were cleared, and the UI degraded into a role-less state that looked like revoked permissions rather than an expired session.
- Stacktraces removed from fallback `/error` responses.
- `/error` permitted in the Swagger filter chain.
- **Self-registered users had no organization** — `register` now attaches the default organization, the same one Google sign-in uses, so new users are not denied with 403 on every scoped endpoint.
- **Unparsable token claims returned 500** — a signature-valid token with a non-numeric subject or an unknown role threw inside `JwtAuthenticationFilter`. The request now stays anonymous and gets the same 401 as any other rejected token.

**Added:**
- **Google Sign-In** — `POST /api/auth/google` verifies a Google ID token via `GoogleIdTokenVerifier`; unknown emails are auto-provisioned as GUEST.
- Defense-in-depth organization checks in the transaction and balance services.
- Token blacklist persisted to the database (previously in-memory only).
- Security audit entries persisted to the database.
- User revocation checked in `JwtAuthenticationFilter`.
- Public endpoint for latest exchange rates (`GET /api/exchange-rates/latest/{date}`).
- Frontend: Google sign-in button, admin user management screen, explicit session-expiry messaging.

**Changed:**
- Spring Boot 3.5.10 → 3.5.11.
- Coverage: 1230+ test methods across 74 test files.

**API Endpoints:**
- `POST /api/auth/google` — Google sign-in (public)

---

#### [0.0.6] - February 2026 ✅
**Spring Security & JWT Authentication**

**Added:**
- Complete Spring Security integration with JWT authentication
  - HMAC-SHA256 signed access tokens (15-minute expiration)
  - HttpOnly, Secure, SameSite=Strict refresh token cookies (7-day expiration)
  - Token blacklist via Caffeine cache (15-min TTL, 10K max entries)
- Role-based access control (RBAC) with three roles: ADMIN, USER, GUEST
  - GET `/api/v1/**` — any authenticated user
  - POST/PUT/PATCH `/api/v1/**` — USER or ADMIN
  - DELETE `/api/v1/**` — ADMIN only
  - `/api/admin/**` — ADMIN only
- User management system
  - `User` entity with email (unique), encoded password, role, organization FK
  - Registration, login, logout, password change endpoints
  - Admin endpoints for user listing, role changes, account enable/disable
- Account lockout protection (5 failed attempts = 30-minute lock)
- Rate limiting with Resilience4j (5 requests/60s on auth endpoints)
- Security audit event system (login, registration, lockout events)
- Security headers: HSTS (1 year), CSP, X-Frame-Options: DENY, X-Content-Type-Options: nosniff
- CORS configuration with configurable allowed origins
- Custom JSON error responses for 401 (Unauthorized) and 403 (Forbidden)
- Method-level security with `@PreAuthorize` annotations
- Multi-tenancy foundation: user-to-organization binding
- Admin ECB sync endpoint (`/api/admin/external-rate-sync/sync`)

**API Endpoints:**
- `POST /api/auth/register` — User registration (public)
- `POST /api/auth/login` — Login with access token + refresh cookie (public)
- `POST /api/auth/refresh` — Refresh access token via cookie (public)
- `POST /api/auth/change-password` — Change password (authenticated)
- `POST /api/auth/logout` — Logout and blacklist token (authenticated)
- `GET /api/admin/users` — List users, paginated (ADMIN)
- `GET /api/admin/users/{id}` — User details (ADMIN)
- `PATCH /api/admin/users/{id}/role` — Change user role (ADMIN)
- `PATCH /api/admin/users/{id}/status` — Enable/disable user (ADMIN)

**Breaking Changes:**
- Refresh token moved from response body to HttpOnly secure cookie
- All `/api/v1/**` endpoints now require authentication

**Technical Details:**
- New security module: 22 Java files (entities, services, controllers, filters, config)
- 99% instruction coverage on security subsystem
- 80+ security-specific test methods
- Dependencies added: spring-boot-starter-security, jjwt 0.12.6, resilience4j 2.2.0, caffeine

---

#### Test Performance Optimization (February 2026)

**Improved:**
- Test suite execution time reduced from 90-120s to ~51s
- Enabled `reuseForks=true` in Maven Surefire (was `false`, causing 67 JVM restarts)
- Converted 10 mapper tests from `@SpringBootTest` to pure unit tests
- Enabled Testcontainers reuse across test runs
- Optimized `@Transactional` usage for test cleanup
- Removed double cleanup in test infrastructure

**Stats:**
- 1120+ test methods across 67 test files
- ~51 seconds total execution time

---

### Banking Module (Production)

#### [0.0.5] - 2025-01-13 ✅
**Snapshot Validity & Bug Fixes**

**Added:**
- Snapshot validity tracking system (7 new files in `common/snapshot/`)
  - `SnapshotValidity.java` — Entity for tracking invalid snapshots
  - `ValidityStatus.java` — Enum for validity states
  - `SnapshotValidityRepository.java` — Repository with query methods
  - `AbstractSnapshotScheduler.java` — Base scheduler for recalculation
  - `AbstractSnapshotValidityService.java` — Base service for validity lifecycle
- Backdated transaction detection and auto-invalidation
  - Transactions older than 1 hour trigger snapshot invalidation
  - Integrated into `BankReceiptService` and `BankPaymentService`
- `BankAccountBalanceService.java` — Extracted from transaction service (197 lines)
- `BankAccountSnapshotValidityService.java` — Account-specific validity handling

**Fixed:**
- N+1 query issue in `BankReceiptRepository` and `BankPaymentRepository`
  - Added `LEFT JOIN FETCH b.country` and `LEFT JOIN FETCH b.counterparty`
  - 12 query methods updated
  - Performance: 41 queries → 1 query (~40x improvement)
- Boundary condition bug causing double-counted opening balance
  - Problem: Transactions at exact period start (00:00:00) counted twice
  - Fix: Changed query logic from `BETWEEN` to `>= AND <`
  - Removed unreliable `.minusNanos(1)` workarounds
  - Files: `BankAccountTransactionEventRepository`, `BankAccountBalanceSnapshotRepository`, `BankAccountBalanceService`, `AccountTurnoverReportService`

**Changed:**
- Refactored balance calculation logic into separate `BankAccountBalanceService`
- Renamed `common/report/` directory to `common/period/`
- Reorganized swagger config into `common/swagger/`

**Technical Details:**
- +1,627 lines / -211 lines
- 7 new Java files, 16 files modified
- 903 test methods across 55 test files

---

#### [0.0.4] - December 2024 ✅
**Banking Module: Event Sourcing Implementation** ⭐

**Pull Request**: [#10](https://github.com/TarasAntoniuk/finance/pull/10)

**Added:**

**Bank Receipts** — Incoming payment processing with 10+ transaction types:
- Customer payments, loan receipts, investments
- Refunds, interest income, internal transfers, other income

**Bank Payments** — Outgoing payment processing with 10+ transaction types:
- Supplier payments, salary disbursements, tax payments
- Loan repayments, contractor payments, utilities, rent, refunds

**Event Sourcing Architecture**:
- `BankAccountTransactionEvent` — Immutable event log with complete audit trail
- `BankAccountBalanceSnapshot` — Performance optimization cache
- Event-based balance calculation (real-time from event stream)
- Reversal support (unpost creates reversal events, never deletes)

**Document Lifecycle**:
- DRAFT → create and edit documents
- POST → finalize and create immutable events
- UNPOST → reverse with automatic reversal events
- CANCEL → mark as cancelled

**Financial Reports**:
- Account Balance Report (as of date, multi-currency)
- Account Turnover Report (period-based with opening/closing balances)
- Flexible filtering (organization, account, currency, date range)

**Technical Achievements:**
- Testcontainers for isolated integration tests
- PostgreSQL sequence synchronization
- Comprehensive Swagger documentation with request/response examples

**API Coverage:**
- Bank Receipts CRUD with lifecycle operations (post/unpost)
- Bank Payments CRUD with lifecycle operations (post/unpost)
- Financial Reports (balance, turnover)

*Complete API documentation: [Swagger UI](https://api.tarasantoniuk.com/swagger-ui/index.html)*

---

### Core Module (Production)

#### [0.0.3] - November 2024 ✅
**Core Module: Performance Optimization**

**Added:**
- Performance profiling with AOP monitoring for all service methods
- Bulk insert optimization for 190,000+ exchange rate records
- Historical data API endpoints with date range filtering
- JaCoCo code coverage with automated badge generation

**Improved:**
- Database query optimization (eliminated N+1 queries)
- Batch processing for ECB data import
- Test coverage increased to 95%+

**Technical Details:**
- Processing time: 190k records in ~15 seconds
- Memory optimization for large datasets
- Strategic database indexing

---

#### [0.0.2] - October 2024 ✅
**Core Module: ECB Integration**

**Added:**
- Automatic ECB synchronization with Spring `@Scheduled`
- Daily currency rate updates at 16:05 CET (cron: `0 5 16 * * *`)
- XML parsing from ECB endpoint
- Idempotent data loading (duplicate prevention)
- Currency management REST API
- Exchange rate query API with date range support

**Entities:**
- `Currency` — ISO 4217 compliant currency registry
- `ExchangeRate` — Daily rates with date, base/target currencies

**Technical Details:**
- Scheduled job with error handling and retry logic
- Transaction safety (all-or-nothing imports)
- 40+ currencies support

---

#### [0.0.1] - September 2024 ✅
**Core Module: Foundation**

**Added:**
- Project initialization with Spring Boot
- PostgreSQL 17 database setup
- Basic entity structure
- REST API skeleton with Swagger documentation

**Entities:**
- `Organization` — Multi-organization support with fiscal year policies
- `Bank` — Bank registry with SWIFT code validation
- `BankAccount` — Multi-currency accounts, multi-holder support
- `Counterparty` — Customer and supplier registry
- `Currency` — ISO 4217 currency codes
- `ExchangeRate` — Currency exchange rate storage

**Infrastructure:**
- Docker deployment configuration
- GitHub Actions CI/CD pipeline
- Test infrastructure with JUnit 5
- MapStruct for DTO mapping

---

## What's Next?

See [ROADMAP.md](ROADMAP.md) for planned features and enhancements.

---

## Contributing

Have suggestions? Open an issue on [GitHub](https://github.com/TarasAntoniuk/finance/issues) or contact me directly.
