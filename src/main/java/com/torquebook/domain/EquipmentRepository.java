package com.torquebook.domain;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Deliberately has no "find everything for a business" method: lists are added in Part B as
 * paginated, scoped queries so no request loads the whole table.
 */
public interface EquipmentRepository extends JpaRepository<Equipment, Long> {
    boolean existsByBusinessAndNameKey(Business business, String nameKey);
    boolean existsByBusinessAndCodeKey(Business business, String codeKey);
    Optional<Equipment> findByBusinessAndCodeKey(Business business, String codeKey);
}
