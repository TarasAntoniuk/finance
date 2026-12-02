-- ReceiptType gained SUPPLIER_REFUND; the CHECK constraint Hibernate created lists the enum values.
ALTER TABLE bank_receipts DROP CONSTRAINT IF EXISTS bank_receipts_receipt_type_check;
ALTER TABLE bank_receipts ADD CONSTRAINT bank_receipts_receipt_type_check CHECK (receipt_type IN (
    'CUSTOMER_PAYMENT', 'LOAN_RECEIVED', 'INVESTMENT', 'SUPPLIER_REFUND', 'REFUND',
    'INTEREST_INCOME', 'INTERNAL_TRANSFER', 'OTHER_INCOME'));
