package io.github.lumpq.snowlib.core.data;

import io.github.lumpq.snowlib.core.perf.PerfImpl;
import io.github.lumpq.snowlib.perf.Perf;
import io.github.lumpq.snowlib.data.SnowDatabase;
import org.bukkit.plugin.Plugin;

import java.sql.Connection;
import java.sql.Driver;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.logging.Level;

/** 스레드마다 연결을 하나씩 가짐. SQLite는 스레드가 하나라 요청한 순서대로 처리됨 */
public final class SqlDatabase implements SnowDatabase {
    private static final long CHECK_AFTER = 30_000; // 이만큼 쉰 연결은 쓰기 전에 살아 있는지 확인함

    private static final class Slot {
        Connection connection;
        long used;
    }

    private final Plugin plugin;
    private final String driver;
    private final String url;
    private final Properties properties;
    private final boolean mysql;
    private final ExecutorService executor;
    private final ThreadLocal<Slot> slots = ThreadLocal.withInitial(Slot::new);
    private final Set<Connection> open = ConcurrentHashMap.newKeySet();

    private SqlDatabase(Plugin plugin, String driver, String url, Properties properties, boolean mysql, int threads) {
        this.plugin = plugin;
        this.driver = driver;
        this.url = url;
        this.properties = properties;
        this.mysql = mysql;
        this.executor = Executors.newFixedThreadPool(threads, task -> {
            Thread thread = new Thread(task, plugin.getName() + " 저장소");
            thread.setDaemon(true); // 응답 없는 저장소가 서버 종료를 막지 않게 함. close()에서 기다림
            return thread;
        });
    }

    public static SqlDatabase sqlite(Plugin plugin, String path) {
        return new SqlDatabase(plugin, "org.sqlite.JDBC", "jdbc:sqlite:" + path, new Properties(), false, 1);
    }

    public static SqlDatabase mysql(Plugin plugin, String host, int port, String database, String user, String password) {
        Properties properties = new Properties();
        properties.setProperty("user", user);
        properties.setProperty("password", password);
        properties.setProperty("connectTimeout", "10000");
        properties.setProperty("socketTimeout", "30000");
        properties.setProperty("characterEncoding", "UTF-8");
        return new SqlDatabase(plugin, "com.mysql.cj.jdbc.Driver", "jdbc:mysql://" + host + ":" + port + "/" + database, properties, true, 4);
    }

    @Override
    public boolean isMysql() { return mysql; }

    // ---- 작업 ----
    @Override
    public CompletableFuture<Integer> update(String sql, Object... args) {
        return submit(sql, connection -> {
            try (PreparedStatement statement = prepare(connection, sql, args)) {
                return statement.executeUpdate();
            }
        });
    }

    @Override
    public <T> CompletableFuture<List<T>> query(String sql, Row<T> row, Object... args) {
        return submit(sql, connection -> {
            try (PreparedStatement statement = prepare(connection, sql, args); ResultSet rows = statement.executeQuery()) {
                List<T> result = new ArrayList<>();
                while (rows.next()) result.add(row.read(rows));
                return result;
            }
        });
    }

    @Override
    public <T> CompletableFuture<T> transaction(Work<T> work) {
        return submit("transaction", connection -> {
            connection.setAutoCommit(false);
            try {
                T result = work.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            } catch (Error e) { // 그대로 두면 아래에서 절반만 저장됨
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        });
    }

    private <T> CompletableFuture<T> submit(String sql, Work<T> work) {
        CompletableFuture<T> result = new CompletableFuture<>();
        try {
            executor.execute(() -> {
                try (Perf.Span ignored = PerfImpl.on() ? PerfImpl.span("database", plugin.getName() + " " + (sql.length() > 60 ? sql.substring(0, 60) + "…" : sql)) : null) {
                    result.complete(work.run(connection()));
                } catch (Throwable e) {
                    // 결과를 확인하지 않는 코드에서도 실패를 알 수 있게 함. 값에는 비밀이 있을 수 있어 적지 않음
                    plugin.getLogger().log(Level.WARNING, "저장소 작업 실패: " + sql, e);
                    result.completeExceptionally(e);
                }
            });
        } catch (RejectedExecutionException e) {
            result.completeExceptionally(new IllegalStateException("이미 닫힌 저장소입니다.", e));
        }
        return result;
    }

    private static PreparedStatement prepare(Connection connection, String sql, Object... args) throws SQLException {
        PreparedStatement statement = connection.prepareStatement(sql);
        for (int i = 0; i < args.length; i++) {
            Object value = args[i];
            statement.setObject(i + 1, value instanceof UUID || value instanceof Enum<?> ? value.toString() : value);
        }
        return statement;
    }

    // ---- 연결 ----
    private Connection connection() throws SQLException {
        Slot slot = slots.get();
        long now = System.currentTimeMillis();
        if (slot.connection != null && (slot.connection.isClosed() || now - slot.used > CHECK_AFTER && !slot.connection.isValid(3))) {
            open.remove(slot.connection);
            close(slot.connection);
            slot.connection = null;
        }
        if (slot.connection == null) {
            slot.connection = connect();
            open.add(slot.connection);
        }
        slot.used = now;
        return slot.connection;
    }

    /** DriverManager는 플러그인의 클래스 로더에서 서버에 든 드라이버를 찾지 못할 수 있어 직접 만듦 */
    private Connection connect() throws SQLException {
        Connection connection;
        try {
            connection = ((Driver) Class.forName(driver).getDeclaredConstructor().newInstance()).connect(url, properties);
        } catch (ReflectiveOperationException e) {
            throw new SQLException("서버에 " + (mysql ? "MySQL" : "SQLite") + " 드라이버가 없습니다: " + driver, e);
        }
        if (connection == null) throw new SQLException("연결 주소가 잘못되었습니다: " + url);
        if (!mysql) {
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA journal_mode = WAL");
                statement.execute("PRAGMA busy_timeout = 10000");
                statement.execute("PRAGMA foreign_keys = ON");
            }
        }
        return connection;
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(20, TimeUnit.SECONDS)) {
                plugin.getLogger().severe("저장소 작업이 20초 안에 끝나지 않아 " + executor.shutdownNow().size() + "개를 버립니다.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        open.forEach(SqlDatabase::close);
        open.clear();
    }

    private static void close(Connection connection) {
        try {
            connection.close();
        } catch (SQLException ignored) {
            // 이미 끊어진 연결
        }
    }
}
