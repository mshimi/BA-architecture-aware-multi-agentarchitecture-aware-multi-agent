/**
 * The office's HTTP surface — {@code /api/admin/fulfilment/**}. Business-shaped endpoints: one POST
 * carries one decision (a cancellation with its mode, money, supplier side and words in one body),
 * composed by the admin use cases; reads come from {@code ..queries.admin}. Controllers translate HTTP
 * and nothing else — no repository, no mapping, no rules.
 */
package com.example.demo.fulfilment.internal.web.admin;
