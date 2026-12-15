-- ON-REQUEST §6.5: the once-per-request reminder marker. Stamped in the same transaction that raises
-- ConfirmationDeadlineApproaching, so the cron can re-scan every tick and never remind twice. Nullable —
-- null means "not reminded yet" (all existing rows), and answered/expired requests simply never match.
alter table orders add column deadline_reminder_sent_at timestamp(6) with time zone;
