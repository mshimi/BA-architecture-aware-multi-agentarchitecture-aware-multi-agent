package com.example.demo.content.internal.infrastructure;

import com.example.demo.content.internal.domain.PageLocaleReadiness;
import org.springframework.data.jpa.repository.JpaRepository;

interface PageLocaleReadinessJpaRepository extends JpaRepository<PageLocaleReadiness, String> {
}
