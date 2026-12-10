-- V60: Shop followers timestamps/indexes, user_device_tokens for FCM, and notification enhancements

-- 1. Enhance shop_followers with id, followed_at, and indexes
ALTER TABLE shop_followers
    ADD COLUMN IF NOT EXISTS id BIGSERIAL,
    ADD COLUMN IF NOT EXISTS followed_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;

CREATE INDEX IF NOT EXISTS idx_shop_followers_user_id ON shop_followers (user_id);
CREATE INDEX IF NOT EXISTS idx_shop_followers_shop_id ON shop_followers (shop_id);

-- 2. Create user_device_tokens for Android, iOS, and Web FCM tokens
CREATE TABLE IF NOT EXISTS user_device_tokens (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    fcm_token VARCHAR(512) NOT NULL UNIQUE,
    device_type VARCHAR(32) NOT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_device_token_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_user_device_tokens_user_id ON user_device_tokens (user_id);

-- 3. Enhance notifications table with shop_id, product_id, notification_type, event_id, and indexes
ALTER TABLE notifications
    ADD COLUMN IF NOT EXISTS shop_id BIGINT,
    ADD COLUMN IF NOT EXISTS product_id BIGINT,
    ADD COLUMN IF NOT EXISTS notification_type VARCHAR(64),
    ADD COLUMN IF NOT EXISTS event_id VARCHAR(191);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_notifications_shop') THEN
        ALTER TABLE notifications
            ADD CONSTRAINT fk_notifications_shop FOREIGN KEY (shop_id) REFERENCES shops (id) ON DELETE SET NULL;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_notifications_product') THEN
        ALTER TABLE notifications
            ADD CONSTRAINT fk_notifications_product FOREIGN KEY (product_id) REFERENCES products (id) ON DELETE SET NULL;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uq_notifications_event_id') THEN
        ALTER TABLE notifications
            ADD CONSTRAINT uq_notifications_event_id UNIQUE (event_id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_notifications_user_created ON notifications (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_notifications_user_read ON notifications (user_id, is_read);
