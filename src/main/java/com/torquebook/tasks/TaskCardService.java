package com.torquebook.tasks;

import com.torquebook.domain.AuditAction;
import com.torquebook.audit.AuditLog;
import com.torquebook.domain.AppUser;
import com.torquebook.domain.Option;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.Frequency;
import com.torquebook.domain.TaskCardRepository;
import com.torquebook.domain.TaskCardRevision;
import com.torquebook.domain.TaskCardRevisionRepository;
import com.torquebook.domain.TaskCardStep;
import com.torquebook.org.ConstraintErrors;
import com.torquebook.org.DuplicateNameException;
import com.torquebook.org.InvalidNameException;
import com.torquebook.org.NameRules;
import com.torquebook.org.Paging;
import com.torquebook.org.SearchText;
import com.torquebook.security.Permission;
import com.torquebook.security.RolePermissions;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Task cards. Reading: every user may read the cards of their OWN business; that is the only
 * scope, and it grants nothing else (equipment and tasks keep their own checks).
 * Creating, revising, retiring: only a role with MANAGE_TASK_CARDS (the Administrator),
 * checked here from the caller's stored role.
 */
@Service
public class TaskCardService {

    public static final int LONG_TEXT = 1000;
    public static final int STEP_LENGTH = 500;
    public static final int MAX_MINUTES = 1440; // one day
    public static final int MAX_STEPS = 50;

    private static final Sort BY_CODE = Sort.by("codeKey", "id");

    private final TaskCardRepository cards;
    private final TaskCardRevisionRepository revisions;
    private final Clock clock;
    private final AuditLog audit;

    public TaskCardService(TaskCardRepository cards, TaskCardRevisionRepository revisions, Clock clock,
                           AuditLog audit) {
        this.audit = audit;
        this.cards = cards;
        this.revisions = revisions;
        this.clock = clock;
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
        requireManage(caller);
        String code = NameRules.normalize(in.cardCode(), "Card code");
        Content c = clean(in);
        if (cards.existsByBusinessAndCodeKey(caller.getBusiness(), NameRules.key(code))) {
            throw duplicate(code);
        }
        TaskCard card = new TaskCard(caller.getBusiness(), code, c.title(), c.appliesTo(), c.frequency(),
                c.minutes(), c.tools(), c.materials(), c.safety());
        c.steps().forEach(card::addStep);
        TaskCard saved;
        try {
            saved = cards.saveAndFlush(card);
        } catch (DataIntegrityViolationException e) {
            if (ConstraintErrors.violates(e, TaskCard.UK_CODE)) throw duplicate(code);
            throw e;
        }
        audit.record(caller, AuditAction.TASK_CARD_CREATED, "Task card " + code + " \"" + c.title() + "\".");
        return saved;
    }

    // ---------------- revising and retiring (Step 12) ----------------

    /**
     * Replaces a card's content with a new revision. The card code in the input is ignored:
     * a code never changes. In one transaction the current content is first copied to a
     * TaskCardRevision row and then replaced, and the revision number goes up by one.
     * Saving a form in which nothing was changed is refused, so every revision number means
     * a real change. Open tasks simply show the new revision; records already written keep
     * the revision they were done under.
     */
    @Transactional
    public TaskCard revise(AppUser caller, Long id, TaskCardInput in) {
        requireManage(caller);
        TaskCard card = requireFor(caller, id);
        Content c = clean(in);
        if (c.sameAs(card)) {
            throw new InvalidNameException("Nothing was changed, so no new revision was made.");
        }
        try {
            revisions.saveAndFlush(new TaskCardRevision(card, caller, clock.instant()));
            card.revise(c.title(), c.appliesTo(), c.frequency(), c.minutes(), c.tools(), c.materials(),
                    c.safety(), c.steps());
            TaskCard saved = cards.saveAndFlush(card);
            audit.record(caller, AuditAction.TASK_CARD_REVISED, "Task card " + saved.getCardCode()
                    + " is now revision " + saved.getRevision() + ".");
            return saved;
        } catch (OptimisticLockingFailureException e) {
            throw changedMeanwhile();
        } catch (DataIntegrityViolationException e) {
            // Two revisions racing: both tried to archive the same revision number.
            if (ConstraintErrors.violates(e, TaskCardRevision.UK_REVISION)) throw changedMeanwhile();
            throw e;
        }
    }

    /** Stops a card from being scheduled. Nothing is deleted; open tasks and history stay. */
    @Transactional
    public TaskCard retire(AppUser caller, Long id) {
        requireManage(caller);
        TaskCard card = requireFor(caller, id);
        card.retire();
        audit.record(caller, AuditAction.TASK_CARD_RETIRED, "Task card " + card.getCardCode() + ".");
        return cards.saveAndFlush(card);
    }

    @Transactional
    public TaskCard reactivate(AppUser caller, Long id) {
        requireManage(caller);
        TaskCard card = requireFor(caller, id);
        card.reactivate();
        audit.record(caller, AuditAction.TASK_CARD_REACTIVATED, "Task card " + card.getCardCode() + ".");
        return cards.saveAndFlush(card);
    }

    public boolean mayManage(AppUser user) {
        return RolePermissions.has(user.getRole(), Permission.MANAGE_TASK_CARDS);
    }

    // ---------------- earlier revisions (Step 12) ----------------

    /** The earlier revisions of a card of the user's business, newest first, capped. */
    @Transactional(readOnly = true)
    public List<TaskCardRevision> earlierRevisions(AppUser user, Long cardId) {
        TaskCard card = requireFor(user, cardId);
        return revisions.findByTaskCardAndBusiness(card, user.getBusiness(),
                PageRequest.of(0, Paging.DROPDOWN_LIMIT, Sort.by(Sort.Direction.DESC, "revision"))).getContent();
    }

    /**
     * One earlier revision. Unknown card, another business's card, or a revision number that
     * was never superseded (including the current one): all 404.
     */
    @Transactional(readOnly = true)
    public TaskCardRevision requireRevision(AppUser user, Long cardId, int revision) {
        TaskCard card = requireFor(user, cardId);
        return revisions.findByTaskCardAndBusinessAndRevision(card, user.getBusiness(), revision)
                .orElseThrow(TaskCardNotFoundException::new);
    }

    // ---------------- rules shared by create and revise ----------------

    /** A card's content after every rule has been applied. */
    private record Content(String title, String appliesTo, Frequency frequency, int minutes,
                           String tools, String materials, String safety, List<String> steps) {

        boolean sameAs(TaskCard card) {
            return title.equals(card.getTitle()) && Objects.equals(appliesTo, card.getAppliesTo())
                    && frequency == card.getFrequency() && minutes == card.getEstimatedMinutes()
                    && Objects.equals(tools, card.getTools()) && Objects.equals(materials, card.getMaterials())
                    && Objects.equals(safety, card.getSafety())
                    && steps.equals(card.getSteps().stream().map(TaskCardStep::getInstruction).toList());
        }
    }

    private static Content clean(TaskCardInput in) {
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
        return new Content(title, appliesTo, in.frequency(), in.estimatedMinutes(), tools, materials, safety,
                cleanSteps(in.steps()));
    }

    private static InvalidNameException changedMeanwhile() {
        return new InvalidNameException("This card was changed by someone else just now. Open it again.");
    }

    private static void requireManage(AppUser caller) {
        if (!RolePermissions.has(caller.getRole(), Permission.MANAGE_TASK_CARDS)) {
            throw new AccessDeniedException("Role " + caller.getRole() + " may not manage task cards.");
        }
    }

    /** Blank lines are dropped, each step is trimmed, and there must be at least one. */
    private static List<String> cleanSteps(List<String> raw) {
        List<String> steps = new ArrayList<>();
        if (raw != null) {
            for (String line : raw) {
                // A step is one line. Any line break or other control character inside it becomes a
                // space, so the "one step per line" copy in TaskCardRevision can always be split again.
                String oneLine = line == null ? null : line.replaceAll("[\\p{Cntrl}\u0085\u2028\u2029]", " ");
                String step = NameRules.normalizeOptional(oneLine, "Step " + (steps.size() + 1), STEP_LENGTH);
                if (step != null) steps.add(step);
            }
        }
        if (steps.isEmpty()) {
            throw new InvalidNameException("A task card needs at least one step.");
        }
        if (steps.size() > MAX_STEPS) {
            throw new InvalidNameException("A task card can have at most " + MAX_STEPS + " steps.");
        }
        return steps;
    }

    private static DuplicateNameException duplicate(String code) {
        return new DuplicateNameException("Card code \"" + code + "\" is already in use.");
    }
}
