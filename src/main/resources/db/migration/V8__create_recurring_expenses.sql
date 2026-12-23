-- One row per fixed bill. Monthly rows are generated from it when a month is opened.
-- generated_until is the last month already generated: a deleted month never comes back.
CREATE TABLE recurring_expenses (
    id               BIGSERIAL PRIMARY KEY,
    user_id          BIGINT NOT NULL,
    description      VARCHAR(255),
    category         VARCHAR(50) NOT NULL,
    amount           NUMERIC(19, 2) NOT NULL,
    due_day          INTEGER NOT NULL,
    start_month      DATE NOT NULL,
    end_month        DATE,
    generated_until  DATE NOT NULL,
    legacy_group_id  UUID,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_recurring_expenses_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_recurring_expenses_amount_positive CHECK (amount > 0),
    CONSTRAINT ck_recurring_expenses_due_day CHECK (due_day BETWEEN 1 AND 31),
    CONSTRAINT ck_recurring_expenses_period CHECK (end_month IS NULL OR end_month >= start_month)
);

CREATE INDEX idx_recurring_expenses_user_id ON recurring_expenses (user_id);

ALTER TABLE monthly_expenses
    ADD COLUMN description VARCHAR(255),
    ADD COLUMN recurring_expense_id BIGINT,
    ADD COLUMN reference_month DATE,
    ADD CONSTRAINT fk_monthly_expenses_recurring_expense
        FOREIGN KEY (recurring_expense_id) REFERENCES recurring_expenses (id) ON DELETE SET NULL;

-- Turn the groups created by V7 into fixed bills, using the latest month's values.
INSERT INTO recurring_expenses
    (user_id, category, amount, due_day, start_month, end_month, generated_until, legacy_group_id)
SELECT DISTINCT ON (e.recurrence_group_id)
    e.user_id,
    e.category,
    e.amount,
    EXTRACT(DAY FROM e.due_date)::INTEGER,
    date_trunc('month', MIN(e.due_date) OVER (PARTITION BY e.recurrence_group_id)::TIMESTAMP)::DATE,
    date_trunc('month', e.due_date::TIMESTAMP)::DATE,
    date_trunc('month', e.due_date::TIMESTAMP)::DATE,
    e.recurrence_group_id
FROM monthly_expenses e
WHERE e.recurrence_group_id IS NOT NULL
ORDER BY e.recurrence_group_id, e.due_date DESC, e.id DESC;

-- If a due date was moved into another month of its group, only the first row of that month is linked.
UPDATE monthly_expenses e
SET recurring_expense_id = r.id,
    reference_month = ranked.month
FROM (
    SELECT id,
           recurrence_group_id,
           date_trunc('month', due_date::TIMESTAMP)::DATE AS month,
           ROW_NUMBER() OVER (
               PARTITION BY recurrence_group_id, date_trunc('month', due_date::TIMESTAMP)
               ORDER BY id) AS position
    FROM monthly_expenses
    WHERE recurrence_group_id IS NOT NULL
) ranked
JOIN recurring_expenses r ON r.legacy_group_id = ranked.recurrence_group_id
WHERE e.id = ranked.id
  AND ranked.position = 1;

ALTER TABLE recurring_expenses DROP COLUMN legacy_group_id;

CREATE UNIQUE INDEX uk_monthly_expenses_recurring_month
    ON monthly_expenses (recurring_expense_id, reference_month);
