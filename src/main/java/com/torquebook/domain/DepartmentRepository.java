package com.torquebook.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DepartmentRepository extends JpaRepository<Department, Long> {
    boolean existsByBusinessAndNameKey(Business business, String nameKey);
    List<Department> findByBusinessOrderByName(Business business);
}
