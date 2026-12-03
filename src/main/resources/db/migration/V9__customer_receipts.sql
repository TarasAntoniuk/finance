-- Customer payments settle sales invoices (optionally named per invoice); CUSTOMER_REFUND returns a
-- customer's advance.

create table bank_receipt_allocations (
    receipt_id bigint not null,
    sales_invoice_id bigint not null,
    amount numeric(19,2) not null
);

alter table bank_receipt_allocations add constraint fk_bank_receipt_allocation_receipt foreign key (receipt_id) references bank_receipts;
create index idx_bank_receipt_allocation_receipt on bank_receipt_allocations (receipt_id);

-- PaymentType gained CUSTOMER_REFUND; the CHECK constraint Hibernate created lists the enum values.
ALTER TABLE bank_payments DROP CONSTRAINT IF EXISTS bank_payments_payment_type_check;
ALTER TABLE bank_payments ADD CONSTRAINT bank_payments_payment_type_check CHECK (payment_type IN (
    'SUPPLIER_PAYMENT', 'SALARY', 'TAX_PAYMENT', 'LOAN_REPAYMENT', 'CONTRACTOR_PAYMENT', 'UTILITY_PAYMENT',
    'RENT', 'REFUND', 'CUSTOMER_REFUND', 'INTERNAL_TRANSFER', 'OTHER'));
