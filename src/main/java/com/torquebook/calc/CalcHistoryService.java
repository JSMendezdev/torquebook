package com.torquebook.calc;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.CalcEntry;
import com.torquebook.domain.CalcEntryRepository;
import com.torquebook.org.Paging;
import java.time.Clock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Joins the calculator to its history. The engine (Calculator, CalcMath...) stays plain Java;
 * this is the one class of the package that Spring constructs and that touches the database.
 *
 * Every method takes the stored account of the logged-in person, so the history is always
 * "mine": there is no way to ask for someone else's.
 */
@Service
public class CalcHistoryService {

    private final CalcEntryRepository entries;
    private final Clock clock;

    public CalcHistoryService(CalcEntryRepository entries, Clock clock) {
        this.entries = entries;
        this.clock = clock;
    }

    /**
     * Calculates and, only if that worked, saves the line. A bad expression throws
     * CalcException before save() is reached, so an error can never get into the history.
     */
    @Transactional
    public CalcEntry calculate(AppUser user, String expression, AngleMode mode) {
        String result = CalcFormat.format(Calculator.evaluate(expression, mode));
        return entries.save(new CalcEntry(user, clock.instant(), mode, Calculator.clean(expression), result));
    }

    /**
     * Saves the outcome of a workshop torque calculator. The caller has already calculated it
     * (TorqueCalculators throws on bad input), so only real results arrive here.
     */
    @Transactional
    public CalcEntry saveTorque(AppUser user, TorqueResult result) {
        return entries.save(CalcEntry.torque(user, clock.instant(), result.historyExpression(), result.historyResult()));
    }

    /** One page of this person's history (both kinds of line), newest first. */
    @Transactional(readOnly = true)
    public Page<CalcEntry> history(AppUser user, int page) {
        return entries.findByUserAndBusiness(user, user.getBusiness(),
                Paging.page(page, Sort.by(Sort.Direction.DESC, "createdAt", "id")));
    }

    /** Erases this person's history, and nobody else's. Returns how many lines were erased. */
    @Transactional
    public int clear(AppUser user) {
        return entries.deleteAllOf(user, user.getBusiness());
    }
}
