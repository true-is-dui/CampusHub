package com.campushub.integration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfEnvironmentVariable(named = "CAMPUSHUB_TEST_DB_URL", matches = ".+")
class RewardSchemaMigrationTest {
    private Connection connection;
    private String table;

    @BeforeEach
    void createLegacyRewardTable() throws Exception {
        connection = DriverManager.getConnection(System.getenv("CAMPUSHUB_TEST_DB_URL"),
                System.getenv("CAMPUSHUB_TEST_DB_USERNAME"), System.getenv("CAMPUSHUB_TEST_DB_PASSWORD"));
        table = "reward_migration_" + UUID.randomUUID().toString().substring(0, 8);
        execute("CREATE TABLE " + table + " (reward_type VARCHAR(10) NOT NULL, reward_amount DECIMAL(10,2),"
                + " CONSTRAINT chk_" + table + "_reward_amount CHECK ("
                + "(reward_type = 'PAID' AND reward_amount BETWEEN 1.00 AND 200.00)"
                + " OR (reward_type = 'UNPAID' AND reward_amount IS NULL)))");
    }

    @AfterEach
    void dropFixtureTable() throws SQLException {
        try {
            if (table != null) execute("DROP TABLE IF EXISTS " + table);
        } finally {
            if (connection != null) connection.close();
        }
    }

    @Test
    void integerRewardsAndNullsSurviveMigration() throws Exception {
        execute("INSERT INTO " + table + " VALUES ('PAID', 1.00), ('PAID', 200.00), ('UNPAID', NULL)");
        migrate();
        assertThat(columnType()).isEqualTo("int");
        try (var statement = connection.createStatement();
             var result = statement.executeQuery("SELECT COUNT(*), SUM(reward_amount), "
                     + "SUM(reward_amount IS NULL) FROM " + table)) {
            result.next();
            assertThat(result.getInt(1)).isEqualTo(3);
            assertThat(result.getInt(2)).isEqualTo(201);
            assertThat(result.getInt(3)).isEqualTo(1);
        }
        assertThatThrownBy(() -> execute("INSERT INTO " + table + " VALUES ('PAID', 201)"))
                .isInstanceOf(SQLException.class);
    }

    @Test
    void fractionalRewardsStopMigrationWithoutRoundingStoredValues() throws Exception {
        execute("INSERT INTO " + table + " VALUES ('PAID', 20.50)");
        assertThatThrownBy(this::migrate).isInstanceOf(SQLException.class);
        assertThat(columnType()).isEqualTo("decimal(10,2)");
        try (var statement = connection.createStatement();
             var result = statement.executeQuery("SELECT reward_amount FROM " + table)) {
            result.next();
            assertThat(result.getString(1)).isEqualTo("20.50");
        }
    }

    private void migrate() throws Exception {
        String sql = Files.readString(Path.of("../deploy/migrations/20261203-integer-pickup-reward.sql"))
                .replace("pickup_requests", table)
                .replace("chk_pickup_reward_integral", "chk_" + table + "_integral");
        for (String statement : sql.split(";")) {
            if (!statement.isBlank()) execute(statement);
        }
    }

    private String columnType() throws SQLException {
        try (var statement = connection.createStatement();
             var result = statement.executeQuery("SHOW COLUMNS FROM " + table + " LIKE 'reward_amount'")) {
            result.next();
            return result.getString("Type");
        }
    }

    private void execute(String sql) throws SQLException {
        try (var statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }
}
