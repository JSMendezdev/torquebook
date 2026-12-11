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
}
