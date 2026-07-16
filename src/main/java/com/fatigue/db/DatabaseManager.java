package com.fatigue.db;

import com.fatigue.config.AppConfig;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.stream.Collectors;

/**
 * 数据库管理器 - HikariCP 连接池初始化与生命周期管理
 *
 * <p>支持 PostgreSQL 主数据库和 H2 内存数据库降级方案。
 * 当 PostgreSQL 连接失败时，自动降级到 H2 内存数据库。</p>
 *
 * <p>使用方式：
 * <pre>
 * DatabaseManager.getInstance().init();
 * try (Connection conn = DatabaseManager.getInstance().getConnection()) {
 *     // 使用连接
 * }
 * DatabaseManager.getInstance().close();
 * </pre>
 */
public class DatabaseManager {

    private static DatabaseManager instance;

    private HikariDataSource dataSource;
    private boolean initialized = false;
    private boolean usingFallback = false;

    private DatabaseManager() {}

    /**
     * 获取单例实例。
     */
    public static synchronized DatabaseManager getInstance() {
        if (instance == null) {
            instance = new DatabaseManager();
        }
        return instance;
    }

    /**
     * 初始化数据库连接池。
     * 优先使用 PostgreSQL，失败时降级到 H2 内存数据库。
     */
    public synchronized void init() {
        if (initialized) {
            return;
        }

        AppConfig config = AppConfig.getInstance();

        // 检查数据库是否启用
        if (!config.isDatabaseEnabled()) {
            System.out.println("[DatabaseManager] 数据库已禁用，跳过初始化");
            return;
        }

        try {
            // 尝试 PostgreSQL
            dataSource = createPostgresDataSource(config);
            // 测试连接
            try (Connection conn = dataSource.getConnection()) {
                System.out.println("[DatabaseManager] PostgreSQL 连接成功");
            }
            initialized = true; // 先标记，让 initSchema() 内的 getConnection() 可用
            usingFallback = false;
            initSchema();
            System.out.println("[DatabaseManager] 数据库初始化完成 (PostgreSQL)");
        } catch (Exception e) {
            System.err.println("[DatabaseManager] PostgreSQL 连接失败: " + e.getMessage());
            System.out.println("[DatabaseManager] 尝试降级到 H2 内存数据库...");
            initialized = false;

            try {
                // 降级到 H2
                if (dataSource != null) {
                    dataSource.close();
                }
                dataSource = createH2DataSource(config);
                try (Connection conn = dataSource.getConnection()) {
                    System.out.println("[DatabaseManager] H2 内存数据库连接成功");
                }
                initialized = true; // 先标记
                usingFallback = true;
                initSchema();
                System.out.println("[DatabaseManager] 数据库初始化完成 (H2 降级模式)");
            } catch (Exception h2Ex) {
                System.err.println("[DatabaseManager] H2 降级也失败: " + h2Ex.getMessage());
                System.err.println("[DatabaseManager] 数据库功能将不可用");
                initialized = false;
            }
        }
    }

    /**
     * 获取数据库连接。
     *
     * @return JDBC 连接（使用完毕后必须 close）
     * @throws SQLException 获取连接失败时抛出
     */
    public Connection getConnection() throws SQLException {
        if (!initialized || dataSource == null) {
            throw new SQLException("数据库未初始化或已关闭");
        }
        return dataSource.getConnection();
    }

    /**
     * 数据库是否已初始化。
     */
    public boolean isInitialized() {
        return initialized;
    }

    /**
     * 是否正在使用降级数据库（H2）。
     */
    public boolean isUsingFallback() {
        return usingFallback;
    }

    /**
     * 关闭连接池，释放资源。
     */
    public synchronized void close() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
            System.out.println("[DatabaseManager] 连接池已关闭");
        }
        initialized = false;
    }

    /**
     * 执行建表 SQL 脚本。
     */
    private void initSchema() {
        String sql = loadSchemaSql();
        if (sql == null || sql.isEmpty()) {
            System.err.println("[DatabaseManager] 未找到 schema.sql，跳过建表");
            return;
        }

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            // 按分号分割，逐条执行（兼容 H2 和 PostgreSQL）
            String[] statements = sql.split(";");
            for (String s : statements) {
                String trimmed = s.trim();
                if (!trimmed.isEmpty()) {
                    stmt.execute(trimmed);
                }
            }
            System.out.println("[DatabaseManager] 数据库表结构初始化完成");
        } catch (SQLException e) {
            System.err.println("[DatabaseManager] 建表失败: " + e.getMessage());
        }
    }

    /**
     * 从 classpath 加载 schema.sql。
     */
    private String loadSchemaSql() {
        try (InputStream is = getClass().getResourceAsStream("/sql/schema.sql")) {
            if (is == null) return null;
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                return reader.lines().collect(Collectors.joining("\n"));
            }
        } catch (Exception e) {
            System.err.println("[DatabaseManager] 加载 schema.sql 失败: " + e.getMessage());
            return null;
        }
    }

    /**
     * 创建 PostgreSQL 数据源。
     */
    private HikariDataSource createPostgresDataSource(AppConfig config) {
        HikariConfig hikari = new HikariConfig();
        hikari.setJdbcUrl(config.getDatabaseUrl());
        hikari.setUsername(config.getDatabaseUser());
        hikari.setPassword(config.getDatabasePassword());
        hikari.setMaximumPoolSize(config.getDatabaseMaxPoolSize());
        hikari.setMinimumIdle(1);
        hikari.setConnectionTimeout(5000); // 5秒连接超时
        hikari.setIdleTimeout(60000);      // 1分钟空闲超时
        hikari.setMaxLifetime(600000);     // 10分钟最大生命周期
        hikari.setPoolName("fatigue-pg-pool");
        return new HikariDataSource(hikari);
    }

    /**
     * 创建 H2 内存数据源（降级方案）。
     */
    private HikariDataSource createH2DataSource(AppConfig config) {
        HikariConfig hikari = new HikariConfig();
        String fallbackUrl = config.getDatabaseFallbackUrl();
        if (fallbackUrl == null || fallbackUrl.isEmpty()) {
            fallbackUrl = "jdbc:h2:mem:fatigue;MODE=PostgreSQL";
        }
        hikari.setJdbcUrl(fallbackUrl);
        hikari.setUsername("sa");
        hikari.setPassword("");
        hikari.setMaximumPoolSize(3);
        hikari.setMinimumIdle(1);
        hikari.setConnectionTimeout(3000);
        hikari.setPoolName("fatigue-h2-pool");
        return new HikariDataSource(hikari);
    }
}
