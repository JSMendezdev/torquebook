package com.torquebook.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

/** One company using TorqueBook. The MVP has exactly one; every other table points back here. */
@Entity
public class Business {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    protected Business() {} // JPA needs a no-argument constructor

    public Business(String name) {
        this.name = name;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
}
