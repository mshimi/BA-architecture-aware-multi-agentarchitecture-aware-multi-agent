package com.example.demo.getyourguide.internal.audit;

/** Publisher boundary; delivery to the database uses authenticated Pub/Sub push requests. */
interface GygAuditQueue extends GygRequestAuditEvent.Delivery {}
