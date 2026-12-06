CREATE TABLE reminder_deliveries (
    id TEXT PRIMARY KEY,
    "userId" TEXT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    "localDate" DATE NOT NULL,
    "reminderType" TEXT NOT NULL,
    "inAppNotificationId" TEXT,
    "pushStatus" TEXT NOT NULL DEFAULT 'PENDING',
    "emailStatus" TEXT NOT NULL DEFAULT 'PENDING',
    attempts INTEGER NOT NULL DEFAULT 0,
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updatedAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_reminder_delivery_user_date_type UNIQUE ("userId", "localDate", "reminderType")
);

CREATE INDEX idx_reminder_deliveries_user_date
    ON reminder_deliveries ("userId", "localDate");
