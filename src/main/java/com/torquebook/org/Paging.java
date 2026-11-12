package com.torquebook.org;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** One place for the page size, so the browser can never ask for a bigger page. */
public final class Paging {

    public static final int PAGE_SIZE = 25;
    public static final int DROPDOWN_LIMIT = 200;

    private Paging() {}

    /** Page numbers start at 0; a negative number is treated as the first page. */
    public static Pageable page(int page, Sort sort) {
        return PageRequest.of(Math.max(page, 0), PAGE_SIZE, sort);
    }

    public static Pageable dropdown() {
        return PageRequest.of(0, DROPDOWN_LIMIT);
    }
}
