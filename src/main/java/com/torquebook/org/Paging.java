package com.torquebook.org;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** One place for the page size, so the browser can never ask for a bigger page. */
public final class Paging {

    public static final int PAGE_SIZE = 25;
    public static final int DROPDOWN_LIMIT = 200;

    private Paging() {}

    /**
     * The highest page number accepted. Without a cap, a page number in the hundreds of millions
     * made "page x size" overflow an int and the request ended in a server error (security
     * review 2, S3). A million pages of 25 is far more rows than any list here will hold.
     */
    public static final int MAX_PAGE = 1_000_000;

    /** Page numbers start at 0; a negative number is the first page, a huge one is capped. */
    public static Pageable page(int page, Sort sort) {
        return PageRequest.of(Math.min(Math.max(page, 0), MAX_PAGE), PAGE_SIZE, sort);
    }

    public static Pageable dropdown() {
        return PageRequest.of(0, DROPDOWN_LIMIT);
    }
}
