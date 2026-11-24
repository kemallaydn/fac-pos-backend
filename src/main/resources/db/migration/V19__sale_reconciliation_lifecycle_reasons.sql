-- POS-BE-026: distinguish fiscal/sync uncertainty from payment or TMS rejection.
-- The existing case/outbox remain OPEN/PENDING only. No dispatch or resolution.
ALTER TABLE pos_sale_reconciliation_cases DROP CONSTRAINT ck_pos_reconcile_reason;
ALTER TABLE pos_sale_reconciliation_cases ADD CONSTRAINT ck_pos_reconcile_reason CHECK (
    reason_code IN ('PAYMENT_UNCERTAIN','TMS_UNCERTAIN','TMS_REJECTED',
        'LOCAL_ACK_LOST','DEVICE_RECOVERY','RECEIPT_UNCERTAIN','RECEIPT_REJECTED',
        'SYNC_UNCERTAIN','SYNC_REJECTED')
);
