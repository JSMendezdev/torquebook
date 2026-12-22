package com.torquebook.calc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

import com.torquebook.domain.AppUser;
import com.torquebook.domain.CalcEntry;
import com.torquebook.domain.CalcKind;
import com.torquebook.equipment.EquipmentTestBase;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The workshop torque calculators page, through the web layer and down to the history table. */
class TorquePageTests extends EquipmentTestBase {

    private static final String NOTICE = "The manufacturer&#39;s specification is always the authority.";

    @Autowired CalcHistoryService calculator;
    @Autowired UserDetailsService accounts;
    @Autowired JdbcTemplate jdbc;

    /** Posts one of the four forms as demo.tech; fields are given as name, value, name, value... */
    private ResultActions submit(String form, String... fields) throws Exception {
        MockHttpServletRequestBuilder request = post("/calculator/torque/" + form).with(csrf())
                .with(user(accounts.loadUserByUsername("demo.tech")));
        for (int i = 0; i < fields.length; i += 2) {
            request.param(fields[i], fields[i + 1]);
        }
        return mvc.perform(request);
    }

    /** Posts a form, then loads the page the browser is redirected to, carrying the flash values along. */
    private String pageAfter(String form, String... fields) throws Exception {
        MvcResult posted = submit(form, fields).andExpect(redirectedUrl("/calculator/torque#" + form)).andReturn();
        return mvc.perform(get("/calculator/torque").with(user(accounts.loadUserByUsername("demo.tech")))
                        .flashAttrs(posted.getFlashMap()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private List<CalcEntry> historyOf(AppUser who) {
        return calculator.history(who, 0).getContent();
    }

    // ---- who may use it ----

    @Test
    void notLoggedInIsSentToTheLoginPage() throws Exception {
        mvc.perform(get("/calculator/torque")).andExpect(redirectedUrl("/login"));
        for (String form : List.of("convert", "extension", "multiplier", "lever")) {
            mvc.perform(post("/calculator/torque/" + form).with(csrf())).andExpect(redirectedUrl("/login"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"demo.admin", "demo.manager", "demo.supervisor", "demo.tech"})
    void everyRoleMayOpenThePage(String username) throws Exception {
        mvc.perform(get("/calculator/torque").with(user(accounts.loadUserByUsername(username))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"convert-form\"")))
                .andExpect(content().string(containsString("id=\"extension-form\"")))
                .andExpect(content().string(containsString("id=\"multiplier-form\"")))
                .andExpect(content().string(containsString("id=\"lever-form\"")))
                .andExpect(content().string(containsString(NOTICE)))
                .andExpect(content().string(not(containsString("class=\"result\""))))
                .andExpect(content().string(not(containsString("role=\"alert\""))));
    }

    @Test
    void theTwoCalculatorPagesLinkToEachOther() throws Exception {
        mvc.perform(get("/calculator").with(user(accounts.loadUserByUsername("demo.tech"))))
                .andExpect(content().string(containsString("href=\"/calculator/torque\"")));
        mvc.perform(get("/calculator/torque").with(user(accounts.loadUserByUsername("demo.tech"))))
                .andExpect(content().string(containsString("href=\"/calculator\"")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"convert", "extension", "multiplier", "lever"})
    void aPostWithoutTheCsrfTokenIsRefused(String form) throws Exception {
        mvc.perform(post("/calculator/torque/" + form).with(user(accounts.loadUserByUsername("demo.tech")))
                .param("convertValue", "100").param("convertUnit", "FOOT_POUND")).andExpect(status().isForbidden());
        assertThat(historyOf(tech)).isEmpty();
    }

    // ---- each calculator: result, formula, working, units, notice, history ----

    @Test
    void conversion() throws Exception {
        String page = pageAfter("convert", "convertValue", "100", "convertUnit", "FOOT_POUND");
        assertThat(page).contains("id=\"convert-result\"")
                .contains("<strong class=\"answer\">135.6 N·m; 1200.0 in·lb</strong>")
                .contains("<span class=\"formula\">1 ft·lb = 1.3558179483 N·m and 1 ft·lb = 12 in·lb</span>")
                .contains("<span class=\"working\">100 ft·lb × 1.3558179483 = 135.6 N·m</span>")
                .contains("<span class=\"working\">100 ft·lb × 12 = 1200.0 in·lb</span>")
                // the fields keep what was typed
                .contains("name=\"convertValue\" value=\"100\"")
                .contains("<option value=\"FOOT_POUND\" selected=\"selected\">ft·lb</option>")
                .doesNotContain("role=\"alert\"", "extension-result", "multiplier-result", "lever-result");
        // the notice appears at the top of the page AND with the result
        assertThat(page.split(NOTICE, -1)).hasSize(3);
        CalcEntry saved = historyOf(tech).get(0);
        assertThat(saved.getKind()).isEqualTo(CalcKind.TORQUE);
        assertThat(saved.getAngleMode()).isNull();
        assertThat(saved.getExpression()).isEqualTo("Convert 100 ft·lb");
        assertThat(saved.getResult()).isEqualTo("135.6 N·m; 1200.0 in·lb");
    }

    @Test
    void extensionCorrection() throws Exception {
        String page = pageAfter("extension", "extTorque", "100", "extUnit", "NEWTON_METRE",
                "extWrench", "300", "extExtension", "50", "extLengthUnit", "MILLIMETRE");
        assertThat(page).contains("id=\"extension-result\"")
                .contains("<strong class=\"answer\">85.7 N·m</strong>")
                .contains("<span class=\"formula\">wrench setting = desired torque × L ÷ (L + E)</span>")
                .contains("<span class=\"working\">100 N·m × 300 mm ÷ (300 mm + 50 mm) = 85.7 N·m</span>")
                .contains("name=\"extWrench\" value=\"300\"", "name=\"extExtension\" value=\"50\"")
                .doesNotContain("convert-result");
        assertThat(historyOf(tech)).hasSize(1);
        assertThat(historyOf(tech).get(0).getExpression()).isEqualTo("Extension: 100 N·m × 300 mm ÷ (300 mm + 50 mm)");
        assertThat(historyOf(tech).get(0).getResult()).isEqualTo("85.7 N·m");
    }

    @Test
    void multiplier() throws Exception {
        String page = pageAfter("multiplier", "mulTorque", "100", "mulUnit", "NEWTON_METRE",
                "mulRatio", "4", "mulEfficiency", "90");
        assertThat(page).contains("id=\"multiplier-result\"")
                .contains("<strong class=\"answer\">360.0 N·m</strong>")
                .contains("<span class=\"formula\">output torque = input torque × ratio × efficiency</span>")
                .contains("<span class=\"working\">100 N·m × 4 × 0.9 = 360.0 N·m</span>");
        assertThat(historyOf(tech).get(0).getExpression()).isEqualTo("Multiplier: 100 N·m × 4 × 0.9");
    }

    @Test
    void forceAndLeverArm() throws Exception {
        String page = pageAfter("lever", "levForce", "50", "levForceUnit", "POUND_FORCE",
                "levLength", "18", "levLengthUnit", "INCH");
        assertThat(page).contains("id=\"lever-result\"")
                .contains("<strong class=\"answer\">101.7 N·m; 75.0 ft·lb; 900.0 in·lb</strong>")
                .contains("<span class=\"working\">50 lbf × 18 in = 101.7 N·m = 75.0 ft·lb = 900.0 in·lb</span>")
                .contains("<option value=\"POUND_FORCE\" selected=\"selected\">lbf</option>")
                .contains("<option value=\"INCH\" selected=\"selected\">in</option>");
        assertThat(historyOf(tech).get(0).getResult()).isEqualTo("101.7 N·m; 75.0 ft·lb; 900.0 in·lb");
    }

    @Test
    void theLongestPossibleResultFitsInTheHistory() throws Exception {
        submit("lever", "levForce", "999999.9999", "levForceUnit", "POUND_FORCE",
                "levLength", "999999.9999", "levLengthUnit", "FOOT").andExpect(status().is3xxRedirection());
        assertThat(historyOf(tech).get(0).getResult()).hasSizeLessThanOrEqualTo(CalcEntry.RESULT_LENGTH);
        submit("extension", "extTorque", "999999.9999", "extUnit", "INCH_POUND",
                "extWrench", "999999.9999", "extExtension", "999999.9999", "extLengthUnit", "MILLIMETRE")
                .andExpect(status().is3xxRedirection());
        assertThat(historyOf(tech).get(0).getExpression()).hasSizeLessThanOrEqualTo(CalcEntry.EXPRESSION_LENGTH);
    }

    // ---- errors: a message in the right section, fields kept, nothing saved ----

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "''     | Torque is required.",
            "'   '  | Torque is required.",
            "abc    | Torque must be a number greater than 0",
            "85,5   | Torque must be a number greater than 0",
            "-5     | Torque must be a number greater than 0",
            "1e3    | Torque must be a number greater than 0",
            "0      | Torque must be greater than 0.",
            "12345678 | Torque must be a number greater than 0",
    })
    void aBadNumberShowsAMessageAndSavesNothing(String value, String message) throws Exception {
        submit("convert", "convertValue", value, "convertUnit", "FOOT_POUND").andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"convert-error\" role=\"alert\">" + message)))
                .andExpect(content().string(not(containsString("class=\"result\""))))
                .andExpect(content().string(containsString("<option value=\"FOOT_POUND\" selected=\"selected\">")));
        assertThat(historyOf(tech)).isEmpty();
    }

    @Test
    void theMessageAppearsInTheSectionOfTheFormThatWasSent() throws Exception {
        submit("extension", "extTorque", "100", "extUnit", "NEWTON_METRE", "extWrench", "300",
                "extExtension", "0", "extLengthUnit", "MILLIMETRE").andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"extension-error\" role=\"alert\">Extension length (E) must be greater than 0.")))
                .andExpect(content().string(not(containsString("convert-error"))))
                .andExpect(content().string(containsString("name=\"extTorque\" value=\"100\"")))
                .andExpect(content().string(containsString("name=\"extWrench\" value=\"300\"")));
        submit("multiplier", "mulTorque", "100", "mulUnit", "NEWTON_METRE", "mulRatio", "4", "mulEfficiency", "120")
                .andExpect(content().string(containsString("id=\"multiplier-error\" role=\"alert\">Efficiency must be 100 percent or less.")));
        submit("lever", "levForce", "50", "levForceUnit", "KILOGRAM", "levLength", "18", "levLengthUnit", "INCH")
                .andExpect(content().string(containsString("id=\"lever-error\" role=\"alert\">Choose a force unit.")));
        assertThat(historyOf(tech)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"convert", "extension", "multiplier", "lever"})
    void anEmptyFormIsAnErrorNotACrash(String form) throws Exception {
        submit(form).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"" + form + "-error\" role=\"alert\">")))
                .andExpect(content().string(containsString("is required.")));
        assertThat(historyOf(tech)).isEmpty();
    }

    @Test
    void typedTextIsShownAsTextNeverAsHtml() throws Exception {
        submit("convert", "convertValue", "\"><script>alert(1)</script>", "convertUnit", "<b>")
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("&lt;script&gt;")))
                .andExpect(content().string(not(containsString("<script>"))));
    }

    @Test
    void onlyTheKnownFieldsAreEchoedBack() throws Exception {
        MvcResult posted = submit("convert", "convertValue", "100", "convertUnit", "FOOT_POUND",
                "userId", "1", "somethingElse", "x").andReturn();
        @SuppressWarnings("unchecked")
        Map<String, String> echoed = (Map<String, String>) posted.getFlashMap().get("f");
        assertThat(echoed).containsOnlyKeys("convertValue", "convertUnit");   // no _csrf, no extras
    }

    // ---- the shared history ----

    @Test
    void torqueLinesAppearInTheHistoryOnTheCalculatorPageOfTheirOwnerOnly() throws Exception {
        submit("convert", "convertValue", "100", "convertUnit", "FOOT_POUND");
        calculator.calculate(tech, "2+3*4", AngleMode.RADIANS);
        String page = mvc.perform(get("/calculator").with(user(accounts.loadUserByUsername("demo.tech"))))
                .andReturn().getResponse().getContentAsString();
        assertThat(page).contains("<span>Convert 100 ft·lb</span> = <strong>135.6 N·m; 1200.0 in·lb</strong>")
                .contains("<td>-</td>", "<td>radians</td>", "<td>2.</td>", "<td>1.</td>");
        mvc.perform(get("/calculator").with(user(accounts.loadUserByUsername("demo.supervisor"))))
                .andExpect(content().string(not(containsString("Convert 100"))));
        // Clear history erases both kinds.
        calculator.clear(tech);
        assertThat(historyOf(tech)).isEmpty();
    }

    @Test
    void theResultIsNotShownAgainOnTheNextVisit() throws Exception {
        submit("convert", "convertValue", "100", "convertUnit", "FOOT_POUND").andExpect(flash().attributeExists("result"));
        mvc.perform(get("/calculator/torque").with(user(accounts.loadUserByUsername("demo.tech"))))
                .andExpect(content().string(not(containsString("class=\"result\""))));
    }

    // ---- V3: the database keeps the two kinds of line apart ----

    private void insert(String kind, String mode, String result) {
        jdbc.update("insert into calc_entry (business_id, user_id, created_at, kind, angle_mode, expression, result)"
                + " values (?, ?, current_timestamp, ?, ?, ?, ?)", demo.getId(), tech.getId(), kind, mode, "x", result);
    }

    @Test
    void theDatabaseAcceptsBothKindsOfLine() {
        insert("EXPRESSION", "RADIANS", "4");
        insert("TORQUE", null, "4".repeat(120));
        // A row written the V2 way (no kind given) is an expression line.
        jdbc.update("insert into calc_entry (business_id, user_id, created_at, angle_mode, expression, result)"
                + " values (?, ?, current_timestamp, 'DEGREES', '1+1', '2')", demo.getId(), tech.getId());
        assertThat(jdbc.queryForObject("select count(*) from calc_entry where kind = 'EXPRESSION'", Integer.class)).isEqualTo(2);
    }

    @Test
    void theDatabaseRefusesMixedUpLines() {
        assertThatThrownBy(() -> insert("TORQUE", "RADIANS", "4")).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> insert("EXPRESSION", null, "4")).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> insert("OTHER", null, "4")).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> insert(null, "RADIANS", "4")).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> insert("TORQUE", null, "4".repeat(121))).isInstanceOf(Exception.class);
    }
}
