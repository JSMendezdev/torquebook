package com.torquebook.history;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.Business;
import com.torquebook.domain.Equipment;
import com.torquebook.domain.MaintenanceRecord;
import com.torquebook.domain.MaintenanceRecordRepository;
import com.torquebook.org.OrgScope;
import com.torquebook.org.Paging;
import com.torquebook.org.SearchText;
import com.torquebook.security.Permission;
import com.torquebook.security.RolePermissions;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Step 8: reading maintenance history. This is read-only: there is no method here, or
 * anywhere, that changes or deletes a completion record.
 *
 * Who sees which records (decisions 7.5 and 8.1). Scope uses the work center STORED ON THE
 * RECORD, the place the work was done, not the machine's current work center:
 *   - Administrator: every record of their own business;
 *   - Department Manager: records whose work center is in their department;
 *   - Supervisor: records of their own work center;
 *   - Technician: only records they completed themselves.
 * So after a machine moves, the new work center's Supervisor does not see its old records,
 * but the Administrator and the old department's manager still do.
 */
@Service
public class HistoryService {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "completedAt", "id");
    private static final Instant BEGINNING = Instant.parse("1900-01-01T00:00:00Z");
    private static final Instant NO_END = Instant.parse("9999-12-31T00:00:00Z");

    /** The filter as the page shows it back: search cleaned, dates only if they look like dates. */
    public record Filter(String q, String from, String to) {
    }

    private final MaintenanceRecordRepository records;
    private final OrgScope scope;
    private final Clock clock;

    public HistoryService(MaintenanceRecordRepository records, OrgScope scope, Clock clock) {
        this.records = records;
        this.scope = scope;
        this.clock = clock;
    }

    /**
     * One page of the records this user may see, newest first. "from" and "to" are optional
     * dates (yyyy-MM-dd), both included, read in the installation's one time zone. Search
     * and dates only NARROW the list; the scope is always applied first, in the same query.
     */
    @Transactional(readOnly = true)
    public Page<MaintenanceRecord> listVisibleTo(AppUser user, String search, String fromRaw, String toRaw, int page) {
        return listVisibleTo(user, null, search, fromRaw, toRaw, page);
    }

    /**
     * Step 10: the same list narrowed to one machine. The machine only NARROWS the list: the
     * user's history scope still applies, so a Supervisor does not see records made in another
     * work center before the machine moved, and a Technician sees only their own work.
     * The caller must already have checked that the user may see the machine itself.
     */
    @Transactional(readOnly = true)
    public Page<MaintenanceRecord> listForEquipment(AppUser user, Equipment machine, String search,
                                                    String fromRaw, String toRaw, int page) {
        return listVisibleTo(user, machine.getId(), search, fromRaw, toRaw, page);
    }

    private Page<MaintenanceRecord> listVisibleTo(AppUser user, Long equipmentId, String search,
                                                  String fromRaw, String toRaw, int page) {
        LocalDate from = parseDate(fromRaw, "From");
        LocalDate to = parseDate(toRaw, "To");
        if (from != null && to != null && from.isAfter(to)) {
            throw new HistoryFilterException("The From date must be on or before the To date.");
        }
        ZoneId zone = clock.getZone();
        Instant start = from == null ? BEGINNING : from.atStartOfDay(zone).toInstant();
        Instant before = to == null ? NO_END : to.plusDays(1).atStartOfDay(zone).toInstant(); // "to" is included
        String pattern = SearchText.containsPattern(search);
        Pageable p = Paging.page(page, NEWEST_FIRST);
        Business business = user.getBusiness();
        if (has(user, Permission.VIEW_ORG_WIDE)) {
            return records.historyInBusiness(business, start, before, equipmentId, pattern, p);
        }
        if (has(user, Permission.VIEW_DEPARTMENT)) {
            return user.getDepartment() == null ? Page.empty(p)
                    : records.historyInDepartment(business, user.getDepartment(), start, before, equipmentId, pattern, p);
        }
        if (has(user, Permission.VIEW_WORK_CENTER)) {
            return user.getWorkCenter() == null ? Page.empty(p)
                    : records.historyInWorkCenter(business, user.getWorkCenter(), start, before, equipmentId, pattern, p);
        }
        return records.historyCompletedBy(business, user, start, before, equipmentId, pattern, p);   // Technician
    }

    /**
     * One record, if this user may see it, by exactly the same rules as the list. Unknown id,
     * another business, outside the user's scope, or (for a Technician) completed by someone
     * else: all throw HistoryNotFoundException (404).
     */
    @Transactional(readOnly = true)
    public MaintenanceRecord requireVisibleTo(AppUser user, Long id) {
        if (id == null) {
            throw new HistoryNotFoundException();
        }
        MaintenanceRecord r = records.findByIdAndBusiness(id, user.getBusiness())
                .orElseThrow(HistoryNotFoundException::new);
        if (!canSee(user, r)) {
            throw new HistoryNotFoundException();
        }
        return r;
    }

    /** May this user open this record in the history? Same rules as the list. */
    public boolean canSee(AppUser user, MaintenanceRecord r) {
        if (!user.getBusiness().getId().equals(r.getBusiness().getId())) {
            return false;
        }
        if (seesOnlyOwnWork(user)) {
            return r.getCompletedBy().getId().equals(user.getId());
        }
        // Administrator: business; Department Manager: department; Supervisor: work center.
        return scope.canAccessWorkCenter(user, r.getWorkCenter());
    }

    /** True for a role that sees only the work they completed (today: the Technician). */
    public boolean seesOnlyOwnWork(AppUser user) {
        return !has(user, Permission.VIEW_ORG_WIDE) && !has(user, Permission.VIEW_DEPARTMENT)
                && !has(user, Permission.VIEW_WORK_CENTER);
    }

    /** Blank means "no limit". Anything else must be a real date in a sensible range. */
    static LocalDate parseDate(String raw, String label) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        LocalDate date;
        try {
            date = LocalDate.parse(raw.strip()); // the browser's date box sends yyyy-MM-dd
        } catch (DateTimeParseException e) {
            throw new HistoryFilterException("Enter the " + label + " date as a real date.");
        }
        if (date.getYear() < 2000 || date.getYear() > 2999) {
            throw new HistoryFilterException("The " + label + " date must be between the years 2000 and 2999.");
        }
        return date;
    }

    /** What the filter boxes show back: the cleaned search, and each date only if it looks like one. */
    public static Filter cleanFilter(String q, String from, String to) {
        return new Filter(SearchText.clean(q), cleanDate(from), cleanDate(to));
    }

    private static String cleanDate(String raw) {
        if (raw == null) return "";
        String s = raw.strip();
        return s.matches("\\d{4}-\\d{2}-\\d{2}") ? s : "";
    }

    private static boolean has(AppUser user, Permission permission) {
        return RolePermissions.has(user.getRole(), permission);
    }
}
