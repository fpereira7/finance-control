-- Refunds are stored as negative amounts so that they reduce the statement total.
ALTER TABLE credit_card_transactions
    DROP CONSTRAINT ck_credit_card_transactions_amount_positive,
    ADD CONSTRAINT ck_credit_card_transactions_amount_not_zero CHECK (amount <> 0);
