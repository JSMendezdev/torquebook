package com.torquebook.tasks;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.domain.AppUser;
import com.torquebook.domain.AppUserRepository;
import com.torquebook.domain.Business;
import com.torquebook.domain.BusinessRepository;
import com.torquebook.domain.EquipmentRepository;
import com.torquebook.domain.Frequency;
import com.torquebook.domain.Role;
import com.torquebook.domain.TaskCard;
import com.torquebook.domain.TaskCardRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Part 5B: the read-only task card pages, for all four roles. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TaskCardPageTests {

    @Autowired MockMvc mvc;
    @Autowired TaskCardService service;
    @Autowired TaskCardRepository cards;
    @Autowired AppUserRepository users;
    @Autowired BusinessRepository businesses;
    @Autowired EquipmentRepository equipment;

    AppUser admin;
    TaskCard tc001, foreignCard;

    @BeforeEach
    void setUp() {
        admin = users.findByUsername("demo.admin").orElseThrow();
        tc001 = cards.findByBusinessAndCodeKey(admin.getBusiness(), "tc-001").orElseThrow();
        Business other = businesses.save(new Business("Other Co"));
        AppUser foreignAdmin = users.save(new AppUser(other, "foreign.cards", "h", "Foreign", Role.ADMINISTRATOR));
        foreignCard = service.create(foreignAdmin, new TaskCardInput("FC-1", "Foreign Secret Procedure", null,
                Frequency.WEEKLY, 10, null, null, null, List.of("Foreign step.")));
    }

    private void seesListAndDetail() throws Exception {
        mvc.perform(get("/task-cards")).andExpect(status().isOk())
                .andExpect(content().string(containsString("TC-001")))
                .andExpect(content().string(containsString("TC-004")))
                .andExpect(content().string(containsString("Hydraulic Pump - Weekly Fluid and Leak Check")))
                .andExpect(content().string(containsString("(<span>4</span> total)")))
                .andExpect(content().string(containsString("href=\"/task-cards/" + tc001.getId() + "\"")))
                .andExpect(content().string(not(containsString("Foreign"))));
        mvc.perform(get("/task-cards/" + tc001.getId())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Air Compressor - Monthly Inspection")))
                .andExpect(content().string(containsString("Power off and lock out.")))
                .andExpect(content().string(containsString("Record readings and sign off.")))
                .andExpect(content().string(containsString("torque wrench, flashlight, tank pressure gauge")))
                .andExpect(content().string(containsString("ISO 46 compressor oil")))
                .andExpect(content().string(containsString("hearing protection")))
                .andExpect(content().string(containsString("Monthly")));
        // another business's card is "not found", for every role
        mvc.perform(get("/task-cards/" + foreignCard.getId())).andExpect(status().isNotFound());
    }

    @Test @WithUserDetails("demo.admin")
    void administratorReadsCards() throws Exception { seesListAndDetail(); }

    @Test @WithUserDetails("demo.manager")
    void departmentManagerReadsCards() throws Exception { seesListAndDetail(); }

    @Test @WithUserDetails("demo.supervisor")
    void supervisorReadsCards() throws Exception { seesListAndDetail(); }

    @Test @WithUserDetails("demo.tech")
    void technicianReadsCards() throws Exception { seesListAndDetail(); }

    @Test
    @WithUserDetails("demo.tech")
    void readingCardsGrantsNoAccessToOutOfScopeEquipment() throws Exception {
        Long compressorId = equipment.findByBusinessAndCodeKey(admin.getBusiness(), "eq-001").orElseThrow().getId();
        mvc.perform(get("/task-cards/" + tc001.getId())).andExpect(status().isOk());
        mvc.perform(get("/equipment/" + compressorId)).andExpect(status().isNotFound());
        mvc.perform(get("/equipment")).andExpect(content().string(containsString("Nothing is assigned to you right now.")));
        mvc.perform(get("/org")).andExpect(status().isForbidden());
    }

    @Test
    @WithUserDetails("demo.supervisor")
    void searchAndPagingWork() throws Exception {
        mvc.perform(get("/task-cards").param("q", "QUARTERLY")).andExpect(status().isOk())
                .andExpect(content().string(containsString("TC-002")))
                .andExpect(content().string(containsString("TC-003")))
                .andExpect(content().string(not(containsString("TC-001"))));
        mvc.perform(get("/task-cards").param("q", "tc-004"))
                .andExpect(content().string(containsString("(<span>1</span> total)")));
        mvc.perform(get("/task-cards").param("q", "Foreign")).andExpect(content().string(containsString("No results.")));
        for (int i = 1; i <= 30; i++) {
            service.create(admin, new TaskCardInput(String.format("ZZ-%02d", i), "Paging " + i, null,
                    Frequency.WEEKLY, 10, null, null, null, List.of("Step.")));
        }
        mvc.perform(get("/task-cards")).andExpect(content().string(containsString("(<span>34</span> total)")))
                .andExpect(content().string(containsString(">Next</a>")));
        mvc.perform(get("/task-cards").param("page", "1")).andExpect(content().string(containsString("ZZ-30")))
                .andExpect(content().string(containsString(">Previous</a>")));
        mvc.perform(get("/task-cards").param("page", "abc")).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/task-cards/abc", "/task-cards/-1", "/task-cards/999999999",
            "/task-cards/99999999999999999999999"})
    @WithUserDetails("demo.admin")
    void badIdsAre404NotAServerError(String url) throws Exception {
        mvc.perform(get(url)).andExpect(status().isNotFound());
    }

    /** Step 12 added the create and revise pages (TaskCardManagePageTests); others still see no link. */
    @Test
    @WithUserDetails("demo.supervisor")
    void onlyTheAdministratorIsOfferedTheCreateAndRevisePages() throws Exception {
        mvc.perform(get("/task-cards")).andExpect(content().string(not(containsString("/task-cards/new"))));
        mvc.perform(get("/task-cards/" + tc001.getId())).andExpect(content().string(not(containsString("/edit"))))
                .andExpect(content().string(not(containsString("retire-form"))));
        mvc.perform(get("/task-cards/new")).andExpect(status().isForbidden());
        mvc.perform(get("/task-cards/" + tc001.getId() + "/edit")).andExpect(status().isForbidden());
    }

    @Test
    @WithUserDetails("demo.tech")
    void headerHasATaskCardsLinkForEveryone() throws Exception {
        mvc.perform(get("/dashboard")).andExpect(content().string(containsString("href=\"/task-cards\"")));
    }

    @Test
    void anonymousIsSentToLoginAndLoginPageHasNoTaskCardsLink() throws Exception {
        mvc.perform(get("/task-cards")).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/task-cards/" + tc001.getId())).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/login")).andExpect(content().string(not(containsString("/task-cards"))));
    }
}
