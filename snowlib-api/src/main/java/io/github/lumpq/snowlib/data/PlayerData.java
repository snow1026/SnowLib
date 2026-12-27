package io.github.lumpq.snowlib.data;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * 플레이어마다 하나씩 저장하는 데이터입니다. 접속할 때 불러오고, 나갈 때와 정해진 간격마다 저장합니다.
 *
 * <pre>{@code
 * record Stats(int level, int coins) {}
 *
 * PlayerData<Stats> stats = PlayerData.builder(plugin, "stats", Stats.class, () -> new Stats(1, 0)).build();
 *
 * int coins = stats.get(player).coins();
 * stats.update(player, old -> new Stats(old.level(), old.coins() + 10));
 * }</pre>
 *
 * <p>값은 JSON으로 저장합니다. record나 필드가 있는 클래스, 목록, 맵, enum, UUID를 쓸 수 있습니다. 필드를 추가해도 이전 데이터를 읽을 수
 * 있으며 없는 값은 0이나 {@code null}이 됩니다. {@code ItemStack}이나 {@code Location}은 직접 문자열로 바꿔 저장하세요.
 *
 * <p>여러 서버가 같은 MySQL을 쓰면, 프록시로 서버를 옮길 때 이전 서버가 저장하기 전에 불러올 수 있습니다. 돈처럼 여러 서버에서 동시에 바뀌는 값은
 * {@link SnowDatabase#update(String, Object...)}로 직접 바꾸세요.
 *
 * @param <T> 데이터 타입
 */
@SuppressWarnings({"unused", "UnusedReturnValue"})
public interface PlayerData<T> {
    /**
     * 데이터 저장소 builder를 만듭니다.
     *
     * @param plugin 데이터를 소유할 플러그인
     * @param name 영문, 숫자, _로 된 이름; 테이블 이름에 쓰임
     * @param type 데이터 타입
     * @param defaults 처음 접속한 플레이어의 값
     * @param <T> 데이터 타입
     * @return 새 builder
     */
    static <T> Builder<T> builder(Plugin plugin, String name, Class<T> type, Supplier<T> defaults) {
        return new Builder<>(plugin, name, type, defaults);
    }

    /**
     * 접속 중인 플레이어의 데이터를 가져옵니다.
     *
     * @param player 접속 중인 플레이어
     * @return 현재 값
     * @throws IllegalStateException 아직 불러오지 못한 경우 (서버가 켜진 채 플러그인을 다시 켰을 때 잠깐)
     */
    T get(Player player);

    /**
     * 불러와 둔 데이터를 가져옵니다.
     *
     * @param player 플레이어의 UUID
     * @return 현재 값; 접속 중이 아니면 빈 값
     */
    Optional<T> get(UUID player);

    /**
     * 접속 중인 플레이어의 데이터를 바꿉니다. 저장은 나중에 자동으로 합니다.
     *
     * @param player 접속 중인 플레이어
     * @param change 이전 값으로 새 값을 만드는 함수; 직접 수정한 같은 객체를 돌려줘도 됨
     * @return 바뀐 값
     * @throws IllegalStateException 아직 불러오지 못한 경우
     */
    T update(Player player, UnaryOperator<T> change);

    /**
     * 접속하지 않은 플레이어도 포함해 데이터를 읽습니다. 접속 중이면 현재 값을 바로 돌려줍니다.
     *
     * @param player 플레이어의 UUID
     * @return 저장된 값; 저장된 적이 없으면 기본값
     */
    CompletableFuture<T> load(UUID player);

    /**
     * 접속하지 않은 플레이어도 포함해 데이터를 바꾸고 바로 저장합니다.
     *
     * @param player 플레이어의 UUID
     * @param change 이전 값으로 새 값을 만드는 함수
     * @return 저장한 값
     */
    CompletableFuture<T> edit(UUID player, UnaryOperator<T> change);

    /**
     * 접속 중인 플레이어의 데이터 중 바뀐 것을 바로 저장합니다.
     *
     * @return 저장이 끝나면 완료되는 결과
     */
    CompletableFuture<Void> saveAll();

    /**
     * 데이터 저장소 builder입니다.
     *
     * @param <T> 데이터 타입
     */
    final class Builder<T> {
        private final Plugin plugin;
        private final String name;
        private final Class<T> type;
        private final Supplier<T> defaults;
        private SnowDatabase database;
        private Duration autoSave = Duration.ofMinutes(5);
        private Function<T, String> writer;
        private Function<String, T> reader;

        private Builder(Plugin plugin, String name, Class<T> type, Supplier<T> defaults) {
            this.plugin = plugin;
            this.name = name;
            this.type = type;
            this.defaults = defaults;
        }

        /**
         * 저장할 곳을 지정합니다. 지정하지 않으면 플러그인 폴더의 {@code data.db}를 사용합니다.
         *
         * @param value 저장소
         * @return fluent builder
         */
        public Builder<T> database(SnowDatabase value) {
            database = value;
            return this;
        }

        /**
         * 자동 저장 간격을 지정합니다. 바뀐 데이터만 저장하며 기본값은 5분입니다.
         *
         * @param interval 간격
         * @return fluent builder
         */
        public Builder<T> autoSave(Duration interval) {
            autoSave = interval;
            return this;
        }

        /**
         * JSON 대신 직접 만든 형식으로 저장합니다.
         *
         * @param writer 값을 글로 바꾸는 함수
         * @param reader 글을 값으로 바꾸는 함수
         * @return fluent builder
         */
        public Builder<T> format(Function<T, String> writer, Function<String, T> reader) {
            this.writer = writer;
            this.reader = reader;
            return this;
        }

        /**
         * 데이터 저장소를 만듭니다. {@code onEnable()}에서 호출하세요.
         *
         * @return 데이터 저장소
         * @throws IllegalArgumentException 이름에 사용할 수 없는 문자가 있는 경우
         */
        public PlayerData<T> build() {
            return SnowProvider.get().playerData(plugin, name, type, defaults,
                    database != null ? database : SnowDatabase.sqlite(plugin, "data.db"), autoSave, writer, reader);
        }
    }
}
