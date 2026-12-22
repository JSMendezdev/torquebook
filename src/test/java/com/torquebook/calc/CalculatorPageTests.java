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
import com.torquebook.domain.CalcEntryRepository;
import com.torquebook.equipment.EquipmentTestBase;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.ResultActions;

/** The calculator page and its history, through the web layer and down to the database. */
class CalculatorPageTests extends EquipmentTestBase {

    @Autowired CalcHistoryService calculator;
    @Autowired CalcEntryRepository entries;
    @Autowired UserDetailsService accounts;
    @Autowired JdbcTemplate jdbc;

    private ResultActions open(String username, String url) throws Exception {
        return mvc.perform(get(url).with(user(accounts.loadUserByUsername(username))));
    }

    private ResultActions calculate(String username, String expression, String mode) throws Exception {
        return mvc.perform(post("/calculator").with(csrf()).with(user(accounts.loadUserByUsername(username)))
                .param("expression", expression).param("mode", mode));
    }

    private List<CalcEntry> historyOf(AppUser who) {
        return calculator.history(who, 0).getContent();
    }

    // ---- who may use it ----

    @Test
    void notLoggedInIsSentToTheLoginPage() throws Exception {
        mvc.perform(get("/calculator")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mvc.perform(post("/calculator").with(csrf()).param("expression", "2+2"))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/calculator/clear").with(csrf()))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"demo.admin", "demo.manager", "demo.supervisor", "demo.tech"})
    void everyRoleMayUseTheCalculator(String username) throws Exception {
        open(username, "/calculator").andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"calculator-form\"")))
                .andExpect(content().string(containsString("href=\"/calculator\"")))   // the header link
                .andExpect(content().string(containsString("id=\"no-history\"")));
        calculate(username, "2+2", "RADIANS").andExpect(redirectedUrl("/calculator?mode=RADIANS"));
    }

    @Test
    void aPostWithoutTheCsrfTokenIsRefused() throws Exception {
        mvc.perform(post("/calculator").with(user(accounts.loadUserByUsername("demo.tech")))
                .param("expression", "2+2")).andExpect(status().isForbidden());
        mvc.perform(post("/calculator/clear").with(user(accounts.loadUserByUsername("demo.tech"))))
                .andExpect(status().isForbidden());
        assertThat(historyOf(tech)).isEmpty();
    }

    // ---- a calculation ----

    @Test
    void aGoodCalculationIsShownAndSaved() throws Exception {
        calculate("demo.tech", "2+3*4", "RADIANS")
                .andExpect(redirectedUrl("/calculator?mode=RADIANS"))
                .andExpect(flash().attribute("answerExpression", "2+3*4"))
                .andExpect(flash().attribute("answerResult", "14"));
        assertThat(historyOf(tech)).hasSize(1);
        CalcEntry saved = historyOf(tech).get(0);
        assertThat(saved.getExpression()).isEqualTo("2+3*4");
        assertThat(saved.getResult()).isEqualTo("14");
        assertThat(saved.getAngleMode()).isEqualTo(AngleMode.RADIANS);
        assertThat(saved.getCreatedAt()).isNotNull();
        open("demo.tech", "/calculator").andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"calculator-history\"")))
                .andExpect(content().string(containsString("<span>2+3*4</span> = <strong>14</strong>")));
    }

    @Test
    void theAnswerIsShownOnThePageAfterTheRedirect() throws Exception {
        mvc.perform(get("/calculator").with(user(accounts.loadUserByUsername("demo.tech")))
                        .flashAttr("answerExpression", "2+3*4").flashAttr("answerResult", "14"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"answer-value\">14</strong>")));
        open("demo.tech", "/calculator").andExpect(content().string(not(containsString("id=\"answer\""))));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '=', value = {
            "(2+3)*4 = 20", "2^10 = 1024", "!5 = 120", "cos(0) = 1", "2^3^2 = 512", "SIN(0) = 0",
            "LN(E) = 1", "0.1+0.2 = 0.3", "!10 = 3628800", "(-)2^2 = 4", "10^20 = 1e+20",
    })
    void resultsAsShown(String expression, String expected) throws Exception {
        calculate("demo.tech", expression, "RADIANS").andExpect(flash().attribute("answerResult", expected));
    }

    @Test
    void theModeDecidesTheTrigAnswerAndIsRemembered() throws Exception {
        calculate("demo.tech", "sin(30)", "DEGREES")
                .andExpect(redirectedUrl("/calculator?mode=DEGREES"))
                .andExpect(flash().attribute("answerResult", "0.5"));
        calculate("demo.tech", "sin(30)", "RADIANS")
                .andExpect(redirectedUrl("/calculator?mode=RADIANS"))
                .andExpect(flash().attribute("answerResult", "-0.988031624093"));
        assertThat(historyOf(tech)).extracting(CalcEntry::getAngleMode)
                .containsExactly(AngleMode.RADIANS, AngleMode.DEGREES);   // newest first
        open("demo.tech", "/calculator?mode=DEGREES")
                .andExpect(content().string(containsString("value=\"DEGREES\" checked=\"checked\"")))
                .andExpect(content().string(containsString("<td>degrees</td>")))
                .andExpect(content().string(containsString("<td>radians</td>")));
        open("demo.tech", "/calculator")
                .andExpect(content().string(containsString("value=\"RADIANS\" checked=\"checked\"")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "degrees", "DEG", "GRADIANS", "<b>", "RADIANS,DEGREES"})
    void anUnknownModeMeansRadians(String mode) throws Exception {
        calculate("demo.tech", "cos(Pi)", mode).andExpect(redirectedUrl("/calculator?mode=RADIANS"))
                .andExpect(flash().attribute("answerResult", "-1"));
        open("demo.tech", "/calculator?mode=" + mode).andExpect(status().isOk());
    }

    // ---- errors: a message, the text kept, nothing saved ----

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "1/0 | Error: division by zero.",
            "ln(0) | Error: ln expects positive value",
            "0^0 | Undefined result for 0 raised to a non-positive power",
            "10^400 | Error: Result too large",
            "10^300*10^300 | Error: Result too large",
            "((-)8)^0.5 | Error: Result is not a real number",
            "!2.5 | Domain Error",
            "!171 | Value too large",
            "(2+3 | missing &#39;)&#39;",
            "2+3) | Missing &#39;(&#39;",
            "2+*3 | invalid sequence of operations",
            "2(3) | invalid sequence of operations",
            "2+ | expression must end with a number",
            "2$3 | Unrecognized characters present in input",
            "x^2 | Unrecognized characters present in input",
    })
    void anErrorShowsItsMessageAndIsNotSaved(String expression, String message) throws Exception {
        calculate("demo.tech", expression, "RADIANS").andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"error\" role=\"alert\">" + message + "</p>")))
                .andExpect(content().string(not(containsString("id=\"answer\""))));
        assertThat(historyOf(tech)).isEmpty();
    }

    @Test
    void afterAnErrorTheTextIsStillInTheBoxAndTheModeIsKept() throws Exception {
        calculate("demo.tech", "2+*3", "DEGREES").andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"expression\" value=\"2+*3\"")))
                .andExpect(content().string(containsString("value=\"DEGREES\" checked=\"checked\"")));
    }

    @Test
    void anErrorDoesNotDisturbTheHistoryAlreadyThere() throws Exception {
        calculate("demo.tech", "1+1", "RADIANS");
        calculate("demo.tech", "1/0", "RADIANS").andExpect(status().isOk())
                .andExpect(content().string(containsString("<span>1+1</span> = <strong>2</strong>")));
        calculate("demo.tech", "2+2", "RADIANS");
        assertThat(historyOf(tech)).extracting(CalcEntry::getExpression).containsExactly("2+2", "1+1");
    }

    @Test
    void typedTextIsShownAsTextNeverAsHtml() throws Exception {
        calculate("demo.tech", "<script>alert(1)</script>", "RADIANS").andExpect(status().isOk())
                .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")))
                .andExpect(content().string(not(containsString("<script>"))));
    }

    // ---- the text rules: trim, empty, length ----

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "     ", "\t", " \t \n ", " "})
    void emptyOrOnlySpacesIsRejected(String expression) throws Exception {
        calculate("demo.tech", expression, "RADIANS").andExpect(status().isOk())
                .andExpect(content().string(containsString("Enter an expression.")));
        assertThat(historyOf(tech)).isEmpty();
    }

    @Test
    void aMissingExpressionFieldIsRejectedTheSameWay() throws Exception {
        mvc.perform(post("/calculator").with(csrf()).with(user(accounts.loadUserByUsername("demo.tech"))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Enter an expression.")));
    }

    @Test
    void leadingAndTrailingSpacesAreNotSaved() throws Exception {
        calculate("demo.tech", "   2 + 3  ", "RADIANS").andExpect(flash().attribute("answerResult", "5"));
        assertThat(historyOf(tech).get(0).getExpression()).isEqualTo("2 + 3");
    }

    @Test
    void exactly200CharactersIsAcceptedAndSavedWhole() throws Exception {
        String text = "1+".repeat(99) + "11";
        calculate("demo.tech", text, "RADIANS").andExpect(flash().attribute("answerResult", "110"));
        assertThat(historyOf(tech).get(0).getExpression()).isEqualTo(text).hasSize(200);
    }

    @Test
    void over200CharactersIsRejected() throws Exception {
        calculate("demo.tech", "1+".repeat(100) + "1", "RADIANS").andExpect(status().isOk())
                .andExpect(content().string(containsString("Expression must be 200 characters or fewer.")));
        assertThat(historyOf(tech)).isEmpty();
    }

    // ---- the history ----

    @Test
    void theHistoryIsNumberedFromTheOldestAndListedNewestFirst() throws Exception {
        calculate("demo.tech", "1+1", "RADIANS");
        calculate("demo.tech", "2+2", "RADIANS");
        calculate("demo.tech", "3+3", "RADIANS");
        String page = open("demo.tech", "/calculator").andReturn().getResponse().getContentAsString();
        assertThat(page).contains("<td>3.</td>", "<td>2.</td>", "<td>1.</td>");
        assertThat(page.indexOf("<span>3+3</span>")).isLessThan(page.indexOf("<span>2+2</span>"));
        assertThat(page.indexOf("<span>2+2</span>")).isLessThan(page.indexOf("<span>1+1</span>"));
        assertThat(page.indexOf("<td>3.</td>")).isLessThan(page.indexOf("<span>3+3</span>"));
        assertThat(page.indexOf("<td>1.</td>")).isGreaterThan(page.indexOf("<span>2+2</span>"));
    }

    @Test
    void aLongHistoryIsShown25AtATime() throws Exception {
        for (int i = 1; i <= 27; i++) {
            calculator.calculate(tech, i + "+1000", AngleMode.RADIANS);
        }
        String first = open("demo.tech", "/calculator").andReturn().getResponse().getContentAsString();
        assertThat(first).contains("<td>27.</td>", "<span>27+1000</span>", "<td>3.</td>", "(<span>27</span> total)")
                .contains("href=\"/calculator?mode=RADIANS&amp;page=1\"").doesNotContain("<td>2.</td>");
        String second = open("demo.tech", "/calculator?mode=DEGREES&page=1").andReturn().getResponse().getContentAsString();
        assertThat(second).contains("<td>2.</td>", "<td>1.</td>", "<span>1+1000</span>")
                .contains("href=\"/calculator?mode=DEGREES&amp;page=0\"").doesNotContain("<td>3.</td>");
        open("demo.tech", "/calculator?page=-5").andExpect(status().isOk());
        open("demo.tech", "/calculator?page=999").andExpect(status().isOk());
        open("demo.tech", "/calculator?page=abc").andExpect(status().is4xxClientError());
    }

    @Test
    void eachPersonSeesOnlyTheirOwnHistory() throws Exception {
        AppUser foreign = users.findByUsername("foreign.admin").orElseThrow();
        calculator.calculate(tech, "111+1", AngleMode.RADIANS);
        calculator.calculate(supervisor, "222+1", AngleMode.RADIANS);
        calculator.calculate(foreign, "333+1", AngleMode.RADIANS);
        open("demo.tech", "/calculator").andExpect(content().string(containsString("111+1")))
                .andExpect(content().string(not(containsString("222+1"))))
                .andExpect(content().string(not(containsString("333+1"))));
        // Not even the Administrator of the same business sees someone else's calculations.
        open("demo.admin", "/calculator").andExpect(content().string(containsString("id=\"no-history\"")))
                .andExpect(content().string(not(containsString("111+1"))));
        assertThat(historyOf(foreign)).extracting(CalcEntry::getExpression).containsExactly("333+1");
    }

    @Test
    void clearErasesOnlyMyOwnHistory() throws Exception {
        calculator.calculate(tech, "1+1", AngleMode.RADIANS);
        calculator.calculate(tech, "2+2", AngleMode.RADIANS);
        calculator.calculate(supervisor, "3+3", AngleMode.RADIANS);
        mvc.perform(post("/calculator/clear").with(csrf()).with(user(accounts.loadUserByUsername("demo.tech")))
                        .param("mode", "DEGREES"))
                .andExpect(redirectedUrl("/calculator?mode=DEGREES"))
                .andExpect(flash().attribute("message", "History cleared."));
        assertThat(historyOf(tech)).isEmpty();
        assertThat(historyOf(supervisor)).hasSize(1);
        open("demo.tech", "/calculator").andExpect(content().string(containsString("id=\"no-history\"")))
                .andExpect(content().string(not(containsString("id=\"clear-history\""))));
    }

    @Test
    void clearingAnEmptyHistoryIsHarmless() throws Exception {
        mvc.perform(post("/calculator/clear").with(csrf()).with(user(accounts.loadUserByUsername("demo.tech"))))
                .andExpect(redirectedUrl("/calculator?mode=RADIANS"));
    }

    @Test
    void aRequestCannotNameAnotherPerson() throws Exception {
        // Extra fields are ignored: the person always comes from the login.
        mvc.perform(post("/calculator").with(csrf()).with(user(accounts.loadUserByUsername("demo.tech")))
                .param("expression", "5+5").param("userId", supervisor.getId().toString())
                .param("username", "demo.supervisor").param("user", "demo.supervisor"));
        mvc.perform(post("/calculator/clear").with(csrf()).with(user(accounts.loadUserByUsername("demo.tech")))
                .param("userId", supervisor.getId().toString()));
        assertThat(historyOf(supervisor)).isEmpty();
    }

    // ---- the database refuses bad rows even if the code is bypassed ----

    private void insert(Object businessId, Object userId, String mode, String expression, String result) {
        jdbc.update("insert into calc_entry (business_id, user_id, created_at, angle_mode, expression, result)"
                + " values (?, ?, current_timestamp, ?, ?, ?)", businessId, userId, mode, expression, result);
    }

    @Test
    void theDatabaseAcceptsAGoodRow() {
        insert(demo.getId(), tech.getId(), "DEGREES", "2+2", "4");
    }

    @Test
    void theDatabaseRefusesBadRows() {
        Long b = demo.getId();
        Long u = tech.getId();
        assertThatThrownBy(() -> insert(null, u, "RADIANS", "2+2", "4")).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> insert(b, null, "RADIANS", "2+2", "4")).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> insert(b, u, null, "2+2", "4")).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> insert(b, u, "GRADIANS", "2+2", "4")).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> insert(b, u, "RADIANS", null, "4")).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> insert(b, u, "RADIANS", "", "4")).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> insert(b, u, "RADIANS", "   ", "4")).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> insert(b, u, "RADIANS", " 2+2 ", "4")).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> insert(b, u, "RADIANS", "1".repeat(201), "4")).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> insert(b, u, "RADIANS", "2+2", null)).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> insert(b, u, "RADIANS", "2+2", " ")).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> insert(b, u, "RADIANS", "2+2", "4".repeat(121))).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> insert(999999L, u, "RADIANS", "2+2", "4")).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> insert(b, 999999L, "RADIANS", "2+2", "4")).isInstanceOf(Exception.class);
    }
}
