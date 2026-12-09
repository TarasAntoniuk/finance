# Roadmap

Planned features and enhancements for the Financial Accounting System.

---

## Completed

### v0.0.7 — Security Hardening ✅

- **Cross-Tenant Access Closed (P1 IDOR)** — organization-scoped reads in organization, bank account, accounting policy, receipt, payment, balance and turnover services
- **Defense in Depth** — organization checks repeated in the transaction and balance services
- **Authorization Rules Tightened** — master data mutations restricted to ADMIN; operational data to USER/ADMIN; previously everything outside `/api/v1/**` fell through to `authenticated()`
- **Google Sign-In** — Google ID token verification with GUEST auto-provisioning
- **Correct Error Semantics** — service-layer denials return 403 and a missing refresh cookie returns 401, instead of both surfacing as 500 through the catch-all handler
- **Refresh Flow Repaired** — client aligned with the HttpOnly cookie contract; expired sessions now end at the login page with a stated reason instead of a silently role-less UI
- **Hardened Error Output** — stacktraces removed from fallback `/error` responses
- **Persistence** — token blacklist and security audit entries moved to the database
- **User Revocation** — revoked users rejected at the JWT filter
- **Coverage** — 1230+ test methods across 74 test files

### v0.0.6 — Spring Security Implementation ✅

- **JWT Authentication** — HMAC-SHA256 access tokens (15 min) + HttpOnly refresh cookies (7 days)
- **Role-Based Access Control** — ADMIN, USER, GUEST roles with endpoint-level authorization
- **User Management** — Registration, login, logout, password change, admin user management
- **Account Lockout** — 5 failed attempts = 30-minute lock
- **Rate Limiting** — Resilience4j (5 requests/60s on auth endpoints)
- **Token Blacklist** — Caffeine cache for immediate token invalidation
- **Security Headers** — HSTS, CSP, X-Frame-Options, X-Content-Type-Options
- **Audit Logging** — Security event publishing (login, registration, lockout)
- **Multi-Tenancy Foundation** — User-to-organization binding
- **Method-Level Security** — `@PreAuthorize` annotations
- **Custom Error Responses** — JSON 401/403 error handlers

### v0.0.5 — Frontend & Snapshot Validity ✅

- Basic frontend interface for API demonstration
- Snapshot validity tracking system
- Backdated transaction detection
- N+1 query fix (~40x improvement)
- Balance boundary condition fix

### v0.0.4 — Event Sourcing ✅

- Bank receipts (7 types) and payments (10 types)
- Event store with reversal events instead of deletes
- Document lifecycle: DRAFT → POSTED, unpost back to DRAFT with a reversal event
- Financial reports (balance & turnover)

### v0.0.3 — Performance Optimization ✅

- Bulk insert optimization (190k+ records)
- JaCoCo coverage enforcement
- Database query optimization

### v0.0.2 — ECB Integration ✅

- Automatic daily sync at 16:05 CET
- 40+ currencies, historical data

### v0.0.1 — Foundation ✅

- Project initialization, core entities, REST API, CI/CD pipeline

---

## In Progress (v0.0.8)

- Spring Boot 4.2 upgrade ✅
- Per-client rate limiting and forwarded-header hardening ✅
- Balance correctness: snapshot invalidation, nightly job transactions, row locks, never-negative rule ✅
- Production configuration cleanup ✅
- Item catalog, purchase invoices (EN 16931), counterparty settlements with invoice allocation ✅
- Supplier and contractor payments in settlements ✅
- Supplier refunds close prepayments in settlements ✅
- Contracts as a mandatory settlement key; balances by counterparty, contract and document ✅
- Sales invoices numbered on posting; receivables on the same settlement mechanism ✅

---

## Next Priority

### 🧾 Settlements, next steps
- Purchase credit notes (EN 16931 type 381): reduce the supplier debt for discounts and returns after the invoice; a supplier refund can then settle the credit note, not only a prepayment
- Ageing report by due date buckets
- Import of EN 16931 / Peppol UBL invoices
- Customer receipts with allocation to sales invoices, refunds of customer advances ✅

### 📦 Inventory & Lot Accounting
- Warehouses; purchase invoices receive goods as lots; stock balances and turnovers by warehouse, item and lot ✅
- Sales invoices issue goods FIFO, cost of goods sold on the invoice ✅
- Reservations on sales invoice drafts; on-hand, reserved and free stock ✅
- Stock reports in detail: movements with documents, unit cost, quantities per unit, lot and supplier filters, CSV export ✅
- Later: opening balances and surpluses, transfers between warehouses, write-offs, LIFO and weighted average, foreign-currency costs

### 🖥️ Frontend
- finance-ui is rewritten in Angular (released) ✅
- Catch up with the v0.0.8 API. Regenerate `schema.d.ts` (`npm run api:types`) after the API docs are deployed. ✅
- Item catalog page: list, create, edit, activate and deactivate (`/api/items`) ✅
- Purchase invoices: list, editor with lines and VAT, post and unpost (`/api/purchase-invoices`) ✅
- Settlements: payables per counterparty and open items (`/api/settlements/**`) ✅
- Bank payments: optional invoice allocations for supplier and contractor payments ✅
- Error messages for 422 (balance would go negative) and 409 (document already settled against) ✅

### 🧑‍💻 Services Catalog
- IT consulting services with hourly / daily / monthly rates and developer level tiers
- Price lists and service orders

---

## Future Enhancements

### Infrastructure
- Redis caching layer
- Apache Kafka for order processing events
- Kubernetes deployment
- Monitoring (Prometheus, Grafana)

### Features
- PDF/Excel report generation
- Email notifications
- Document approval workflow
- Advanced financial analytics

---

## Contributing

Have suggestions? Open an issue on [GitHub](https://github.com/TarasAntoniuk/finance/issues) or contact me directly.