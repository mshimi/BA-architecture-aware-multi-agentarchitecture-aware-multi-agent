-- Support account-history checks without scanning every order.
create index ix_orders_cleanup_owner on orders (owner_id);
