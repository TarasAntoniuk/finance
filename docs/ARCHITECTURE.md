# System Architecture

## Overview

**Modular monolith** with clear separation between foundation (Core), business logic (Banking, Purchase, Settlement), and security (Security).

### Key Principles

- **Unidirectional Dependency** — Banking depends on Core, Core is independent
- **Event Sourcing** — Every posting is recorded as an event; corrections are reversal events, never deletes
- **Layered Structure** — entity → repository → service → controller in every module
- **JWT Security** — Stateless authentication with role-based access control and organization-scoped reads

---

## Module Structure
```
com.tarasantoniuk.finance
│
├── common/                   (Shared Infrastructure)
│   ├── entity/BaseEntity     createdAt, updatedAt, createdBy, updatedBy
│   ├── document/BaseDocument documentDate, status, organization
│   ├── config/               JPA auditing, provisioning properties
│   ├── swagger/              OpenAPI customisation
│   ├── period/               Report period calculation
│   ├── snapshot/             Snapshot validity tracking
│   ├── debug/                Hibernate statistics (dev profile only)
│   └── GlobalExceptionHandler, ErrorResponse
│
├── core/                     (Foundation Module - Independent)
│   ├── country/              Country registry
│   ├── organization/         Organizations
│   ├── counterparty/         Customer/supplier registry (shared across organizations)
│   ├── currency/             ISO 4217 currencies + data loader
│   ├── accountingpolicy/     Fiscal year policies
│   ├── item/                 Item catalog: services and goods, UN/ECE unit, EN 16931 VAT category and rate
│   └── externalexchangerate/ ECB integration + exchange rates
│       └── source/ecb/       ECBScheduler, ECBClient, ECBSyncService
│
├── banking/                  (Transaction Module - Depends on Core)
│   ├── common/               MonetaryDocument base, InsufficientBalanceException
│   ├── bank/                 Bank registry
│   ├── bankaccount/          Multi-currency accounts
│   ├── bankreceipt/          Incoming payments (7 types)
│   ├── bankpayment/          Outgoing payments (10 types)
│   ├── bankaccounttransaction/  Event store
│   ├── bankaccountbalance/   Balance calculation, daily snapshots, nightly jobs
│   └── report/               Financial reports
│       ├── accountbalance/   Balance reports
│       └── accountturnover/  Turnover reports
│
├── settlement/               (Counterparty Settlements - Depends on Core)
│                             Movements + open items per invoice; FIFO payment allocation
│
├── purchase/                 (Purchase Module - Depends on Settlement and Core)
│   └── purchaseinvoice/      Purchase invoice on EN 16931 fields
│
├── sales/                    (Sales Module - Depends on Settlement and Core)
│   └── salesinvoice/         Sales invoice, numbered on posting
│
├── inventory/                (Inventory Module - Depends on Core)
│   ├── warehouse/            Warehouses of an organization
│   ├── stock/                Lots, append-only stock movements, lot balances
│   └── report/               Stock balances and turnovers by warehouse, item and lot
│
└── security/                 (Security Module - Cross-cutting)
    ├── auth/                 Register, login, Google sign-in, refresh, logout; per-client rate limit
    ├── jwt/                  JWT generation & validation, JwtAuthenticationFilter
    ├── user/                 User entity, admin management, revocation
    ├── token/                Refresh tokens, token blacklist
    ├── config/               SecurityFilterChain, CORS, 401/403 handlers
    └── audit/                Security event logging
```

### Module Dependencies
```
Security Module (cross-cutting, protects all endpoints)
    ↓
Banking Module          Purchase Module
    ↓      ↘          ↙      ↓
    ↓   Settlement Module    ↓
    ↓          ↓             ↓
Core Module (Country, Organization, Counterparty, Currency, AccountingPolicy, ExternalExchangeRate, Item)
    ↓ uses
Common Infrastructure (BaseEntity, BaseDocument, SnapshotValidity)
```

**Rule**: Banking → Settlement → Core → Common and Purchase → Settlement → Core → Common, unidirectional only. Banking and Purchase do not depend on each other; they share settlement document type names through `SettlementDocumentTypes`. Purchase and Sales → Inventory → Core; Inventory does not depend on Settlement. Security is cross-cutting.

---

## Domain Model

![Domain Model](uml/domain-model.png)

*[View PlantUML source](uml/domain-model.puml)*

### Entity Hierarchy
```
BaseEntity (audit fields: createdAt, updatedAt, createdBy, updatedBy)
    ↓
BaseDocument (status: DRAFT / POSTED / CANCELLED)
    ↓
MonetaryDocument (account, amount, currency, counterparty)
    ├── BankReceipt (incoming payments)
    └── BankPayment (outgoing payments)

User (email, password, role, organization, lockout tracking)
RefreshToken (tokenHash, expiresAt, revoked, used)
BlacklistedToken (jti, expiresAt)
SecurityAuditEntry (action, email, ip, occurredAt)

BankAccountTransactionEvent (event store)
BankAccountBalanceSnapshot (daily balance snapshot)
SnapshotValidity (marks snapshots stale after backdated events)

BaseDocument
    └── PurchaseInvoice (supplier, invoice number, issue/due date, currency, totals)
            └── PurchaseInvoiceLine (item, quantity, unit, price, VAT category/rate)

Item (catalog entry)
SettlementMovement (append-only settlement record)
SettlementOpenItem (open amount per invoice or prepayment)
BankPayment ── BankPaymentAllocation (purchase invoice, amount)
```

### Key Entities

**Core Module (Foundation):**
- `Country` — Country registry with ISO codes and currency references
- `Organization` — Legal entities with registration details; every scoped record belongs to one
- `Counterparty` — Customer/supplier registry with tax identification. Deliberately global: the same supplier is shared by several organizations; visibility comes from the scoped documents that reference it
- `Currency` — ISO 4217 codes, symbols, minor units (decimal precision)
- `AccountingPolicy` — Fiscal year policies per organization
- `ExternalExchangeRate` — Daily rates from ECB (190k+ records)
- `Item` — Catalog entry used on document lines: type SERVICE/GOODS, UN/ECE Recommendation 20 unit code, default VAT category (EN 16931 BT-151) and rate. Global, like counterparties

**Banking Module (Transactions):**
- `Bank` — Bank registry with SWIFT codes
- `BankAccount` — Multi-currency accounts with holder types (ORGANIZATION/COUNTERPARTY). Only organization accounts carry events and snapshots; counterparty accounts are reference data on documents
- `BankReceipt` — 8 receipt types; customer payments may list the sales invoices they settle (CUSTOMER_PAYMENT, LOAN_RECEIVED, INVESTMENT, SUPPLIER_REFUND, REFUND, INTEREST_INCOME, INTERNAL_TRANSFER, OTHER_INCOME)
- `BankPayment` — 10 payment types (SUPPLIER_PAYMENT, SALARY, TAX_PAYMENT, LOAN_REPAYMENT, CONTRACTOR_PAYMENT, UTILITY_PAYMENT, RENT, REFUND, INTERNAL_TRANSFER, OTHER)
- `BankAccountTransactionEvent` — One event per posting or reversal
- `BankAccountBalanceSnapshot` — End-of-day balance and turnovers per account

**Purchase and Settlement Modules:**
- `PurchaseInvoice` — Invoice received from a supplier; fields follow EN 16931 business terms; totals derived from lines
- `PurchaseInvoiceLine` — Line with item, quantity, unit, net price, VAT category and rate; line net derived
- `SettlementMovement` — Append-only record of what is owed: positive = more, negative = less; storno rows for reversals
- `SettlementOpenItem` — Current open amount per invoice (positive) or prepayment (negative); exists only while not zero
- `BankPaymentAllocation` — Explicit part of a supplier payment assigned to one purchase invoice

**Security Module (Authentication & Authorization):**
- `User` — Email (unique), encoded password, role (ADMIN/USER/GUEST), organization FK, lockout fields
- `RefreshToken` — Token hash, expiration, revoked/used flags
- `BlacklistedToken` — `jti` of logged-out access tokens until they expire
- `SecurityAuditEntry` — Persisted security events

---

## Security Architecture

### Authentication Flow
```
Client                          Server
  |                               |
  |-- POST /api/auth/login ------>|
  |   {email, password}           |-- Per-client rate limit (5/60s per address)
  |                               |-- Validate credentials, check lockout
  |                               |-- Generate JWT access token (15 min)
  |                               |-- Generate refresh token (7 days), store its hash
  |                               |-- Publish audit event
  |<-- 200 {accessToken} ---------|
  |   Set-Cookie: refresh_token   |
  |   (HttpOnly, Secure, Strict,  |
  |    Path=/api/auth/refresh)    |
  |                               |
  |-- GET /api/... -------------->|
  |   Authorization: Bearer <jwt> |
  |                               |-- JwtAuthenticationFilter
  |                               |   1. Extract Bearer token
  |                               |   2. Validate signature (HMAC-SHA256) and claims
  |                               |   3. Reject blacklisted jti (Caffeine cache, then DB)
  |                               |   4. Reject revoked users
  |                               |   5. Set JwtPrincipal in SecurityContext
  |<-- 200 response --------------|
```

`POST /api/auth/google` follows the same path after verifying a Google ID token; unknown emails are auto-provisioned as GUEST in the default organization.

### JWT Token Structure
- **Algorithm**: HMAC-SHA256
- **Access Token** (15 min): claims `jti`, `sub` (userId), `email`, `role`, `orgId`, `iss`
- **Refresh Token** (7 days): never in a response body; HttpOnly, Secure, SameSite=Strict cookie scoped to `/api/auth/refresh`

### Security Filter Chains
1. **Public chain** (Order=1): `/swagger-ui/**`, `/swagger-ui.html`, `/v3/api-docs/**`, `/api-docs/**`, `/webjars/**`, `/actuator/health`, `/error` — permitted without authentication
2. **Main API chain** (Order=2): stateless JWT authentication

### Authorization Rules
| Endpoint Pattern | HTTP Method | Required Role |
|---|---|---|
| `/api/auth/register`, `/login`, `/google`, `/refresh` | POST | None (public) |
| `/api/auth/logout`, `/api/auth/change-password` | POST | Any authenticated |
| `/api/exchange-rates/latest/{date}` | GET | None (public) |
| `/api/admin/**` | Any | ADMIN |
| Master data: `/api/banks/**`, `/api/currencies/**`, `/api/countries/**`, `/api/exchange-rates/**` | GET | Any authenticated |
| Master data | POST/PUT/PATCH/DELETE | ADMIN |
| `/api/organizations/**` | GET | Any authenticated |
| `/api/organizations/**` | PUT/PATCH | USER or ADMIN (USER: own organization only, enforced in the service) |
| `/api/organizations/**` | POST/DELETE | ADMIN |
| Operational data: counterparties, items, accounting policies, bank accounts, receipts, payments, purchase and sales invoices, warehouses | GET | Any authenticated |
| Operational data | POST/PUT/PATCH | USER or ADMIN |
| Operational data | DELETE | ADMIN |
| `/api/settlements/**` | GET | Any authenticated (scoped to the caller's organization) |
| `/api/inventory/reports/**` | GET | Any authenticated (scoped to the caller's organization) |
| Anything else under `/api/**` | Any | Any authenticated |

### Organization Scoping

Endpoint roles alone do not stop a USER from reading another organization's data. Reads in `OrganizationService`, `BankAccountService`, `BankAccountBalanceService`, `BankAccountTransactionService`, `BankReceiptService`, `BankPaymentService`, `AccountingPolicyService`, `AccountBalanceReportService`, `AccountTurnoverReportService`, `PurchaseInvoiceService`, `SalesInvoiceService`, `SettlementQueryService`, `ContractService`, `WarehouseService` and `StockReportService` are filtered by the caller's active organization. Counterparties and items are deliberately global. ADMIN is unrestricted; a caller without an active organization gets 403. Filtering uses explicit `organizationId` arguments in repository queries.

### Error Semantics
- **401** — no valid identity: missing, expired, blacklisted or revoked token; missing or invalid refresh cookie
- **403** — valid identity, insufficient rights: role mismatch or a service-layer denial such as cross-organization access
- **400 / 415** — malformed body or failed validation, unsupported media type; framework exceptions keep their own status
- **409** — state conflict: wrong document status, duplicate (code, supplier invoice number), or a document that other documents have settled against
- **422** — business rule: the bank account balance would become negative on some date
- **500** — unexpected errors only; logged with stack trace, the response carries a generic message

### Security Features
- **Account Lockout**: 5 failed login attempts = 30-minute lock
- **Rate Limiting**: 5 requests per 60 s on register, login and Google sign-in, **per client address**. The client address comes from Tomcat's `RemoteIpValve` (`server.request.header.forwarded.strategy=web-server`), which trusts `X-Forwarded-For` only through internal proxies
- **Token Blacklist**: logged-out `jti` values in the database, cached in Caffeine (15 min, 10K entries)
- **User Revocation**: a role change or deactivation revokes the user's access tokens (in-memory, 15 min) and refresh tokens (database)
- **Password Validation**: strength requirements on registration and change
- **Security Headers**: X-Frame-Options: DENY, HSTS (1 year), CSP `default-src 'self'; frame-ancestors 'none'`, X-Content-Type-Options: nosniff
- **CORS**: configurable origins; allowed headers `Authorization` and `Content-Type`
- **Audit Events**: login success/failure, registration, logout, account lockout

---

## Core Module: Foundation Entities

### ECB Integration (Automated Exchange Rates)

```
ECBScheduler (@Scheduled: 0 5 16 * * *, Europe/Paris)
    ↓
ECBClient (RestClient, HTTP GET XML feed, 10 s connect / 30 s read timeout)
    ↓
ECBSyncService (parse XML → batch insert)
    ↓
ExternalExchangeRate (190k+ records)
```

1. **Daily Trigger** — 16:05 CET, after ECB publishes rates
2. **Download XML** — ECB daily or historical feed
3. **Parse & Validate** — 40+ currency rates
4. **Batch Insert** — idempotent; a unique constraint on `(exchange_date, currency_from_id, currency_to_id, source)` prevents duplicates
5. **Startup** — loads the historical feed when the table is empty; `ecb.sync.enabled=false` disables syncing
6. **Manual Sync** — `POST /api/admin/external-rate-sync/sync` (ADMIN)

---

## Banking Module: Event Sourcing

### Posting Flow
```
User creates BankReceipt / BankPayment (DRAFT)
    ↓
POST /api/v1/bank-receipts/{id}/post
    ↓
BankReceiptService.post()
    ├── lock the document row (SELECT ... FOR UPDATE), check status = DRAFT
    ├── payments: lock the bank account row
    ↓
BankAccountTransactionService.postDocument()
    ├── lock the bank account row
    ├── write BankAccountTransactionEvent (DEBIT for receipts, CREDIT for payments)
    └── invalidate snapshots if the event lands behind an existing snapshot
    ↓
payments: BankAccountBalanceService.ensureBalanceNonNegativeFrom(date)
payments of type SUPPLIER_PAYMENT / CONTRACTOR_PAYMENT: SettlementService.postPayment(...)
receipts of type CUSTOMER_PAYMENT: SettlementService.postPayment(...)
payments of type CUSTOMER_REFUND, receipts of type SUPPLIER_REFUND: SettlementService.postRefund(...)
    ↓
Document status = POSTED
```

Row locks make concurrent requests for the same document or account run one after another: a double-clicked post writes one event, and two payments cannot both pass the balance check. Any exception rolls the whole posting back, the bank event included.

### Balance May Never Be Negative

The balance of a bank account may not be negative on any date, past or future. After a payment is posted, or a receipt is unposted, one SQL query computes the lowest running balance from the document's date on (a window `SUM(...) OVER (ORDER BY transaction_date_time, id)` over the account's events, future-dated ones included) and adds it to the balance at that date. Below zero means 422 and a rollback. With the `(bank_account_id, transaction_date_time)` index the check takes about 1.5 ms for a typical payment and 130 ms for a payment backdated by a year on an account with 1,000,000 events.

### Event Store

**Table:** `bank_account_transaction_events`

**Event Fields:**
- `bankAccount`, `organization`, `currency` — context
- `transactionDateTime` — the document's date; backdated documents produce backdated events
- `transactionType` (DEBIT = money in, CREDIT = money out), `amount`
- `documentType`, `documentId` — source document
- `balanceAfter` — balance at insert time (informational; not recalculated for backdated events)
- `isReversed`, `reversedByEventId` — reversal links

**Mutability:** events are never deleted and amounts are never changed. The only update is the reversal link: when a document is unposted, the original event gets `is_reversed = true` and `reversed_by_event_id`.

### Document Lifecycle
```mermaid
stateDiagram-v2
    [*] --> DRAFT: create()
    DRAFT --> POSTED: post()
    POSTED --> DRAFT: unpost()
    DRAFT --> [*]: delete()

    note right of POSTED
        Writes a transaction event
    end note

    note right of DRAFT
        Unpost writes a reversal event
        and marks the original as reversed
    end note
```

- `DRAFT` — editable and deletable, no events
- `post()` → `POSTED` — writes one event
- `unpost()` → `DRAFT` — writes a reversal event with the original date and the opposite type; the original is marked reversed
- Repost after unpost — writes a new event and marks the previous reversal as reversed
- `CANCELLED` exists in `DocumentStatus` but no operation sets it yet

### Balance Calculation

Balance of an account at a moment T:
```
Balance(T) = closing balance of the latest valid snapshot before T
           + Σ DEBIT amounts − Σ CREDIT amounts of events after the snapshot and before T
```
Events with `is_reversed = true` and reversal events themselves are excluded, so an unposted document contributes nothing.

### Daily Snapshots

- A snapshot of day D is stored at D+1 00:00 with opening balance, debit and credit turnovers and closing balance.
- **00:30** — `createDailySnapshots` creates yesterday's snapshot for every active organization account.
- **Invalidation** — when an event (post, reversal, repost) lands before an existing snapshot, a `snapshot_validity` row marks that snapshot and all later ones stale. Until they are rebuilt, balance calculation ignores them.
- **01:00** — `recalculateInvalidSnapshots` rebuilds stale snapshots from the backdated day onwards.
- Each account is processed in its own transaction: a failure is logged and rolled back for that account only, and its validity row stays for the next run.

---

## Purchases and Counterparty Settlements

### Purchase Loop
```
Item catalog (/api/items)
    ↓ lines reference items
PurchaseInvoice DRAFT  ──post──▶  SettlementService.postInvoice: + gross amount on the invoice,
    │                             then consume the supplier's prepayments, oldest first
    │
BankPayment SUPPLIER_PAYMENT ──post──▶  SettlementService.postPayment:
    (optional allocations)              1. listed invoices
                                        2. otherwise unpaid invoices, oldest due date first
                                        3. remainder = prepayment
    │
BankReceipt SUPPLIER_REFUND ──post──▶  SettlementService.postRefund:
                                       closes unused prepayments, oldest first;
                                       a refund above them is refused (409)

BankReceipt CUSTOMER_PAYMENT ──post──▶  SettlementService.postPayment (CUSTOMER contract):
    (optional allocations)              listed sales invoices, else oldest due date first;
                                        remainder = the customer's advance
BankPayment CUSTOMER_REFUND ──post──▶  SettlementService.postRefund (CUSTOMER contract):
                                       returns unused advances, oldest first; above them 409
    ↓
GET /api/settlements/payables   — balance and overdue amount per counterparty and currency
GET /api/settlements/counterparties/{id}/open-items — unpaid invoices and prepayments
```

### Purchase Invoice

Header and line fields are named after EN 16931 business terms (BT-1 supplier invoice number, BT-2 issue date, BT-9 due date, BT-5 currency, BT-129 quantity, BT-130 unit, BT-146 net price, BT-151/152 VAT category and rate). Totals are never entered: line net = quantity × price rounded to cents, and VAT is computed once per category-and-rate group (BG-23), so the totals match an electronic invoice from the supplier. The supplier invoice number is unique per organization and supplier. The lifecycle and row locking are the same as for bank documents.

### Settlement Mechanism

Two tables and no background jobs:

- **`counterparty_settlement_movements`** — append-only. Key: organization, counterparty, contract, currency, plus the settlement document (the invoice, or the payment itself for a prepayment). Positive amount: owed more; negative: owed less. Reversal writes storno rows with the negated amount. Any balance is a plain `SUM(amount)`.
- **`counterparty_settlement_open_items`** — current open amount per settlement document, updated in the same transaction. A row exists only while the amount is not zero, so the table holds exactly the unpaid invoices and unused prepayments.

Reports read only the open items, so their cost does not grow with history. Every write first locks the counterparty row, which serialises all postings for one counterparty. Lock order across the system: document → bank account → counterparty.

**Reversal rules.** A document cannot be reversed while other documents have settled against it: an invoice with payments allocated, or a payment whose prepayment an invoice has used. The API answers 409, and the dependent document must be unposted first. A reversal therefore never leaves a negative invoice or a dangling allocation. The same holds for a prepayment a supplier refund has closed: the refund is unposted first.

**Supplier refunds.** A `SUPPLIER_REFUND` receipt returns money the organization paid in advance. It closes the supplier's unused prepayments, oldest first. Money a supplier sends without a prepayment (a discount or a return after the invoice was paid) needs a credit note to reduce the debt first. Credit notes do not exist yet, so such a refund is refused with 409 instead of opening a false "we owe" balance. Plain `REFUND` (insurer, tax office, bank) stays outside settlements.

**Customer receipts.** A `CUSTOMER_PAYMENT` receipt settles the customer's sales invoices under a `CUSTOMER` contract: the invoices it lists, otherwise the oldest due date first. The remainder is the customer's advance, which the next sales invoice consumes. A `CUSTOMER_REFUND` payment returns unused advances, oldest first; a refund above them is refused with 409. Drafts of these types saved without a contract are refused on posting until one is chosen.

**Contracts.** Every document that writes settlements references a contract of its organization and counterparty. A contract is typed: `SUPPLIER` for purchases, supplier payments and refunds; `CUSTOMER` for sales, customer payments and customer refunds. Allocation, prepayment offsets and refunds stay within one contract. `GET /api/settlements/balances` shows the counterparty's net balance, then each contract's balance, then its open documents. Documents entered before contracts were moved by migration V4 to a `SUPPLIER` contract "MAIN" per organization and counterparty.

**Sales and receivables.** A sales invoice uses the same header, lines and VAT rules as a purchase invoice (shared `core.invoice`). Posting writes the customer's debt under a `CUSTOMER` contract. The contract type gives the direction (`SettlementDirection`): amounts are stored from the organization's side, so the customer's debt is negative and a customer advance positive. Allocation, advance offsets and refunds run the same code for both sides, in debt terms. `GET /api/settlements/receivables` shows what customers owe (positive), `/payables` what the organization owes suppliers; `/balances` nets both per counterparty.

**Sales invoice numbers.** The first posting takes the next number of the organization and issue year from `sales_invoice_number_series` with one upsert. The counter row stays locked until the posting commits: concurrent postings wait, and a rolled-back posting returns its number. The number is kept after unposting, and a numbered draft cannot be deleted, so the series has no gaps.

**Not yet:** customer receipts with allocation, refunds to customers, credit notes, ageing buckets, Peppol/UBL import.

## Inventory and Lots

```
PurchaseInvoice with GOODS lines ──post──▶ StockService.receive: one lot per item, cost = net amount
    (warehouseId required)                 (accounting policy currency only; VAT stays out of cost)
    ↓
SalesInvoice with GOODS lines ──post──▶ StockService.issue: FIFO, lots received on or before the
    (warehouseId required)               invoice date, oldest first; each line keeps its cost of goods
    ↓
GET /api/inventory/stock              — current on hand, reserved and free per warehouse and item
GET /api/inventory/reports/balances   — quantity and cost at the end of a date
GET /api/inventory/reports/turnovers  — opening, received, issued, closing for a period
    (groupBy any of WAREHOUSE, ITEM, LOT)
```

- **Lot** — the receipt document is the lot: one `inventory_lots` row per (document, item), ordered by the document date for FIFO. It is kept after unposting and reused on reposting.
- **`inventory_movements`** — append-only. Key: organization, warehouse, item, lot. Quantity and cost are signed (positive in, negative out); `direction` is `RECEIPT` or `ISSUE`. Reversal writes storno rows that keep the original direction, so a reversed document nets to zero in its turnover column.
- **`inventory_lot_balances`** — current quantity and cost per warehouse and lot, kept in step in the same transaction. A row exists only while the quantity is positive.
- **Valuation** — the accounting policy of the organization and year gives the cost currency. Goods in another currency, or without a policy for the year, are refused with 422. FIFO is the default method.
- **Locking** — every stock write locks the warehouse row first. Lock order across the system: document → number series → bank account → counterparty → warehouse.
- **FIFO issue** — each goods line takes lots of its item received on or before the invoice date, oldest first, from their current balance. A partial take costs its share of the lot's remaining cost, rounded to cents; the last unit takes what is left, so a lot's cost is always used up exactly. Not enough stock → 422 and the whole posting rolls back. The accounting policy must value goods by FIFO (or leave the method empty).
- **Backdated issues** are not re-costed: they take old lots from their current balance, so one may be refused when later issues already used those lots. Unpost the later issues and post in date order.
- **Reversal** — a receipt cannot be unposted while other documents have taken goods from its lots (409). Unposting a sales invoice returns its goods to the lots they came from.
- **Units** — goods lines must use the item's unit; there is no unit conversion.

- **Reservations** (`inventory_reservations`) — `POST /api/sales-invoices/{id}/reserve` holds the draft's goods per warehouse and item, not per lot; `/release` frees them, and editing or deleting the draft releases them too. Free stock = on hand − reserved. Reserving or issuing more than the free stock answers 422; a document's own reservation counts as free for it, and posting uses it up. Unposting a receipt that would leave less on hand than is reserved is refused (409). Reservations lock the warehouse row like stock writes.

**Next:** opening balances and surpluses, transfers between warehouses, write-offs, other valuation methods.

## Design Decisions

### Why Event Sourcing?

✅ **Complete Audit Trail** — every posting and reversal recorded  
✅ **Temporal Queries** — balance as of any date  
✅ **Reversal Support** — unpost without deleting history

### Why Modular Monolith?

✅ **Simplicity** — single deployable unit  
✅ **Clear Boundaries** — modules can be split later  
✅ **Performance** — no network overhead between modules

### Why JWT (not session-based)?

- **Stateless** — no server-side session storage
- **Scalable** — works across instances without session affinity
- **Flexible** — claims carry role and organization, reducing DB lookups

### Trade-offs

**Pros:**
- Complete transaction history
- Time-travel queries
- Stateless security

**Cons:**
- Event table grows over time (mitigated by daily snapshots)
- Backdated postings require snapshot invalidation and recalculation
- JWT cannot be revoked natively (mitigated by the blacklist and user revocation)

---

## Database Schema

### Entity-Relationship Diagram

![Database ERD](diagrams/ERD.png)

Flyway owns the schema: versioned SQL scripts in `src/main/resources/db/migration`, run at startup. Hibernate only validates that the entities match (`ddl-auto=validate`). `V1__baseline_schema.sql` is the schema Hibernate generated before Flyway; databases created in that era are baselined at V1 and never run it. Every schema change, including a new value in an enum column (Hibernate created CHECK constraints for them), needs a new migration.

### Key Tables

**Core Module:**
- `countries`, `organizations`, `counterparties`, `currencies`, `accounting_policies`
- `external_exchange_rates` — 190k+ historical rates

**Banking Module:**
- `banks`, `bank_accounts`
- `bank_receipts`, `bank_payments` — documents
- `bank_account_transaction_events` — event store
- `bank_account_balance_snapshots` — daily snapshots
- `snapshot_validity` — stale-snapshot markers

**Core, Purchase and Settlement Modules:**
- `items` — catalog
- `contracts` — contracts with suppliers and customers, per organization
- `purchase_invoices`, `purchase_invoice_lines` — purchase documents
- `sales_invoices`, `sales_invoice_lines` — sales documents
- `sales_invoice_number_series` — gapless number counter per organization and year
- `bank_payment_allocations` — explicit invoice allocations of supplier payments
- `counterparty_settlement_movements` — append-only settlement records
- `counterparty_settlement_open_items` — unpaid invoices and unused prepayments

**Security Module:**
- `users`, `refresh_tokens`, `blacklisted_tokens`, `security_audit_entries`

### Indexes

As declared on the entities:
- `external_exchange_rates` — unique `(exchange_date, currency_from_id, currency_to_id, source)`; `(exchange_date, id)`
- `bank_account_transaction_events` — `bank_account_id`; `(bank_account_id, transaction_date_time)`; `(document_type, document_id)`; `transaction_date_time`; `created_at`
- `bank_account_balance_snapshots` — `bank_account_id`; `snapshot_date_time`; `(organization_id, snapshot_date_time)`
- `bank_receipts`, `bank_payments` — `account_id`; `counterparty_id`; `external_transaction_id`; `status`; `transaction_date_time`
- `bank_accounts` — `account_number`; `(holder_type, holder_id)`
- `snapshot_validity` — unique `(snapshot_type, entity_id, invalid_from_date)`; `(snapshot_type, entity_id, status)`
- `users(email)`, `refresh_tokens(token_hash)`, `blacklisted_tokens(expires_at)`
- `security_audit_entries` — `action`; `email`; `occurred_at`
- `items` — unique `code`; `(name, id)`
- `purchase_invoices` — unique `(organization_id, supplier_id, supplier_invoice_number)`; `(organization_id, transaction_date_time)`; `supplier_id`
- `counterparty_settlement_movements` — `(settlement_document_type, settlement_document_id)`; `(source_document_type, source_document_id)`; `(organization_id, counterparty_id, contract_id, currency_id, movement_date_time)`
- `counterparty_settlement_open_items` — unique `(settlement_document_type, settlement_document_id)`; `(organization_id, counterparty_id, contract_id, currency_id, due_date)`

Known gap: there is no `organization_id` index on receipts and payments although every scoped list filters by it.

### Sequences

Hibernate sequences with `allocationSize = 50`: `bank_id_seq`, `bank_account_id_seq`, `bank_receipt_id_seq`, `bank_payment_id_seq`, `user_id_seq`, `refresh_token_id_seq`, `security_audit_entry_id_seq`, `external_exchange_rate_id_seq`.

---

## API Structure

All endpoints are documented in [Swagger UI](https://api.tarasantoniuk.com/swagger-ui/index.html).

**Authentication** (`/api/auth`): `register`, `login`, `google`, `refresh`, `change-password`, `logout`

**Admin:** `/api/admin/users`, `/api/admin/external-rate-sync`

**Core Module:** `/api/countries`, `/api/organizations`, `/api/counterparties`, `/api/currencies`, `/api/accounting-policies`, `/api/exchange-rates`, `/api/items`

**Banking Module:**
- `/api/banks`, `/api/bank-accounts`
- `/api/v1/bank-receipts`, `/api/v1/bank-payments` — CRUD plus `POST /{id}/post` and `POST /{id}/unpost`
- `/api/v1/banking/reports/account-balances`
- `/api/v1/banking/reports/account-turnovers`, `/api/v1/banking/reports/account-turnovers/{accountId}/details`

**Purchase Module:** `/api/purchase-invoices` — CRUD of drafts plus `POST /{id}/post` and `POST /{id}/unpost`

**Settlements:** `/api/settlements/payables`, `/api/settlements/counterparties/{counterpartyId}/open-items`

Every endpoint documents its error responses with the shared `ErrorResponse` schema: 401/403 on protected endpoints, 400 where there is a body, 404 for path ids, plus 409/422 where they apply.

**Debug** (`dev` profile only): `/api/debug/hibernate-stats`

---

## Runtime and Deployment

- **Profiles**: `feature` (local), `dev`, `stable` (deployed), `test` (Surefire), `ci` (Maven profile with the coverage gate)
- **CI**: the `Test Coverage` workflow runs on every pull request and on pushes to `dev`
- **CD**: a push to `dev` runs the tests, builds the JAR, copies it to the server and restarts the `finance-app` container with the `stable` profile; the workflow then checks `/actuator/health`
- **Server**: the app container listens on `127.0.0.1:8080`; nginx, certbot and PostgreSQL are shared services in the separate `server-prod` repository and reach the app over the `app-network` Docker network

---

**Version**: 0.0.8-SNAPSHOT  
**Last Updated**: November 2026
