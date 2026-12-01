-- Online payments (Razorpay), refunds, and manual payouts to sellers.
ALTER TABLE orders ADD COLUMN payment_fee INT NOT NULL DEFAULT 0;
ALTER TABLE orders ADD COLUMN razorpay_order_id VARCHAR(40);
ALTER TABLE orders ADD COLUMN razorpay_payment_id VARCHAR(40);
ALTER TABLE orders ADD COLUMN paid_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE orders ADD COLUMN refund_id VARCHAR(40);
ALTER TABLE orders ADD COLUMN refund_status VARCHAR(10);
ALTER TABLE orders ADD COLUMN payout_status VARCHAR(10) NOT NULL DEFAULT 'NONE';
ALTER TABLE orders ADD COLUMN payout_paid_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE orders ADD COLUMN payout_reference VARCHAR(60);
CREATE UNIQUE INDEX ux_orders_razorpay_order ON orders (razorpay_order_id);
CREATE UNIQUE INDEX ux_orders_razorpay_payment ON orders (razorpay_payment_id);
CREATE INDEX idx_orders_payout ON orders (payout_status);

-- Where sellers want their cash payouts sent.
ALTER TABLE users ADD COLUMN upi_id VARCHAR(60);
