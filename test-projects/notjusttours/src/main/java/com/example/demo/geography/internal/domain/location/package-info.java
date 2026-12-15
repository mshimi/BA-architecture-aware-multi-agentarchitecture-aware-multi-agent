/**
 * Null-marked (JSpecify pilot, book audit Tier 3 item 5): every unannotated type in this package is
 * non-null by contract; the exceptions carry an explicit {@code @Nullable}. Entity fields are read through
 * that lens as the state <em>after construction</em> — the protected no-arg constructor Hibernate uses is
 * framework plumbing, not part of the contract.
 */
@NullMarked
package com.example.demo.geography.internal.domain.location;

import org.jspecify.annotations.NullMarked;
