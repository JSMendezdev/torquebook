package com.torquebook.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The checks Claude made by hand in a browser on 2026-12-13, as tests: the graph drawing is
 * really styled, its colours follow light and dark mode, and it shrinks to fit a phone.
 * (The tests for the login wrench were removed with the wrench on 2026-12-18.)
 *
 * A test cannot open a browser, so it does the next best thing: it reads the stylesheet the
 * way a browser does. A browser throws away any rule whose selector it cannot read and says
 * nothing; {@link #liveRules} does the same, and the tests then ask only about the rules
 * that survive. What stays out of reach is taste: whether a drawing looks good.
 */
@SpringBootTest
@AutoConfigureMockMvc
class DrawingStyleTests {

    private static final Path STYLESHEET = Path.of("src/main/resources/static/css/app.css");
    /** What a selector in this project is made of. Anything else, and a browser may drop the rule. */
    private static final Pattern SELECTOR = Pattern.compile("[A-Za-z0-9_.#:>+~*\\-\\[\\]=\"() ]+");

    @Autowired MockMvc mvc;

    /** selector -> its declarations, for every rule a browser would keep. */
    private Map<String, String> rules;

    @BeforeEach
    void readTheStylesheet() throws IOException {
        rules = liveRules(Files.readString(STYLESHEET));
    }

    // ---- the drawings are styled -------------------------------------------------------------

    @Test
    @WithUserDetails("demo.tech")
    void everyPartOfTheGraphHasARuleTheBrowserKeeps() throws Exception {
        String page = mvc.perform(get("/calculator/graph").param("fn", "x^2")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String svg = between(page, "<svg id=\"graph\"", "<p id=\"graph-summary\"");
        Set<String> classes = classesIn(svg);
        assertThat(classes).contains("graph", "grid", "axis", "curve", "frame");
        // the two kinds of label are told apart for the tests only; both are styled by ".graph text"
        classes.removeAll(Set.of("x-label", "y-label"));
        assertThat(rules).containsKey(".graph text");
        for (String name : classes) {
            assertThat(hasRuleFor(name)).as("the stylesheet has a working rule for class '" + name + "'").isTrue();
        }
        // the error of 2026-12-13 took exactly these away: the picture's width limit and background
        assertThat(rules.get(".graph")).contains("width: 100%", "max-width:", "height: auto", "background:");
        // without "fill: none" a browser paints the area under the curve black
        assertThat(rules.get(".graph .curve")).contains("fill: none", "stroke:");
    }

    // ---- light mode and dark mode ------------------------------------------------------------

    @Test
    void everyColourNameThatIsUsedIsDefinedForLightAndForDark() throws IOException {
        String css = Files.readString(STYLESHEET).replaceAll("(?s)/\\*.*?\\*/", "");
        Set<String> used = new TreeSet<>();
        Matcher use = Pattern.compile("var\\((--[a-z0-9-]+)\\)").matcher(css);
        while (use.find()) used.add(use.group(1));

        String light = between(css, ":root {", "}");
        String dark = between(css, "@media (prefers-color-scheme: dark)", "}\n}");
        assertThat(used).isNotEmpty();
        for (String name : used) {
            assertThat(light).as(name + " is defined for light mode").contains(name + ":");
            // A size (such as --radius: 8px) is the same in both modes; only a colour needs a dark value.
            boolean isColour = Pattern.compile(Pattern.quote(name) + ": #").matcher(light).find();
            if (isColour) {
                assertThat(dark).as(name + " is defined for dark mode").contains(name + ":");
            }
        }
    }

    @Test
    void theDrawingsTakeTheirColoursFromTheModeNotFromFixedValues() {
        // These parts sit on the page background, so a fixed colour would vanish in one of the modes.
        for (String selector : new String[] {".graph", ".graph .grid", ".graph .axis", ".graph .frame", ".graph .curve", ".graph text"}) {
            assertThat(rules).containsKey(selector);
            assertThat(rules.get(selector)).as(selector).contains("var(--").doesNotContain("#");
        }
    }

    // ---- a phone -----------------------------------------------------------------------------

    @Test
    void theGraphShrinksToTheScreen() {
        assertThat(rules.get(".graph")).contains("width: 100%", "height: auto").doesNotContain("min-width");
    }

    // ---- the reader itself is checked too: it must drop what a browser drops -------------------

    @Test
    void theReaderDropsARuleWithAnUnreadableSelectorJustAsABrowserDoes() {
        Map<String, String> live = liveRules("""
                .a { color: red; }
                 loose words left from half a comment) ---- */
                .b { color: red; }
                .c, .d { color: red; }
                @media (max-width: 48rem) { .e { color: red; } }
                """);
        assertThat(live).containsOnlyKeys(".a", ".c", ".d", ".e");
    }

    // ---- helpers -----------------------------------------------------------------------------

    /**
     * Reads a stylesheet as a browser does: comments out, then one rule at a time. A rule is
     * kept only if every selector in front of its "{" is readable. Rules inside "@media" are
     * read the same way. Later rules for the same selector are added to the earlier ones.
     */
    static Map<String, String> liveRules(String css) {
        Map<String, String> live = new LinkedHashMap<>();
        read(css.replaceAll("(?s)/\\*.*?\\*/", ""), live);
        return live;
    }

    private static void read(String css, Map<String, String> live) {
        int at = 0;
        while (true) {
            int open = css.indexOf('{', at);
            if (open < 0) return;
            int close = matchingBrace(css, open);
            if (close < 0) return; // an unclosed block swallows the rest of the file
            String prelude = css.substring(at, open).strip();
            String body = css.substring(open + 1, close);
            if (prelude.startsWith("@media")) {
                read(body, live);
            } else if (!prelude.startsWith("@")) {
                String[] selectors = prelude.split(",");
                boolean readable = true;
                for (String selector : selectors) {
                    readable &= SELECTOR.matcher(selector.strip()).matches();
                }
                if (readable) {
                    for (String selector : selectors) {
                        live.merge(selector.strip().replaceAll("\\s+", " "), body.strip(), (a, b) -> a + " " + b);
                    }
                }
            }
            at = close + 1;
        }
    }

    private static int matchingBrace(String css, int open) {
        int depth = 0;
        for (int i = open; i < css.length(); i++) {
            if (css.charAt(i) == '{') depth++;
            if (css.charAt(i) == '}' && --depth == 0) return i;
        }
        return -1;
    }

    /** True if some kept rule names this class, for example ".curve" in ".graph .curve". */
    private boolean hasRuleFor(String className) {
        Pattern whole = Pattern.compile("\\." + Pattern.quote(className) + "(?![A-Za-z0-9_-])");
        return rules.keySet().stream().anyMatch(selector -> whole.matcher(selector).find());
    }

    private static Set<String> classesIn(String html) {
        Set<String> names = new TreeSet<>();
        Matcher m = Pattern.compile("class=\"([^\"]+)\"").matcher(html);
        while (m.find()) names.addAll(Set.of(m.group(1).strip().split("\\s+")));
        return names;
    }

    /** The text from {@code start} up to the first of the {@code ends} that occurs after it. */
    private static String between(String text, String start, String... ends) {
        int from = text.indexOf(start);
        assertThat(from).as("'" + start + "' is in the text").isNotNegative();
        int to = -1;
        for (String end : ends) {
            int found = text.indexOf(end, from + start.length());
            if (found >= 0 && (to < 0 || found < to)) to = found;
        }
        assertThat(to).as("the end of the block that starts with '" + start + "'").isPositive();
        return text.substring(from, to);
    }
}
