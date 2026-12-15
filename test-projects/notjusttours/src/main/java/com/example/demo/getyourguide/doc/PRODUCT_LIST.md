# Saved products and the creation route

Implemented 2026-09-09.

## Admin stories

As an admin, I want GetYourGuide in the navigation to show my previously created local products, so I can see what already exists before creating another product.

- `/admin/getyourguide` lists saved products from every environment by default.
- Filter by Sandbox, Certification or Production. Changing the filter returns to page one.
- Show translated title (English with available-translation fallback), local status, environment, option count, creation date and remote activity reference when linked.
- Empty-title drafts remain visible as “Untitled draft”. Products with no options remain visible.
- Sort newest first, with stable identity ordering for equal creation times. Paginate in groups of 20.
- Provide loading, empty and error/retry states.
- “Create product” opens `/admin/getyourguide/create`.

As an admin, I want product creation on its own page and a link back to saved products, so I can distinguish creation from browsing.

- The existing three creation methods and all grouping rules remain available on the create route.
- After saving, “View products” returns to the list. Creation invalidates the list query cache.
- No draft is created by visiting either page.

## Read API

`GET /api/admin/getyourguide/products?environment=SANDBOX&page=0&size=20`

All parameters are optional. Omitting environment includes all three environments. Page is zero-based and nonnegative; size must be 1–100 and defaults to 20.

Response: `{ items, total, page, size }`. Each item contains `id`, `environment`, `state`, `title` using the existing Translated representation, `optionCount`, nullable `createdAt`, and nullable `remoteActivityId`.

The endpoint requires authenticated ADMIN and returns `Cache-Control: no-store`. Invalid query input returns HTTP 400. It projects the GYG owner snapshots using the module's own query interface and JDBC adapter. It does not modify source modules or load full aggregates for display.

## Scope

This is the first GYG read endpoint; it supersedes the earlier deferral of all read endpoints for this listing only. Existing product POST creation remains unchanged. Product details are now implemented; see [details and next use cases](PRODUCT_DETAILS_AND_NEXT_USE_CASES.md). Editing and remote publication remain future work.

No database migration is required. Rows come from `gyg_domain_products`, the current domain repository, rather than the retired certification schema.

