package com.fatigue;

import com.fatigue.db.DatabaseManager;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * 测试数据库工具类 — 创建 H2 内存数据库并注入到 DatabaseManager。
 *
 * <p>
 * 通过反射设置 DatabaseManager 的私有字段，绕过 AppConfig 单例依赖， 使 Repository 层测试可以在纯 H2
 * 环境下运行。
 * </p>
 */
public class TestDbHelper {

    private static final AtomicInteger DB_COUNTER = new AtomicInteger(0);

    /**
     * 创建一个已初始化的 DatabaseManager（H2 内存数据库，schema 已建好）。 每次调用使用唯一的数据库名，避免测试间互相干扰。
     */
    public static DatabaseManager createTestDatabaseManager() throws Exception {
        String dbName = "testdb_" + DB_COUNTER.incrementAndGet();
        String jdbcUrl = "jdbc:h2:mem:" + dbName + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1";

        HikariConfig hikari = new HikariConfig();
        hikari.setJdbcUrl(jdbcUrl);
        hikari.setUsername("sa");
        hikari.setPassword("");
        hikari.setMaximumPoolSize(3);
        hikari.setMinimumIdle(1);
        hikari.setPoolName("test-pool-" + dbName);
        HikariDataSource ds = new HikariDataSource(hikari);

        // 执行 schema.sql 建表
        try (Connection conn = ds.getConnection(); Statement stmt = conn.createStatement()) {
            String sql = loadSchemaSql();
            String[] statements = sql.split(";");
            for (String s : statements) {
                String trimmed = s.trim();
                if (!trimmed.isEmpty()) {
                    stmt.execute(trimmed);
                }
            }
        }

        // 通过反射注入到 DatabaseManager
        DatabaseManager dbManager = new DatabaseManager();
        Field dsField = DatabaseManager.class.getDeclaredField("dataSource");
        dsField.setAccessible(true);
        dsField.set(dbManager, ds);

        Field initField = DatabaseManager.class.getDeclaredField("initialized");
        initField.setAccessible(true);
        initField.set(dbManager, true);

        Field fbField = DatabaseManager.class.getDeclaredField("usingFallback");
        fbField.setAccessible(true);
        fbField.set(dbManager, true);

        return dbManager;
    }

    /**
     * 关闭 DatabaseManager 内部的连接池。
     */
    public static void shutdown(DatabaseManager dbManager) {
        if (dbManager != null) {
            dbManager.close();
        }
    }

    private static String loadSchemaSql() {
        try (InputStream is = TestDbHelper.class.getResourceAsStream("/sql/schema.sql")) {
            if (is == null)
                throw new RuntimeException("schema.sql not found on classpath");
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                return reader.lines().collect(Collectors.joining("\n"));
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to load schema.sql", e);
        }
    }
}
