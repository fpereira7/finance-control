ALTER TABLE monthly_expenses
    ADD COLUMN recurrence_group_id UUID;

CREATE INDEX idx_monthly_expenses_recurrence_group_id
    ON monthly_expenses (recurrence_group_id);
