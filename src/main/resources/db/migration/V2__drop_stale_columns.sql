-- Columns left behind by ddl-auto=update after their entity fields were removed.
-- snapshot_date is NOT NULL without a default, so every snapshot insert failed on databases that still had it.
-- IF EXISTS keeps this a no-op on databases created from V1.
ALTER TABLE bank_account_balance_snapshots DROP COLUMN IF EXISTS snapshot_date;
ALTER TABLE bank_payments DROP COLUMN IF EXISTS bank_processed_at;
ALTER TABLE bank_receipts DROP COLUMN IF EXISTS bank_processed_at;
