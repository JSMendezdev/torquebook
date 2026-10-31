package com.torquebook.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkCenterRepository extends JpaRepository<WorkCenter, Long> {
    boolean existsByBusinessAndNameKey(Business business, String nameKey);
    List<WorkCenter> findByBusinessOrderByName(Business business);
}
