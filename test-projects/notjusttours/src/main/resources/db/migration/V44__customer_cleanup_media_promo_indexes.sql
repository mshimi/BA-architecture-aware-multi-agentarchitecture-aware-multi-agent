-- Support batched account-reference checks.
create index ix_media_staging_cleanup_owner on media_staging (owner_user_id);
create index ix_promo_redemptions_cleanup_customer on promo_code_redemptions (customer_id);
create index ix_promo_codes_cleanup_customers
    on promo_codes using gin (customer_ids jsonb_path_ops);
