package com.torquebook.org;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Reads the database's own catalog to prove the indexes needed at 300-1000 users exist under
 * their declared names (H2 would add unnamed ones for foreign keys; PostgreSQL would not).
 */
@SpringBootTest
class OrgIndexTests {

    @Autowired JdbcTemplate jdbc;

    private List<String> indexesStartingWith(String table, String column) {
        return jdbc.queryForList(
                "SELECT INDEX_NAME FROM INFORMATION_SCHEMA.INDEX_COLUMNS"
                        + " WHERE TABLE_NAME = ? AND COLUMN_NAME = ? AND ORDINAL_POSITION = 1",
                String.class, table, column);
    }

    @ParameterizedTest
    @CsvSource({
        "APP_USER, BUSINESS_ID, IDX_APP_USER_BUSINESS",
        "APP_USER, DEPARTMENT_ID, IDX_APP_USER_DEPARTMENT",
        "APP_USER, WORK_CENTER_ID, IDX_APP_USER_WORK_CENTER",
        "WORK_CENTER, DEPARTMENT_ID, IDX_WORK_CENTER_DEPARTMENT"
    })
    void foreignKeyHasItsDeclaredIndex(String table, String column, String indexName) {
        assertThat(indexesStartingWith(table, column)).contains(indexName);
    }

    @ParameterizedTest
    @CsvSource({
        "DEPARTMENT, UK_DEPARTMENT_BUSINESS_NAME",
        "WORK_CENTER, UK_WORK_CENTER_BUSINESS_NAME"
    })
    void businessIdLeadsTheUniqueNameIndex(String table, String indexPrefix) {
        assertThat(indexesStartingWith(table, "BUSINESS_ID")).anyMatch(n -> n.startsWith(indexPrefix));
    }
}
