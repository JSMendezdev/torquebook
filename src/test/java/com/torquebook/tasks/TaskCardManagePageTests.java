package com.torquebook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.Frequency;
import com.torquebook.domain.MaintenanceRecord;
import com.torquebook.domain.MaintenanceTask;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.TaskCardStep;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Step 12: the task card create, revise, retire and earlier-revision pages. Rolled back after each test. */
class TaskCardManagePageTests extends TaskTestBase {

    @Autowired UserDetailsService accounts;
    @Autowired CompletionService completion;

    private MockHttpServletRequestBuilder cardForm(String url, String code, String title, String steps) {
        return post(url).with(csrf()).param("cardCode", code).param("title", title).param("appliesTo", "Model Q")
                .param("frequency", "WEEKLY").param("estimatedMinutes", "20").param("tools", "rag")
                .param("materials", "").param("safety", "Mind your fingers.").param("stepsText", steps);
    }

    private TaskCard cardByCode(String key) {
        em.flush();
        em.clear();
        return cards.findByBusinessAndCodeKey(demo, key).orElseThrow();
    }

    // ================= create =================

    @Test
    @WithUserDetails("demo.admin")
    void adminCreatesACardFromTheFormWithOneStepPerLine() throws Exception {
        mvc.perform(get("/task-cards")).andExpect(content().string(containsString("href=\"/task-cards/new\"")));
        mvc.perform(get("/task-cards/new")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Every 6 months")))
                .andExpect(content().string(containsString("one step per line")));
        mvc.perform(cardForm("/task-cards", "  TC-100 ", "  Brake Lathe Check ", "Switch off.\r\n\r\n  Clean the bed.  \r\nSign off.\r\n"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("message", "Task card \"TC-100\" created."));
        TaskCard c = cardByCode("tc-100");
        TaskCard withSteps = cardService.requireFor(admin, c.getId());
        assertThat(withSteps.getTitle()).isEqualTo("Brake Lathe Check");
        assertThat(withSteps.getFrequency()).isEqualTo(Frequency.WEEKLY);
        assertThat(withSteps.getRevision()).isEqualTo(1);
        assertThat(withSteps.getSteps()).extracting(TaskCardStep::getInstruction)
                .containsExactly("Switch off.", "Clean the bed.", "Sign off.");
        mvc.perform(get("/task-cards/" + c.getId())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Brake Lathe Check")))
                .andExpect(content().string(containsString("id=\"edit-link\"")))
                .andExpect(content().string(containsString("id=\"retire-form\"")));
    }

    @Test
    @WithUserDetails("demo.admin")
    void aRefusedCardFormComesBackWithEverythingThatWasTyped() throws Exception {
        long before = cards.count();
        mvc.perform(cardForm("/task-cards", "tc-001", "Typed Title Kept", "Typed step kept.")).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"error\"")))
                .andExpect(content().string(containsString("already in use")))
                .andExpect(content().string(containsString("Typed Title Kept")))
                .andExpect(content().string(containsString("Typed step kept.")));
        mvc.perform(cardForm("/task-cards", "", "T", "S.")).andExpect(content().string(containsString("Card code is required.")));
        mvc.perform(cardForm("/task-cards", "   ", "T", "S.")).andExpect(content().string(containsString("Card code is required.")));
        mvc.perform(cardForm("/task-cards", "x".repeat(101), "T", "S."))
                .andExpect(content().string(containsString("Card code must be 100 characters or fewer.")));
        mvc.perform(cardForm("/task-cards", "NEW-1", "", "S.")).andExpect(content().string(containsString("Title is required.")));
        mvc.perform(cardForm("/task-cards", "NEW-1", "x".repeat(101), "S."))
                .andExpect(content().string(containsString("Title must be 100 characters or fewer.")));
        mvc.perform(cardForm("/task-cards", "NEW-1", "T", "  \r\n ")).andExpect(content().string(containsString("at least one step")));
        mvc.perform(post("/task-cards").with(csrf()).param("cardCode", "NEW-1").param("title", "T")
                        .param("frequency", "HOURLY").param("estimatedMinutes", "20").param("stepsText", "S."))
                .andExpect(content().string(containsString("Choose a frequency from the list.")));
        mvc.perform(post("/task-cards").with(csrf()).param("cardCode", "NEW-1").param("title", "T")
                        .param("frequency", "WEEKLY").param("estimatedMinutes", "soon").param("stepsText", "S."))
                .andExpect(content().string(containsString("Estimated time must be a whole number of minutes.")));
        mvc.perform(post("/task-cards").with(csrf()).param("cardCode", "NEW-1").param("title", "T")
                        .param("frequency", "WEEKLY").param("estimatedMinutes", "0").param("stepsText", "S."))
                .andExpect(content().string(containsString("Estimated time must be between")));
        mvc.perform(post("/task-cards").with(csrf())).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"error\"")));
        assertThat(cards.count()).isEqualTo(before);
    }

    @Test
    @WithUserDetails("demo.admin")
    void cardTextIsEscaped() throws Exception {
        mvc.perform(cardForm("/task-cards", "XSS-1", "<i>Title</i>", "<script>alert(1)</script>"))
                .andExpect(status().is3xxRedirection());
        Long id = cardByCode("xss-1").getId();
        for (String url : new String[] {"/task-cards/" + id, "/task-cards/" + id + "/edit", "/task-cards?q=xss"}) {
            mvc.perform(get(url)).andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("<script>alert(1)</script>"))))
                    .andExpect(content().string(not(containsString("<i>Title</i>"))));
        }
    }

    // ================= revise =================

    @Test
    @WithUserDetails("demo.admin")
    void adminRevisesACardAndTheEarlierRevisionStaysReadable() throws Exception {
        Long id = tc001.getId();
        String oldTitle = tc001.getTitle();
        mvc.perform(get("/task-cards/" + id + "/edit")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Revise task card TC-001")))
                .andExpect(content().string(containsString("Power off and lock out.")))
                .andExpect(content().string(containsString("id=\"revision-note\"")))
                .andExpect(content().string(not(containsString("name=\"cardCode\""))));
        mvc.perform(cardForm("/task-cards/" + id, "CHANGED-CODE", "Compressor Check v2", "New first step.\nNew second step."))
                .andExpect(redirectedUrl("/task-cards/" + id))
                .andExpect(flash().attribute("message", "Saved as revision 2. Earlier revisions stay readable below."));
        TaskCard c = cardByCode("tc-001");                                     // the code did not change
        assertThat(c.getTitle()).isEqualTo("Compressor Check v2");
        assertThat(c.getRevision()).isEqualTo(2);
        assertThat(cards.existsByBusinessAndCodeKey(demo, "changed-code")).isFalse();

        mvc.perform(get("/task-cards/" + id)).andExpect(status().isOk())
                .andExpect(content().string(containsString("New first step.")))
                .andExpect(content().string(containsString("id=\"earlier-revisions\"")))
                .andExpect(content().string(containsString("href=\"/task-cards/" + id + "/revisions/1\"")))
                .andExpect(content().string(containsString("Alex Admin")));
        mvc.perform(get("/task-cards/" + id + "/revisions/1")).andExpect(status().isOk())
                .andExpect(content().string(containsString(oldTitle)))
                .andExpect(content().string(containsString("Power off and lock out.")))
                .andExpect(content().string(containsString("earlier revision")))
                .andExpect(content().string(not(containsString("New first step."))))
                .andExpect(content().string(not(containsString("<form id"))));
        mvc.perform(get("/task-cards/" + id + "/revisions/2")).andExpect(redirectedUrl("/task-cards/" + id));
        mvc.perform(get("/task-cards/" + id + "/revisions/3")).andExpect(status().isNotFound());
        mvc.perform(get("/task-cards/" + id + "/revisions/abc")).andExpect(status().isNotFound());
    }

    @Test
    @WithUserDetails("demo.admin")
    void aRefusedRevisionKeepsTheTypedTextAndMakesNoRevision() throws Exception {
        Long id = tc001.getId();
        mvc.perform(cardForm("/task-cards/" + id, "x", "   ", "Typed step kept.")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Title is required.")))
                .andExpect(content().string(containsString("Typed step kept.")));
        mvc.perform(cardForm("/task-cards/" + id, "x", "T", "")).andExpect(status().isOk())
                .andExpect(content().string(containsString("at least one step")));
        assertThat(cardByCode("tc-001").getRevision()).isEqualTo(1);
    }

    @Test
    void everyRoleCanReadAnEarlierRevisionOfTheirOwnBusiness() throws Exception {
        cardService.revise(admin, tc001.getId(), new TaskCardInput("x", "v2", null, Frequency.WEEKLY, 10, null, null, null,
                java.util.List.of("Step.")));
        em.flush();
        em.clear();
        for (String who : new String[] {"demo.admin", "demo.manager", "demo.supervisor", "demo.tech"}) {
            mvc.perform(get("/task-cards/" + tc001.getId() + "/revisions/1").with(user(accounts.loadUserByUsername(who))))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Power off and lock out.")));
        }
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void aHistoryRecordLinksToTheInstructionsThatWereFollowed() throws Exception {
        MaintenanceTask t = scheduled(compressor, tc001, 1);
        MaintenanceRecord r = completion.complete(supervisor, t.getId(), null);
        String link = "href=\"/task-cards/" + tc001.getId() + "/revisions/1\"";
        mvc.perform(get("/history/" + r.getId())).andExpect(status().isOk()).andExpect(content().string(containsString(link)));
        // Before any revision the link leads to the card itself; afterwards to the archived text.
        mvc.perform(get("/task-cards/" + tc001.getId() + "/revisions/1")).andExpect(redirectedUrl("/task-cards/" + tc001.getId()));
        cardService.revise(admin, tc001.getId(), new TaskCardInput("x", "v2", null, Frequency.WEEKLY, 10, null, null, null,
                java.util.List.of("Changed step.")));
        em.flush();
        em.clear();
        mvc.perform(get("/history/" + r.getId())).andExpect(content().string(containsString(link)));
        mvc.perform(get("/task-cards/" + tc001.getId() + "/revisions/1")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Power off and lock out.")));
    }

    // ================= retire and reactivate =================

    @Test
    @WithUserDetails("demo.admin")
    void adminRetiresAndReactivatesACard() throws Exception {
        Long id = tc002.getId();
        mvc.perform(post("/task-cards/" + id + "/retire").with(csrf())).andExpect(redirectedUrl("/task-cards/" + id))
                .andExpect(flash().attributeExists("message"));
        assertThat(cardByCode("tc-002").isActive()).isFalse();
        mvc.perform(get("/task-cards/" + id)).andExpect(content().string(containsString("id=\"retired-note\"")))
                .andExpect(content().string(containsString("id=\"reactivate-form\"")))
                .andExpect(content().string(not(containsString("id=\"retire-form\""))));
        mvc.perform(get("/task-cards")).andExpect(content().string(containsString("Retired")));
        // The scheduling form no longer offers it.
        mvc.perform(get("/tasks/new").param("equipmentId", generator.getId().toString()))
                .andExpect(content().string(not(containsString("TC-002"))))
                .andExpect(content().string(containsString("TC-001")));
        mvc.perform(post("/task-cards/" + id + "/reactivate").with(csrf())).andExpect(redirectedUrl("/task-cards/" + id));
        assertThat(cardByCode("tc-002").isActive()).isTrue();
    }

    // ================= out of reach =================

    @Test
    void everyOtherRoleGets403OnEveryManagingRoute() throws Exception {
        Long id = tc001.getId();
        long before = cards.count();
        for (String who : new String[] {"demo.manager", "demo.supervisor", "demo.tech"}) {
            var session = user(accounts.loadUserByUsername(who));
            mvc.perform(get("/task-cards/new").with(session)).andExpect(status().isForbidden());
            mvc.perform(get("/task-cards/" + id + "/edit").with(session)).andExpect(status().isForbidden());
            mvc.perform(cardForm("/task-cards", "BY-" + who, "No", "S.").with(session)).andExpect(status().isForbidden());
            mvc.perform(cardForm("/task-cards/" + id, "x", "Hacked", "S.").with(session)).andExpect(status().isForbidden());
            mvc.perform(post("/task-cards/" + id + "/retire").with(csrf()).with(session)).andExpect(status().isForbidden());
            mvc.perform(post("/task-cards/" + id + "/reactivate").with(csrf()).with(session)).andExpect(status().isForbidden());
            mvc.perform(get("/task-cards/" + id).with(session)).andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("id=\"edit-link\""))))
                    .andExpect(content().string(not(containsString("id=\"retire-form\""))));
        }
        assertThat(cards.count()).isEqualTo(before);
        TaskCard c = cardByCode("tc-001");
        assertThat(c.getRevision()).isEqualTo(1);
        assertThat(c.isActive()).isTrue();
    }

    @Test
    @WithUserDetails("demo.admin")
    void anotherBusinessesCardIs404OnEveryRoute() throws Exception {
        Long foreign = foreignCard.getId();
        mvc.perform(get("/task-cards/" + foreign + "/edit")).andExpect(status().isNotFound());
        mvc.perform(cardForm("/task-cards/" + foreign, "x", "Hacked", "S.")).andExpect(status().isNotFound());
        mvc.perform(post("/task-cards/" + foreign + "/retire").with(csrf())).andExpect(status().isNotFound());
        mvc.perform(post("/task-cards/" + foreign + "/reactivate").with(csrf())).andExpect(status().isNotFound());
        mvc.perform(get("/task-cards/" + foreign + "/revisions/1")).andExpect(status().isNotFound());
        mvc.perform(get("/task-cards/999999999/edit")).andExpect(status().isNotFound());
        em.flush();
        em.clear();
        TaskCard untouched = cards.findByIdAndBusiness(foreign, otherBusiness).orElseThrow();
        assertThat(untouched.getTitle()).isEqualTo("Foreign Procedure");
        assertThat(untouched.isActive()).isTrue();
    }

    @Test
    void managingNeedsACsrfTokenAndALogin() throws Exception {
        var adminSession = user(accounts.loadUserByUsername("demo.admin"));
        mvc.perform(post("/task-cards").with(adminSession).param("cardCode", "NO-TOKEN").param("title", "T")
                .param("frequency", "WEEKLY").param("estimatedMinutes", "5").param("stepsText", "S."))
                .andExpect(status().isForbidden());
        mvc.perform(post("/task-cards/" + tc001.getId() + "/retire").with(adminSession)).andExpect(status().isForbidden());
        mvc.perform(get("/task-cards/new")).andExpect(redirectedUrl("/login"));
        mvc.perform(cardForm("/task-cards", "ANON-1", "T", "S.")).andExpect(redirectedUrl("/login"));
        assertThat(cards.existsByBusinessAndCodeKey(demo, "no-token")).isFalse();
        assertThat(cards.existsByBusinessAndCodeKey(demo, "anon-1")).isFalse();
        assertThat(cardByCode("tc-001").isActive()).isTrue();
    }
}
