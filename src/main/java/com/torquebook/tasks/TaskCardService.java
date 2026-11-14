package com.torquebook.tasks;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Option;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.TaskCardRepository;
import com.torquebook.org.ConstraintErrors;
import com.torquebook.org.DuplicateNameException;
import com.torquebook.org.InvalidNameException;
import com.torquebook.org.NameRules;
import com.torquebook.org.Paging;
import com.torquebook.org.SearchText;
import com.torquebook.security.Permission;
import com.torquebook.security.RolePermissions;
import java.util.ArrayList;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Task cards. Reading: every user may read the cards of their OWN business; that is the only
 * scope, and it grants nothing else (equipment and tasks keep their own checks).
 * Creating: only a role with MANAGE_TASK_CARDS (the Administrator). In the MVP there are no
 * create or edit pages, so the only caller of create() is the demo seeder.
 */
@Service
public class TaskCardService {

    public static final int LONG_TEXT = 1000;
    public static final int STEP_LENGTH = 500;
    public static final int MAX_MINUTES = 1440; // one day

    private static final Sort BY_CODE = Sort.by("codeKey", "id");

    private final TaskCardRepository cards;

    public TaskCardService(TaskCardRepository cards) {
        this.cards = cards;
    }

    @Transactional(readOnly = true)
    public Page<TaskCard> listFor(AppUser user, String search, int page) {
        return cards.searchInBusiness(user.getBusiness(), SearchText.containsPattern(search),
                Paging.page(page, BY_CODE));
    }

    /** One card with its steps; unknown ids and other businesses' cards are both "not found". */
    @Transactional(readOnly = true)
    public TaskCard requireFor(AppUser user, Long id) {
        if (id == null) throw new TaskCardNotFoundException();
        return cards.findWithSteps(id, user.getBusiness()).orElseThrow(TaskCardNotFoundException::new);
    }

    /** Card choices for the scheduling form: ACTIVE cards of the user's business, capped. */
    @Transactional(readOnly = true)
    public List<Option> activeOptionsFor(AppUser user) {
        return cards.activeOptions(user.getBusiness(), Paging.dropdown());
    }

    @Transactional
    public TaskCard create(AppUser caller, TaskCardInput in) {
        if (!RolePermissions.has(caller.getRole(), Permission.MANAGE_TASK_CARDS)) {
            throw new AccessDeniedException("Role " + caller.getRole() + " may not manage task cards.");
        }
        String code = NameRules.normalize(in.cardCode(), "Card code");
        String title = NameRules.normalize(in.title(), "Title");
        String appliesTo = NameRules.normalizeOptional(in.appliesTo(), "Applies to");
        if (in.frequency() == null) {
            throw new InvalidNameException("Frequency is required.");
        }
        if (in.estimatedMinutes() < 1 || in.estimatedMinutes() > MAX_MINUTES) {
            throw new InvalidNameException("Estimated time must be between 1 and " + MAX_MINUTES + " minutes.");
        }
        String tools = NameRules.normalizeOptional(in.tools(), "Tools", LONG_TEXT);
        String materials = NameRules.normalizeOptional(in.materials(), "Materials", LONG_TEXT);
        String safety = NameRules.normalizeOptional(in.safety(), "Safety", LONG_TEXT);
        List<String> steps = cleanSteps(in.steps());

        if (cards.existsByBusinessAndCodeKey(caller.getBusiness(), NameRules.key(code))) {
            throw duplicate(code);
        }
        TaskCard card = new TaskCard(caller.getBusiness(), code, title, appliesTo, in.frequency(),
                in.estimatedMinutes(), tools, materials, safety);
        steps.forEach(card::addStep);
        try {
            return cards.saveAndFlush(card);
        } catch (DataIntegrityViolationException e) {
            if (ConstraintErrors.violates(e, TaskCard.UK_CODE)) throw duplicate(code);
            throw e;
        }
    }

    /** Blank lines are dropped, each step is trimmed, and there must be at least one. */
    private static List<String> cleanSteps(List<String> raw) {
        List<String> steps = new ArrayList<>();
        if (raw != null) {
            for (String line : raw) {
                String step = NameRules.normalizeOptional(line, "Step " + (steps.size() + 1), STEP_LENGTH);
                if (step != null) steps.add(step);
            }
        }
        if (steps.isEmpty()) {
            throw new InvalidNameException("A task card needs at least one step.");
        }
        return steps;
    }

    private static DuplicateNameException duplicate(String code) {
        return new DuplicateNameException("Card code \"" + code + "\" is already in use.");
    }
}
