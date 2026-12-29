-- When yes_bid and yes_ask last came straight from an order book. The market list feed lags behind
-- the book, so it may not replace a quote that is newer than a minute.
ALTER TABLE markets ADD COLUMN quoted_at TIMESTAMPTZ;
