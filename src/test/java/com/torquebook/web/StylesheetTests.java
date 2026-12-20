package com.torquebook.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;

/** The one stylesheet: served without a login, linked from every page, and free of outside content. */
@SpringBootTest
@AutoConfigureMockMvc
class StylesheetTests {

    @Autowired MockMvc mvc;

    @Test
    void theStylesheetIsServedWithoutALogin() throws Exception {
        mvc.perform(get("/css/app.css")).andExpect(status().isOk())
                .andExpect(content().string(containsString("--accent")));
        mvc.perform(get("/login")).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/css/app.css\"")));
    }

    @Test
    void onlyTheStylesheetFolderIsPublic() throws Exception {
        mvc.perform(get("/css/../dashboard")).andExpect(status().is4xxClientError());
        mvc.perform(get("/dashboard")).andExpect(status().is3xxRedirection());
    }

    @Test
    @WithUserDetails("demo.admin")
    void aLoggedInPageLinksTheStylesheetAndHasTheNavigationBar() throws Exception {
        mvc.perform(get("/dashboard")).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/css/app.css\"")))
                .andExpect(content().string(containsString("id=\"app-nav\"")))
                .andExpect(content().string(containsString("name=\"viewport\"")));
    }

    @Test
    @WithUserDetails("demo.admin")
    void theMenuMarksThePageYouAreOnAndOnlyThatOne() throws Exception {
        String tasks = mvc.perform(get("/tasks")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(tasks).contains("<a href=\"/tasks\" aria-current=\"page\">Tasks</a>");
        assertThat(tasks.split("aria-current=", -1)).hasSize(2);

        // "/tasks/mine" starts with "/tasks", but it is its own menu entry.
        String mine = mvc.perform(get("/tasks/mine")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(mine).contains("<a href=\"/tasks/mine\" aria-current=\"page\">My tasks</a>");
        assertThat(mine.split("aria-current=", -1)).hasSize(2);

        // A page deeper inside a section still marks the section.
        mvc.perform(get("/admin/users/new")).andExpect(status().isOk())
                .andExpect(content().string(containsString("<a href=\"/admin/users\" aria-current=\"page\">Users</a>")));
    }

    @Test
    @WithUserDetails("demo.admin")
    void pagesHaveAMainRegionASkipLinkSummaryTilesAndStatusBadges() throws Exception {
        mvc.perform(get("/dashboard")).andExpect(status().isOk())
                .andExpect(content().string(containsString("<main id=\"main\">")))
                .andExpect(content().string(containsString("<a class=\"skip\" href=\"#main\">Skip to content</a>")))
                .andExpect(content().string(containsString("<span class=\"stat-label\">Overdue</span>")))
                .andExpect(content().string(containsString("href=\"/tasks?show=overdue\"")));
        mvc.perform(get("/equipment")).andExpect(status().isOk())
                .andExpect(content().string(containsString("<span class=\"badge badge-active\">Active</span>")));
        mvc.perform(get("/tasks")).andExpect(status().isOk())
                .andExpect(content().string(containsString("<span class=\"badge badge-open\">Open</span>")));
    }

    @Test
    void everyPageWithTheMenuHasAMainRegion() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/resources/templates"))) {
            for (Path page : files.filter(p -> p.toString().endsWith(".html")).toList()) {
                String html = Files.readString(page);
                if (html.contains("th:replace=\"~{fragments :: nav}\"")) {
                    assertThat(html).as(page.toString()).contains("<main id=\"main\">").contains("</main>");
                }
            }
        }
    }

    /** A screen reader chooses its pronunciation from the page's declared language. */
    @Test
    void everyTemplateDeclaresItsLanguage() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/resources/templates"))) {
            List<Path> pages = files.filter(p -> p.toString().endsWith(".html")).toList();
            assertThat(pages).hasSizeGreaterThan(25);
            for (Path page : pages) {
                assertThat(Files.readString(page)).as(page.toString()).contains("<html lang=\"en\"");
            }
        }
    }

    @Test
    void everyTemplateLinksTheStylesheetAndNoneUsesInlineStylesOrScripts() throws IOException {
        try (Stream<Path> files = Files.walk(Path.of("src/main/resources/templates"))) {
            List<Path> pages = files.filter(p -> p.toString().endsWith(".html"))
                    .filter(p -> !p.getFileName().toString().equals("fragments.html")).toList();
            assertThat(pages).hasSizeGreaterThan(25);
            for (Path page : pages) {
                String html = Files.readString(page);
                assertThat(html).as(page.toString()).contains("th:href=\"@{/css/app.css}\"");
                assertThat(html).as(page.toString()).doesNotContain(" style=\"").doesNotContain("<script").doesNotContain("onclick=");
            }
        }
    }

    @Test
    void theStylesheetLoadsNothingFromOtherSites() throws IOException {
        String css = Files.readString(Path.of("src/main/resources/static/css/app.css"));
        assertThat(css).doesNotContain("http://").doesNotContain("https://").doesNotContain("@import").doesNotContain("url(");
    }

    /**
     * Guard for the error of 2026-12-13 (docs/ERRORS.md): half of a comment was left in the
     * stylesheet. A browser does not report that; it silently drops the rule that follows.
     * With the comments taken out, no comment marker and no unpaired brace may remain.
     */
    @Test
    void everyCommentAndEveryBraceInTheStylesheetIsClosed() throws IOException {
        String css = Files.readString(Path.of("src/main/resources/static/css/app.css"));
        String withoutComments = css.replaceAll("(?s)/\\*.*?\\*/", "");
        assertThat(withoutComments).doesNotContain("/*").doesNotContain("*/");
        int depth = 0;
        for (char c : withoutComments.toCharArray()) {
            if (c == '{') depth++;
            if (c == '}') depth--;
            assertThat(depth).as("a '}' with no '{' before it").isNotNegative();
        }
        assertThat(depth).as("every '{' has its '}'").isZero();
    }
}
