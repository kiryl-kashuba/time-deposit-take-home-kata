-- V1 allowed |balance| < 9e13. Verification showed that the legacy double arithmetic posts exact
-- cents only below 2^44 (~1.76e13): above that, the stored "balance + booked interest" can be one
-- cent off. 1e13 (10 trillion) keeps a safety margin. A posting that would cross the limit fails,
-- and the whole posting rolls back, instead of storing a wrong cent.
ALTER TABLE time_deposits DROP CONSTRAINT time_deposits_balance_fits_double;
ALTER TABLE time_deposits ADD CONSTRAINT time_deposits_balance_exact_in_double
    CHECK (abs(balance) < 10000000000000);
