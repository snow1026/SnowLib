package io.github.lumpq.snowlib.core.platform;

import io.github.lumpq.snowlib.input.SnowForm;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** 클라이언트의 Dialog 화면 */
public interface FormBridge {
    /**
     * 모든 글은 치환이 끝난 MiniMessage.
     *
     * @param labels 항목 이름별 글
     * @param options 고르는 항목의 이름별, 값별 글
     * @param values 처음 보일 값
     * @param onSubmit 어느 스레드에서든 호출될 수 있음
     */
    record Screen(String title, List<String> body, List<SnowForm.Field> fields, Map<String, String> labels, Map<String, Map<String, String>> options,
                  Map<String, String> values, String submit, String cancel, Consumer<Map<String, String>> onSubmit, Runnable onCancel) {}

    void open(Player player, Screen screen);

    void close(Player player);
}
