-- Support batched cleanup checks for ticket creators and message authors.
create index ix_support_tickets_cleanup_creator on support_tickets (created_by);
create index ix_support_messages_cleanup_author on support_ticket_messages (author_user_id);
