CREATE INDEX idx_accounts_user_id        ON accounts(user_id);
CREATE INDEX idx_transactions_source     ON transactions(source_account_id);
CREATE INDEX idx_transactions_target     ON transactions(target_account_id);
CREATE INDEX idx_transactions_created_at ON transactions(created_at DESC);
