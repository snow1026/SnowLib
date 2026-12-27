package io.github.lumpq.snowlib.input;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * 여러 값을 한 화면에서 입력받는 폼입니다.
 *
 * <pre>{@code
 * SnowForm.of(plugin, "<gold>길드 만들기")
 *         .text("name", "이름", "", 16)
 *         .number("size", "최대 인원", 5, 50, 5, 20)
 *         .toggle("open", "누구나 가입", true)
 *         .validate(result -> result.text("name").isBlank() ? "이름을 입력하세요" : null)
 *         .open(player)
 *         .thenAccept(result -> result.ifPresent(values -> create(player, values.text("name"))));
 * }</pre>
 *
 * <p>Paper와 Folia 1.21.7 이상에서는 Dialog 화면을 열고, 그 외 서버에서는 채팅으로 하나씩 물어봅니다. 결과는 플레이어를 소유한 스레드에서
 * 전달되며, 닫거나 시간이 지나거나 나가면 빈 값입니다.
 */
@SuppressWarnings("unused")
public final class SnowForm {
    /** 입력 항목 하나입니다. */
    public sealed interface Field {
        /** {@return 결과에서 값을 찾을 이름} */
        String key();

        /** {@return 항목 앞에 보이는 글(MiniMessage)} */
        String label();
    }

    /**
     * 글 입력 항목입니다.
     *
     * @param key 결과에서 값을 찾을 이름
     * @param label 항목 앞에 보이는 글
     * @param initial 처음 값
     * @param maxLength 최대 글자 수
     */
    public record Text(String key, String label, String initial, int maxLength) implements Field {}

    /**
     * 숫자 입력 항목입니다.
     *
     * @param key 결과에서 값을 찾을 이름
     * @param label 항목 앞에 보이는 글
     * @param min 최솟값
     * @param max 최댓값
     * @param step 간격
     * @param initial 처음 값
     */
    public record Number(String key, String label, double min, double max, double step, double initial) implements Field {}

    /**
     * 켜고 끄는 항목입니다.
     *
     * @param key 결과에서 값을 찾을 이름
     * @param label 항목 앞에 보이는 글
     * @param initial 처음 값
     */
    public record Toggle(String key, String label, boolean initial) implements Field {}

    /**
     * 하나를 고르는 항목입니다.
     *
     * @param key 결과에서 값을 찾을 이름
     * @param label 항목 앞에 보이는 글
     * @param options 결과로 받을 값과 화면에 보이는 글
     */
    public record Choice(String key, String label, Map<String, String> options) implements Field {}

    private final Plugin plugin;
    private final String title;
    private final List<String> body = new ArrayList<>();
    private final Map<String, Field> fields = new LinkedHashMap<>();
    private Function<FormResult, String> validator = result -> null;
    private Duration timeout = Duration.ofMinutes(5);
    private String submit = "확인";
    private String cancel = "취소";

    private SnowForm(Plugin plugin, String title) {
        this.plugin = plugin;
        this.title = title;
    }

    /**
     * 새 폼을 만듭니다.
     *
     * @param plugin 폼을 여는 플러그인
     * @param title 제목(MiniMessage)
     * @return 새 폼
     */
    public static SnowForm of(Plugin plugin, String title) { return new SnowForm(plugin, title); }

    /**
     * 항목 위에 보여 줄 설명을 추가합니다.
     *
     * @param lines 설명(MiniMessage)
     * @return 이 폼
     */
    public SnowForm body(String... lines) {
        body.addAll(List.of(lines));
        return this;
    }

    /**
     * 글 입력 항목을 추가합니다.
     *
     * @param key 영문, 숫자, _로 된 이름
     * @param label 항목 앞에 보이는 글
     * @param initial 처음 값
     * @param maxLength 최대 글자 수
     * @return 이 폼
     */
    public SnowForm text(String key, String label, String initial, int maxLength) { return add(new Text(key, label, initial, maxLength)); }

    /**
     * 숫자 입력 항목을 추가합니다. Dialog에서는 막대로 표시됩니다.
     *
     * @param key 영문, 숫자, _로 된 이름
     * @param label 항목 앞에 보이는 글
     * @param min 최솟값
     * @param max 최댓값
     * @param step 간격
     * @param initial 처음 값
     * @return 이 폼
     */
    public SnowForm number(String key, String label, double min, double max, double step, double initial) {
        if (!(min < max) || !(step > 0) || initial < min || initial > max) throw new IllegalArgumentException("숫자 항목 '" + key + "'의 범위가 잘못되었습니다.");
        return add(new Number(key, label, min, max, step, initial));
    }

    /**
     * 켜고 끄는 항목을 추가합니다.
     *
     * @param key 영문, 숫자, _로 된 이름
     * @param label 항목 앞에 보이는 글
     * @param initial 처음 값
     * @return 이 폼
     */
    public SnowForm toggle(String key, String label, boolean initial) { return add(new Toggle(key, label, initial)); }

    /**
     * 하나를 고르는 항목을 추가합니다. 처음에는 첫 번째 값이 선택되어 있습니다.
     *
     * @param key 영문, 숫자, _로 된 이름
     * @param label 항목 앞에 보이는 글
     * @param options 결과로 받을 값과 화면에 보이는 글; 순서를 지키려면 {@link LinkedHashMap}을 사용
     * @return 이 폼
     */
    public SnowForm choice(String key, String label, Map<String, String> options) {
        if (options.isEmpty()) throw new IllegalArgumentException("고를 값이 없습니다: " + key);
        return add(new Choice(key, label, new LinkedHashMap<>(options)));
    }

    private SnowForm add(Field field) {
        if (!field.key().matches("[A-Za-z0-9_]+")) throw new IllegalArgumentException("항목 이름에는 영문, 숫자, _만 쓸 수 있습니다: " + field.key());
        if (fields.putIfAbsent(field.key(), field) != null) throw new IllegalArgumentException("같은 이름의 항목이 있습니다: " + field.key());
        return this;
    }

    /**
     * 입력한 값을 검사합니다. 잘못되었으면 이유를 보여 주고 다시 입력받습니다.
     *
     * @param check 문제가 있으면 이유(MiniMessage), 없으면 {@code null}을 돌려주는 함수
     * @return 이 폼
     */
    public SnowForm validate(Function<FormResult, String> check) {
        validator = check;
        return this;
    }

    /**
     * 기다릴 시간을 지정합니다. 기본값은 5분입니다.
     *
     * @param value 시간
     * @return 이 폼
     */
    public SnowForm timeout(Duration value) {
        timeout = value;
        return this;
    }

    /**
     * 버튼의 글을 바꿉니다.
     *
     * @param submit 제출 버튼
     * @param cancel 취소 버튼
     * @return 이 폼
     */
    public SnowForm buttons(String submit, String cancel) {
        this.submit = submit;
        this.cancel = cancel;
        return this;
    }

    /**
     * 플레이어에게 폼을 엽니다. 이미 다른 입력을 기다리고 있으면 그 입력은 취소됩니다.
     *
     * @param player 입력할 플레이어
     * @return 입력한 값; 취소하면 빈 값
     */
    public CompletableFuture<Optional<FormResult>> open(Player player) {
        if (fields.isEmpty()) throw new IllegalStateException("입력 항목을 하나 이상 추가하세요.");
        return SnowProvider.get().open(this, player);
    }

    /** {@return 폼을 여는 플러그인} */
    public Plugin plugin() { return plugin; }

    /** {@return 제목} */
    public String title() { return title; }

    /** {@return 설명} */
    public List<String> body() { return List.copyOf(body); }

    /** {@return 추가한 순서대로 정렬된 항목} */
    public List<Field> fields() { return List.copyOf(fields.values()); }

    /** {@return 입력한 값을 검사하는 함수} */
    public Function<FormResult, String> validator() { return validator; }

    /** {@return 기다릴 시간} */
    public Duration timeout() { return timeout; }

    /** {@return 제출 버튼의 글} */
    public String submitLabel() { return submit; }

    /** {@return 취소 버튼의 글} */
    public String cancelLabel() { return cancel; }
}
