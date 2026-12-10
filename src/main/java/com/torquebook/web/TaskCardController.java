package com.torquebook.web;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Frequency;
import com.torquebook.domain.TaskCard;
import com.torquebook.org.DuplicateNameException;
import com.torquebook.org.InvalidNameException;
import com.torquebook.org.SearchText;
import com.torquebook.tasks.TaskCardService;
import java.security.Principal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Task card pages. Reading: every logged-in user may read the cards of their own business;
 * TaskCardService limits every query to that business, and reading a card grants no access
 * to equipment or tasks. Creating, revising, retiring (Step 12): Administrator only, checked
 * on the method and again inside TaskCardService.
 */
@Controller
public class TaskCardController {

    private static final String MANAGE = "hasAuthority('MANAGE_TASK_CARDS')";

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
        model.addAttribute("canManage", cards.mayManage(me));
        return "task-card-list";
    }

    // Digits only, so "/task-cards/abc" is an ordinary 404, never a 500.
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/task-cards/{id:[0-9]{1,18}}")
    String detail(@PathVariable Long id, Principal principal, Model model) {
        AppUser me = currentUser.require(principal);
        model.addAttribute("card", cards.requireFor(me, id)); // 404 if not ours
        model.addAttribute("earlier", cards.earlierRevisions(me, id));
        model.addAttribute("canManage", cards.mayManage(me));
        return "task-card-detail";
    }

    /** An earlier revision, read-only. The current revision's number redirects to the card itself. */
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/task-cards/{id:[0-9]{1,18}}/revisions/{revision:[0-9]{1,9}}")
    String revision(@PathVariable Long id, @PathVariable int revision, Principal principal, Model model) {
        AppUser me = currentUser.require(principal);
        TaskCard card = cards.requireFor(me, id); // 404 if not ours
        if (revision == card.getRevision()) {
            return "redirect:/task-cards/" + id;
        }
        model.addAttribute("card", card);
        model.addAttribute("old", cards.requireRevision(me, id, revision)); // 404 if there is no such revision
        return "task-card-revision";
    }

    // ---- create ----

    @PreAuthorize(MANAGE)
    @GetMapping("/task-cards/new")
    String newForm(Model model) {
        return form(model, TaskCardForm.blank(), null, null);
    }

    @PreAuthorize(MANAGE)
    @PostMapping("/task-cards")
    String create(@RequestParam(defaultValue = "") String cardCode,
                  @RequestParam(defaultValue = "") String title,
                  @RequestParam(defaultValue = "") String appliesTo,
                  @RequestParam(defaultValue = "") String frequency,
                  @RequestParam(defaultValue = "") String estimatedMinutes,
                  @RequestParam(defaultValue = "") String tools,
                  @RequestParam(defaultValue = "") String materials,
                  @RequestParam(defaultValue = "") String safety,
                  @RequestParam(defaultValue = "") String stepsText,
                  Principal principal, Model model, RedirectAttributes flash) {
        TaskCardForm typed = new TaskCardForm(cardCode, title, appliesTo, frequency, estimatedMinutes,
                tools, materials, safety, stepsText);
        try {
            TaskCard created = cards.create(currentUser.require(principal), typed.toInput());
            flash.addFlashAttribute("message", "Task card \"" + created.getCardCode() + "\" created.");
            return "redirect:/task-cards/" + created.getId();
        } catch (InvalidNameException | DuplicateNameException e) {
            return form(model, typed, null, e.getMessage()); // show the form again, input kept
        }
    }

    // ---- revise ----

    @PreAuthorize(MANAGE)
    @GetMapping("/task-cards/{id:[0-9]{1,18}}/edit")
    String editForm(@PathVariable Long id, Principal principal, Model model) {
        TaskCard card = cards.requireFor(currentUser.require(principal), id); // 404 if not ours
        return form(model, TaskCardForm.of(card), card, null);
    }

    @PreAuthorize(MANAGE)
    @PostMapping("/task-cards/{id:[0-9]{1,18}}")
    String revise(@PathVariable Long id,
                  @RequestParam(defaultValue = "") String title,
                  @RequestParam(defaultValue = "") String appliesTo,
                  @RequestParam(defaultValue = "") String frequency,
                  @RequestParam(defaultValue = "") String estimatedMinutes,
                  @RequestParam(defaultValue = "") String tools,
                  @RequestParam(defaultValue = "") String materials,
                  @RequestParam(defaultValue = "") String safety,
                  @RequestParam(defaultValue = "") String stepsText,
                  Principal principal, Model model, RedirectAttributes flash) {
        AppUser me = currentUser.require(principal);
        TaskCard card = cards.requireFor(me, id); // 404 if not ours
        TaskCardForm typed = new TaskCardForm(card.getCardCode(), title, appliesTo, frequency, estimatedMinutes,
                tools, materials, safety, stepsText);
        try {
            TaskCard saved = cards.revise(me, id, typed.toInput());
            flash.addFlashAttribute("message", "Saved as revision " + saved.getRevision() + "."
                    + " Earlier revisions stay readable below.");
            return "redirect:/task-cards/" + id;
        } catch (InvalidNameException e) {
            return form(model, typed, card, e.getMessage());
        }
    }

    // ---- retire and reactivate ----

    @PreAuthorize(MANAGE)
    @PostMapping("/task-cards/{id:[0-9]{1,18}}/retire")
    String retire(@PathVariable Long id, Principal principal, RedirectAttributes flash) {
        TaskCard card = cards.retire(currentUser.require(principal), id); // 404 if not ours
        flash.addFlashAttribute("message", "Task card \"" + card.getCardCode() + "\" retired."
                + " It can no longer be scheduled; open tasks and history are unchanged.");
        return "redirect:/task-cards/" + id;
    }

    @PreAuthorize(MANAGE)
    @PostMapping("/task-cards/{id:[0-9]{1,18}}/reactivate")
    String reactivate(@PathVariable Long id, Principal principal, RedirectAttributes flash) {
        TaskCard card = cards.reactivate(currentUser.require(principal), id); // 404 if not ours
        flash.addFlashAttribute("message", "Task card \"" + card.getCardCode() + "\" is active again.");
        return "redirect:/task-cards/" + id;
    }

    /** Fills the shared form page. card is null when creating a new card. */
    private String form(Model model, TaskCardForm form, TaskCard card, String error) {
        model.addAttribute("form", form);
        model.addAttribute("card", card);
        model.addAttribute("frequencies", Frequency.values());
        model.addAttribute("maxSteps", TaskCardService.MAX_STEPS);
        if (error != null) {
            model.addAttribute("error", error);
        }
        return "task-card-form";
    }
}
