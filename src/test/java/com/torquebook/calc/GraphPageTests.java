package com.torquebook.calc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.torquebook.equipment.EquipmentTestBase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** The graph page through the web layer. */
class GraphPageTests extends EquipmentTestBase {

    @Autowired CalcHistoryService calculator;
    @Autowired UserDetailsService accounts;

    /** Opens the graph page as demo.tech; parameters are given as name, value, name, value... */
    private ResultActions graph(String... params) throws Exception {
        MockHttpServletRequestBuilder request = get("/calculator/graph")
                .with(user(accounts.loadUserByUsername("demo.tech")));
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]);
        }
        return mvc.perform(request);
    }

    private String page(String... params) throws Exception {
        return graph(params).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static int count(String page, String piece) {
        return page.split(java.util.regex.Pattern.quote(piece), -1).length - 1;
    }

    // ---- who may use it ----

    @Test
    void notLoggedInIsSentToTheLoginPage() throws Exception {
        mvc.perform(get("/calculator/graph").param("fn", "x^2")).andExpect(redirectedUrl("/login"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"demo.admin", "demo.manager", "demo.supervisor", "demo.tech"})
    void everyRoleMayDrawAGraph(String username) throws Exception {
        mvc.perform(get("/calculator/graph").param("fn", "x^2").with(user(accounts.loadUserByUsername(username))))
                .andExpect(status().isOk()).andExpect(content().string(containsString("<svg id=\"graph\"")));
    }

    @Test
    void thePageOnlyReads() throws Exception {
        // There is no POST route, and a graph is never saved in the history.
        mvc.perform(post("/calculator/graph").with(csrf()).with(user(accounts.loadUserByUsername("demo.tech")))
                .param("fn", "x^2")).andExpect(status().isMethodNotAllowed());
        page("fn", "x^2");
        page("fn", "1/x", "from", "-1", "to", "1");
        assertThat(calculator.history(tech, 0).getTotalElements()).isZero();
    }

    @Test
    void theThreeCalculatorPagesLinkToEachOther() throws Exception {
        assertThat(page()).contains("href=\"/calculator\"", "href=\"/calculator/torque\"", "<strong>Graph</strong>")
                .doesNotContain("href=\"/calculator/graph\"");
        for (String url : new String[] {"/calculator", "/calculator/torque"}) {
            mvc.perform(get(url).with(user(accounts.loadUserByUsername("demo.tech"))))
                    .andExpect(content().string(containsString("href=\"/calculator/graph\"")));
        }
    }

    // ---- the first visit ----

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "    ", "\t", "\u00A0"})
    void withNoFunctionThereIsAFormAndNoGraphAndNoError(String fn) throws Exception {
        assertThat(page("fn", fn)).contains("id=\"graph-form\"", "id=\"graph-help\"")
                .contains("value=\"RADIANS\" checked=\"checked\"")
                .doesNotContain("<svg", "role=\"alert\"", "id=\"zoom-in\"");
        assertThat(page()).doesNotContain("<svg", "role=\"alert\"");
    }

    // ---- a graph ----

    @Test
    void aGraphIsDrawnAsSvgWithItsSummary() throws Exception {
        String page = page("fn", "x^2");
        assertThat(page).contains("<svg id=\"graph\" class=\"graph\" viewBox=\"0 0 800 500\" role=\"img\"")
                .contains("aria-label=\"Graph of y = x^2 for x from -10 to 10\"")
                .contains("id=\"x-axis\"", "id=\"y-axis\"")
                .contains("<text class=\"x-label\" y=\"488\" text-anchor=\"middle\" x=\"70.0\">-10</text>")
                .contains(">100</text>")
                .contains("y = <span>x^2</span>", "(<span>radians</span>)")
                .contains("x from <span>-10</span> to <span>10</span>")
                .contains("y shown from <span>-5</span> to <span>105</span>")
                .contains("<span>601</span> points calculated.")
                .doesNotContain("id=\"graph-skipped\"", "role=\"alert\"", "<script");
        assertThat(count(page, "<polyline")).isEqualTo(1);
        // the boxes show what was drawn
        assertThat(page).contains("name=\"fn\" value=\"x^2\"", "name=\"from\" value=\"-10\"", "name=\"to\" value=\"10\"");
    }

    @Test
    void theFunctionIsTrimmedAndCapitalsDoNotMatter() throws Exception {
        assertThat(page("fn", "   SIN(X)  ")).contains("name=\"fn\" value=\"SIN(X)\"", "<svg id=\"graph\"");
    }

    @Test
    void undefinedPointsAreSkippedAndCounted() throws Exception {
        String page = page("fn", "1/x");
        assertThat(count(page, "<polyline")).isEqualTo(2);
        assertThat(page).containsPattern("id=\"graph-skipped\">Points with no value, skipped:\\s+<span>1</span>\\.");
        String log = page("fn", "ln(x)");
        assertThat(count(log, "<polyline")).isEqualTo(1);
        assertThat(log).containsPattern("skipped:\\s+<span>301</span>\\.");
    }

    @Test
    void theRangeAndTheModeAreUsed() throws Exception {
        String page = page("fn", "sin(x)", "mode", "DEGREES", "from", "0", "to", "360");
        assertThat(page).contains("(<span>degrees</span>)", "x from <span>0</span> to <span>360</span>")
                .contains("y shown from <span>-1.1</span> to <span>1.1</span>")
                .contains("value=\"DEGREES\" checked=\"checked\"")
                .doesNotContain("id=\"y-axis\"\n").contains("id=\"x-axis\"");
        assertThat(page("fn", "sin(x)", "mode", "nonsense")).contains("(<span>radians</span>)");
    }

    @Test
    void factorialIsASmoothCurveOnAGraph() throws Exception {
        String page = page("fn", "!x", "from", "0", "to", "5");
        assertThat(count(page, "<polyline")).isEqualTo(1);
        assertThat(page).doesNotContain("id=\"graph-skipped\"");
    }

    // ---- zoom and move: links that draw the curve again ----

    @Test
    void theZoomAndMoveLinksCarryTheFunctionTheModeAndTheNewRange() throws Exception {
        String page = page("fn", "sin(x)", "mode", "DEGREES");
        assertThat(page).containsPattern("id=\"zoom-in\"\\s+href=\"/calculator/graph\\?fn=sin\\(x\\)&amp;mode=DEGREES&amp;from=-5&amp;to=5\"")
                .containsPattern("id=\"zoom-out\"\\s+href=\"/calculator/graph\\?fn=sin\\(x\\)&amp;mode=DEGREES&amp;from=-20&amp;to=20\"")
                .containsPattern("id=\"move-left\"\\s+href=\"/calculator/graph\\?fn=sin\\(x\\)&amp;mode=DEGREES&amp;from=-20&amp;to=0\"")
                .containsPattern("id=\"move-right\"\\s+href=\"/calculator/graph\\?fn=sin\\(x\\)&amp;mode=DEGREES&amp;from=0&amp;to=20\"")
                .contains("id=\"reset-range\" href=\"/calculator/graph?fn=sin(x)&amp;mode=DEGREES\"");
    }

    @Test
    void followingZoomInDrawsTheNarrowerRangeWithTheSameNumberOfPoints() throws Exception {
        String zoomed = page("fn", "x^2", "from", "-5", "to", "5");
        assertThat(zoomed).contains("x from <span>-5</span> to <span>5</span>", "<span>601</span> points calculated.")
                .contains("y shown from <span>-1.25</span> to <span>26.25</span>");
        assertThat(page("fn", "x^2", "from", "0", "to", "0.0001")).contains("<svg id=\"graph\"").doesNotContain("id=\"zoom-in\"");
        assertThat(page("fn", "x", "from", "-999999", "to", "999999")).contains("id=\"zoom-in\"")
                .doesNotContain("id=\"zoom-out\"", "id=\"move-left\"", "id=\"move-right\"");
    }

    @Test
    void aFunctionWithSpecialCharactersSurvivesInTheLinks() throws Exception {
        // ^ + and spaces must be encoded in a link, or the next page would get a different function
        String page = page("fn", "2^x + 1");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("id=\"zoom-in\"\\s+href=\"([^\"]+)\"").matcher(page);
        assertThat(m.find()).isTrue();
        String href = m.group(1).replace("&amp;", "&");
        String next = mvc.perform(get(java.net.URI.create(href)).with(user(accounts.loadUserByUsername("demo.tech"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(next).contains("name=\"fn\" value=\"2^x + 1\"", "x from <span>-5</span> to <span>5</span>");
    }

    // ---- errors ----

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "2+*x     | Syntax Error (see help for info on syntax): invalid sequence of operations",
            "2x       | Syntax Error (see help for info on syntax): invalid sequence of operations",
            "x+       | Syntax Error (see help for info on syntax): expression must end with a number",
            "(x+1     | Syntax Error (see help for info on syntax): missing &#39;)&#39;",
            "x+1)     | Syntax Error (see help for info on syntax): Missing &#39;(&#39;",
            "x$       | Syntax Error (see help for info on syntax): Unrecognized characters present in input",
            "y^2      | Syntax Error (see help for info on syntax): Unrecognized characters present in input",
            "sine(x)  | Syntax Error (see help for info on syntax): Unrecognized characters present in input",
            "x**2     | Syntax Error (see help for info on syntax): invalid sequence of operations",
            "x!       | Syntax Error (see help for info on syntax): invalid sequence of operations",   // write !x
    })
    void badSyntaxShowsTheSyntaxErrorAndNoGraph(String fn, String message) throws Exception {
        assertThat(page("fn", fn)).contains("id=\"error\" role=\"alert\">" + message + "</p>")
                .doesNotContain("<svg", "id=\"zoom-in\"");
    }

    @Test
    void afterAnErrorTheBoxesKeepWhatWasTyped() throws Exception {
        assertThat(page("fn", "2+*x", "from", "-3", "to", "abc", "mode", "DEGREES"))
                .contains("name=\"fn\" value=\"2+*x\"", "name=\"from\" value=\"-3\"", "name=\"to\" value=\"abc\"")
                .contains("value=\"DEGREES\" checked=\"checked\"");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "10  | -10 | &quot;x from&quot; must be less than &quot;x to&quot;.",
            "5   | 5   | &quot;x from&quot; must be less than &quot;x to&quot;.",
            "abc | 10  | &quot;x from&quot; must be a number between -999999 and 999999",
            "-10 | 1e3 | &quot;x to&quot; must be a number between -999999 and 999999",
            "1   | 1.00001 | The x range must be at least 0.0001 wide.",
    })
    void aBadRangeShowsAMessageAndNoGraph(String from, String to, String message) throws Exception {
        assertThat(page("fn", "x^2", "from", from, "to", to)).contains("role=\"alert\">" + message)
                .doesNotContain("<svg");
    }

    @Test
    void aFunctionWithNoValueInTheRangeSaysSo() throws Exception {
        assertThat(page("fn", "ln(x)", "from", "-10", "to", "-1"))
                .contains("role=\"alert\">The function has no value anywhere between x = -10 and x = -1.</p>")
                .doesNotContain("<svg");
    }

    @Test
    void theLengthLimitApplies() throws Exception {
        String ok = "x+" + "1+".repeat(98) + "11";
        assertThat(ok).hasSize(200);
        assertThat(page("fn", ok)).contains("<svg id=\"graph\"");
        assertThat(page("fn", "x+" + "1+".repeat(99) + "1"))
                .contains("Expression must be 200 characters or fewer.").doesNotContain("<svg");
    }

    @Test
    void typedTextIsShownAsTextNeverAsHtml() throws Exception {
        assertThat(page("fn", "\"><script>alert(1)</script>", "from", "<b>", "to", "\"onmouseover=\"x"))
                .contains("&lt;script&gt;").doesNotContain("<script>", "<b>", "\"onmouseover=\"x\"");
    }
}
