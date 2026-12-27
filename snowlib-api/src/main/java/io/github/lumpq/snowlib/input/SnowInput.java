package io.github.lumpq.snowlib.input;

import io.github.lumpq.snowlib.SnowProvider;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * 플레이어에게 글 하나를 입력받습니다.
 *
 * <pre>{@code
 * SnowInput.of(plugin, "<yellow>새 이름을 입력하세요")
 *         .initial("루비")
 *         .validate(text -> text.length() > 16 ? "16자까지 쓸 수 있습니다" : null)
 *         .ask(player)
 *         .thenAccept(answer -> answer.ifPresent(name -> rename(player, name)));
 * }</pre>
 *
 * <p>결과는 플레이어를 소유한 스레드에서 전달되며, 닫거나 시간이 지나거나 나가면 빈 값입니다.
 */
@SuppressWarnings("unused")
public final class SnowInput {
    /** 입력받는 방식입니다. */
    public enum Type {
        /** Dialog를 쓸 수 있으면 Dialog, 아니면 모루 */
        AUTO,
        /** 채팅창. 입력한 글은 다른 플레이어에게 보이지 않음 */
        CHAT,
        /** 모루의 이름 칸. 최대 50자 */
        ANVIL,
        /** 표지판의 첫 줄. 짧은 글에 알맞음 */
        SIGN,
        /** Dialog 화면. Paper와 Folia 1.21.7 이상이 아니면 모루를 사용 */
        DIALOG
    }

    private final Plugin plugin;
    private final String prompt;
    private Type type = Type.AUTO;
    private String initial = "";
    private String cancelWord = "취소";
    private int maxLength = 50;
    private Duration timeout = Duration.ofMinutes(1);
    private Function<String, String> validator = text -> null;

    private SnowInput(Plugin plugin, String prompt) {
        this.plugin = plugin;
        this.prompt = prompt;
    }

    /**
     * 새 입력을 만듭니다.
     *
     * @param plugin 입력을 받는 플러그인
     * @param prompt 안내 문구(MiniMessage)
     * @return 새 입력
     */
    public static SnowInput of(Plugin plugin, String prompt) { return new SnowInput(plugin, prompt); }

    /**
     * 입력받는 방식을 지정합니다.
     *
     * @param value 방식
     * @return 이 입력
     */
    public SnowInput type(Type value) {
        type = value;
        return this;
    }

    /**
     * 처음에 적혀 있을 글을 지정합니다. 채팅에서는 쓰이지 않습니다.
     *
     * @param value 처음 글
     * @return 이 입력
     */
    public SnowInput initial(String value) {
        initial = value;
        return this;
    }

    /**
     * 채팅에서 입력을 취소하는 말을 지정합니다. 기본값은 {@code 취소}입니다.
     *
     * @param value 취소하는 말
     * @return 이 입력
     */
    public SnowInput cancelWord(String value) {
        cancelWord = value;
        return this;
    }

    /**
     * 최대 글자 수를 지정합니다. 넘으면 다시 입력받습니다.
     *
     * @param value 글자 수
     * @return 이 입력
     */
    public SnowInput maxLength(int value) {
        maxLength = value;
        return this;
    }

    /**
     * 기다릴 시간을 지정합니다. 기본값은 1분입니다.
     *
     * @param value 시간
     * @return 이 입력
     */
    public SnowInput timeout(Duration value) {
        timeout = value;
        return this;
    }

    /**
     * 입력한 글을 검사합니다. 잘못되었으면 이유를 보여 주고 다시 입력받습니다.
     *
     * @param check 문제가 있으면 이유(MiniMessage), 없으면 {@code null}을 돌려주는 함수
     * @return 이 입력
     */
    public SnowInput validate(Function<String, String> check) {
        validator = check;
        return this;
    }

    /**
     * 플레이어에게 입력을 요청합니다. 이미 다른 입력을 기다리고 있으면 그 입력은 취소됩니다.
     *
     * @param player 입력할 플레이어
     * @return 입력한 글; 취소하면 빈 값
     */
    public CompletableFuture<Optional<String>> ask(Player player) { return SnowProvider.get().ask(this, player); }

    /** {@return 입력을 받는 플러그인} */
    public Plugin plugin() { return plugin; }

    /** {@return 안내 문구} */
    public String prompt() { return prompt; }

    /** {@return 입력받는 방식} */
    public Type type() { return type; }

    /** {@return 처음 글} */
    public String initial() { return initial; }

    /** {@return 채팅에서 취소하는 말} */
    public String cancelWord() { return cancelWord; }

    /** {@return 최대 글자 수} */
    public int maxLength() { return maxLength; }

    /** {@return 기다릴 시간} */
    public Duration timeout() { return timeout; }

    /** {@return 입력한 글을 검사하는 함수} */
    public Function<String, String> validator() { return validator; }
}
