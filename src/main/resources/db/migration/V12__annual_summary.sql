ALTER TABLE salaries
    DROP CONSTRAINT ck_salaries_type,
    ADD CONSTRAINT ck_salaries_type CHECK (type IN ('CLT', 'PJ', 'FREELANCE'));

-- Category chosen by the user for a merchant. It applies to every transaction of that
-- merchant, past and future: the category is resolved when the data is read.
CREATE TABLE card_category_rules (
    id            BIGSERIAL PRIMARY KEY,
    user_id       BIGINT NOT NULL,
    merchant_key  VARCHAR(255) NOT NULL,
    category      VARCHAR(50) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_card_category_rules_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT uk_card_category_rules_user_merchant UNIQUE (user_id, merchant_key)
);

-- Same protection as V9: only the table owner, used by this API, reaches the data.
ALTER TABLE card_category_rules ENABLE ROW LEVEL SECURITY;
