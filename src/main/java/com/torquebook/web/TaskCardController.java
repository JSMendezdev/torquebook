package com.torquebook.web;

import com.torquebook.domain.AppUser;
import com.torquebook.org.SearchText;
import com.torquebook.tasks.TaskCardService;
import java.security.Principal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Read-only task card pages. Every logged-in user may read the cards of their own business;
 * TaskCardService limits every query to that business. Reading a card grants no access to
 * equipment or tasks, which keep their own checks. There are no create or edit pages in the MVP.
 */
@Controller
public class TaskCardController {

    private final TaskCardService cards;
    private final CurrentUser currentUser;

    public TaskCardController(TaskCardService cards, CurrentUser currentUser) {
        this.cards = cards;
        this.currentUser = currentUser;
    }

    @PreAuthorize("isAuthenticated()")
    @GetMapping("/task-cards")
    String list(@RequestParam(defaultValue = "") String q,
                @RequestParam(defaultValue = "0") int page,
                Principal principal, Model model) {
        AppUser me = currentUser.require(principal);
        model.addAttribute("page", cards.listFor(me, q, page));
        model.addAttribute("q", SearchText.clean(q));
        return "task-card-list";
    }

    // Digits only, so "/task-cards/abc" is an ordinary 404, never a 500.
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/task-cards/{id:[0-9]{1,18}}")
    String detail(@PathVariable Long id, Principal principal, Model model) {
        model.addAttribute("card", cards.requireFor(currentUser.require(principal), id)); // 404 if not ours
        return "task-card-detail";
    }
}
