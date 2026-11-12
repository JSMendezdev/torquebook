package com.torquebook.domain;

/** One choice in a dropdown: just the id and the name, not the whole record. */
public record Option(Long id, String name) {
}
