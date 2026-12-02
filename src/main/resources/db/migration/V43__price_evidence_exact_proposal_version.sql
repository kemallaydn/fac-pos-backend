-- POS-ARCH-003 B1.8e.2d: V39 evidence must repeat V38 proposal draftVersion.
-- Existing FK checked tenant/store/proposal UUID but not the copied draft version.
-- This does NOT bind V38 historical proposal to current mutable V37 draft CAS.
-- Evidence, signature and proposal are still UNVERIFIED/PROPOSED, not sellable.
ALTER TABLE pos_internal_price_review_proposals
    ADD CONSTRAINT uk_price_review_v43_version_parent
        UNIQUE (merchant_id, store_id, id, draft_version);

-- Default PostgreSQL ADD FK validates every historical V39 row. A mismatch
-- FAILS the Flyway migration; do not silently rewrite any claimed evidence.
ALTER TABLE pos_internal_price_policy_evidence_submissions
    ADD CONSTRAINT fk_price_evidence_v43_exact_proposal_version
        FOREIGN KEY (merchant_id, store_id, proposal_id, draft_version)
        REFERENCES pos_internal_price_review_proposals
                   (merchant_id, store_id, id, draft_version)
        ON UPDATE RESTRICT ON DELETE RESTRICT;

-- V42 V39->V40/V41 identity FKs remain in force. No policy approval, price,
-- stock, quote or checkout authority is added.
