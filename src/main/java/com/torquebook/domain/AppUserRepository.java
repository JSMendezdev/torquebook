package com.torquebook.domain;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring writes the implementation of this interface for us from the method names. */
public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByUsername(String username);
    java.util.List<AppUser> findByBusinessOrderByUsername(Business business);
}
