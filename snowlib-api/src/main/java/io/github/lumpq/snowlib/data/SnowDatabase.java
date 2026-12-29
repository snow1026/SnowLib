package io.github.lumpq.snowlib.data;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.config.SnowConfig;
import org.bukkit.plugin.Plugin;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * 서버를 멈추지 않고 쓰는 SQL 저장소입니다. SQLite와 MySQL(MariaDB)을 지원합니다.
 *
 * <pre>{@code
 * SnowDatabase db = SnowDatabase.sqlite(plugin, "shop.db");
 * db.update("CREATE TABLE IF NOT EXISTS shops (name VARCHAR(32) PRIMARY KEY, price INT)");
 * db.update("INSERT INTO shops VALUES (?, ?)", "ruby", 100);
 * db.query("SELECT name FROM shops WHERE price < ?", row -> row.getString(1), 500)
 *         .thenAccept(names -> ...);   // 비동기 스레드에서 실행됨
 * }</pre>
 *
 * <p>모든 작업은 전용 스레드에서 실행되고, SQLite는 요청한 순서대로 처리합니다. 결과를 받은 뒤 월드나 플레이어를 바꾸려면
 * {@link io.github.lumpq.snowlib.scheduler.SnowScheduler}로 알맞은 스레드에 넘기세요. 실패한 작업은 콘솔에도 기록됩니다.
 * 플러그인이 비활성화되면 남은 작업을 마치고 자동으로 닫힙니다.
 */
@SuppressWarnings({"unused", "UnusedReturnValue"})
public interface SnowDatabase extends AutoCloseable {
    /**
     * SQL 결과 한 줄을 값으로 바꿉니다.
     *
     * @param <T> 만들 값의 타입
     */
    @FunctionalInterface
    interface Row<T> {
        /**
         * 현재 줄을 읽습니다. {@code next()}를 호출하지 마세요.
         *
         * @param row 읽을 줄
         * @return 만든 값
         * @throws SQLException 읽을 수 없는 경우
         */
        T read(ResultSet row) throws SQLException;
    }

    /**
     * 하나의 연결로 실행할 작업입니다.
     *
     * @param <T> 결과 타입
     */
    @FunctionalInterface
    interface Work<T> {
        /**
         * 작업을 실행합니다. 연결을 닫지 마세요.
         *
         * @param connection 사용할 연결
         * @return 작업 결과
         * @throws SQLException 실패한 경우; 변경 내용이 모두 취소됨
         */
        T run(Connection connection) throws SQLException;
    }

    /**
     * data folder의 SQLite 파일을 엽니다. 같은 파일을 다시 열면 같은 저장소를 돌려줍니다.
     *
     * @param plugin 저장소를 소유할 플러그인
     * @param file data folder 기준 파일 경로
     * @return 저장소
     */
    static SnowDatabase sqlite(Plugin plugin, String file) { return SnowProvider.get().sqlite(plugin, file); }

    /**
     * MySQL이나 MariaDB에 연결합니다. 실제 연결은 첫 작업에서 만듭니다.
     *
     * @param plugin 저장소를 소유할 플러그인
     * @param host 주소
     * @param port 포트
     * @param database 데이터베이스 이름
     * @param user 사용자
     * @param password 비밀번호
     * @return 저장소
     */
    static SnowDatabase mysql(Plugin plugin, String host, int port, String database, String user, String password) {
        return SnowProvider.get().mysql(plugin, host, port, database, user, password);
    }

    /**
     * 설정에 적힌 저장소를 엽니다. 없는 항목은 기본값으로 채웁니다.
     *
     * <p>{@code type}(sqlite 또는 mysql), {@code file}, {@code host}, {@code port}, {@code database}, {@code user}, {@code password}를 읽습니다.
     *
     * @param config 이미 읽은 설정
     * @param path 설정이 있는 위치 (예: {@code database})
     * @return 저장소
     */
    static SnowDatabase of(SnowConfig config, String path) {
        String base = path + ".";
        if (!config.contains(path)) {
            config.set(base + "type", "sqlite");
            config.set(base + "file", "data.db");
            config.set(base + "host", "localhost");
            config.set(base + "port", 3306);
            config.set(base + "database", "minecraft");
            config.set(base + "user", "root");
            config.set(base + "password", "");
            config.save();
        }
        return config.getString(base + "type", "sqlite").equalsIgnoreCase("mysql")
                ? mysql(config.plugin(), config.getString(base + "host", "localhost"), config.getInt(base + "port", 3306),
                config.getString(base + "database", "minecraft"), config.getString(base + "user", "root"), config.getString(base + "password", ""))
                : sqlite(config.plugin(), config.getString(base + "file", "data.db"));
    }

    /**
     * 내용을 바꾸는 SQL을 실행합니다.
     *
     * @param sql {@code ?}를 쓴 SQL
     * @param args {@code ?}에 순서대로 넣을 값; UUID와 enum은 글로 저장됨
     * @return 바뀐 줄 수
     */
    CompletableFuture<Integer> update(String sql, Object... args);

    /**
     * SQL의 결과를 모두 읽습니다.
     *
     * @param sql {@code ?}를 쓴 SQL
     * @param row 한 줄을 값으로 바꾸는 함수
     * @param args {@code ?}에 순서대로 넣을 값
     * @param <T> 값의 타입
     * @return 읽은 값
     */
    <T> CompletableFuture<List<T>> query(String sql, Row<T> row, Object... args);

    /**
     * SQL의 첫 줄만 읽습니다.
     *
     * @param sql {@code ?}를 쓴 SQL
     * @param row 한 줄을 값으로 바꾸는 함수
     * @param args {@code ?}에 순서대로 넣을 값
     * @param <T> 값의 타입
     * @return 읽은 값; 결과가 없으면 빈 값
     */
    default <T> CompletableFuture<Optional<T>> first(String sql, Row<T> row, Object... args) {
        return query(sql, row, args).thenApply(list -> list.stream().findFirst());
    }

    /**
     * 여러 작업을 하나로 묶어 실행합니다. 중간에 실패하면 모두 취소됩니다.
     *
     * @param work 실행할 작업
     * @param <T> 결과 타입
     * @return 작업 결과
     */
    <T> CompletableFuture<T> transaction(Work<T> work);

    /**
     * MySQL인지 확인합니다. 두 저장소의 SQL 문법이 다를 때 사용하세요.
     *
     * @return MySQL이나 MariaDB면 {@code true}, SQLite면 {@code false}
     */
    boolean isMysql();

    /**
     * 표의 구조를 버전에 맞게 올립니다. 아직 실행하지 않은 단계만 차례로 실행하고 어디까지 했는지 기억합니다.
     *
     * <pre>{@code
     * database.migrate("shop",
     *         "CREATE TABLE shops (id VARCHAR(36) PRIMARY KEY, owner VARCHAR(36))",
     *         "ALTER TABLE shops ADD COLUMN name VARCHAR(40)");   // 다음 버전에서 추가
     * }</pre>
     *
     * <p>이미 배포한 단계는 고치거나 순서를 바꾸지 말고 뒤에 더하세요.
     *
     * @param name 이 플러그인 안에서 겹치지 않는 이름
     * @param steps 모든 단계의 SQL
     * @return 이번에 실행한 단계의 수
     */
    default CompletableFuture<Integer> migrate(String name, String... steps) {
        return update("CREATE TABLE IF NOT EXISTS snowlib_migrations (name VARCHAR(100) PRIMARY KEY, step INT NOT NULL)").thenCompose(ignored -> transaction(connection -> {
            if (isMysql()) lock(connection, "SELECT GET_LOCK('snowlib_migrations', 60)"); // 여러 서버가 함께 켜져도 차례로 함
            try {
                return SnowDatabase.migrate(connection, name, steps);
            } finally {
                if (isMysql()) lock(connection, "SELECT RELEASE_LOCK('snowlib_migrations')");
            }
        }));
    }

    private static void lock(Connection connection, String sql) throws SQLException {
        try (java.sql.Statement statement = connection.createStatement(); ResultSet row = statement.executeQuery(sql)) {
            if (row.next() && row.getInt(1) != 1) throw new SQLException("다른 서버가 표를 바꾸고 있어 기다리다 멈췄습니다.");
        }
    }

    private static int migrate(Connection connection, String name, String[] steps) throws SQLException {
        int done = 0;
        try (java.sql.PreparedStatement find = connection.prepareStatement("SELECT step FROM snowlib_migrations WHERE name = ?")) {
            find.setString(1, name);
            try (ResultSet row = find.executeQuery()) {
                if (row.next()) done = row.getInt(1);
            }
        }
        for (int step = done; step < steps.length; step++) {
            try (java.sql.Statement statement = connection.createStatement()) {
                statement.execute(steps[step]);
            }
            // MySQL은 표를 바꾸면 바로 확정되므로 단계마다 적어 둠
            try (java.sql.PreparedStatement save = connection.prepareStatement("REPLACE INTO snowlib_migrations (name, step) VALUES (?, ?)")) {
                save.setString(1, name);
                save.setInt(2, step + 1);
                save.executeUpdate();
            }
        }
        return Math.max(0, steps.length - done);
    }

    /**
     * 같은 SQL을 여러 값으로 한 번에 실행합니다. 하나라도 실패하면 모두 되돌립니다.
     *
     * @param sql {@code ?}가 있는 SQL
     * @param rows 행마다의 값
     * @return 바뀐 행의 수
     */
    default CompletableFuture<Integer> batch(String sql, java.util.Collection<Object[]> rows) {
        return transaction(connection -> {
            try (java.sql.PreparedStatement statement = connection.prepareStatement(sql)) {
                for (Object[] row : rows) {
                    for (int i = 0; i < row.length; i++) statement.setObject(i + 1, row[i] instanceof java.util.UUID || row[i] instanceof Enum<?> ? row[i].toString() : row[i]);
                    statement.addBatch();
                }
                int total = 0;
                for (int count : statement.executeBatch()) total += Math.max(count, 0);
                return total;
            }
        });
    }

    /** 남은 작업을 마치고 연결을 닫습니다. */
    @Override
    void close();
}
