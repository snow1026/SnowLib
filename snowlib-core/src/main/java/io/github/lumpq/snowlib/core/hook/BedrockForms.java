package io.github.lumpq.snowlib.core.hook;

import io.github.lumpq.snowlib.core.SnowImpl;
import io.github.lumpq.snowlib.core.platform.FormBridge;
import io.github.lumpq.snowlib.input.SnowForm;

import org.bukkit.entity.Player;
import org.geysermc.cumulus.form.CustomForm;
import org.geysermc.cumulus.form.Form;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.cumulus.response.CustomFormResponse;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.IntConsumer;

/** 입력 화면을 Bedrock의 화면으로 바꿈. Floodgate에 든 Cumulus를 쓰므로 Floodgate가 있을 때만 불러옴 */
public final class BedrockForms implements FormBridge {
    private static final int STEPS = 200; // 이보다 칸이 많은 숫자는 막대로 고르기 어려워 직접 적게 함

    private final BiConsumer<Player, Form> sender;

    /** @param sender 플레이어에게 화면을 보내는 방법 */
    public BedrockForms(BiConsumer<Player, Form> sender) {
        this.sender = sender;
    }

    /** Bedrock은 §로 시작하는 색만 알아들음 */
    private static String text(String mini) { return SnowImpl.get().textAdapter().legacy(mini); }

    private static boolean slider(SnowForm.Number number) { return number.step() > 0 && (number.max() - number.min()) / number.step() <= STEPS; }

    /** 화면을 만듦. 값을 확인하는 것은 부른 쪽이 함 */
    public static CustomForm form(Screen screen) {
        CustomForm.Builder form = CustomForm.builder().title(text(screen.title()));
        int labels = 0;
        for (String line : screen.body()) {
            form.label(text(line));
            labels++;
        }
        for (SnowForm.Field field : screen.fields()) {
            String label = text(screen.labels().getOrDefault(field.key(), ""));
            String value = screen.values().getOrDefault(field.key(), "");
            switch (field) {
                case SnowForm.Text ignored -> form.input(label, "", value);
                case SnowForm.Toggle ignored -> form.toggle(label, Boolean.parseBoolean(value));
                case SnowForm.Number number -> {
                    if (slider(number)) form.slider(label, (float) number.min(), (float) number.max(), (float) number.step(), (float) Double.parseDouble(value));
                    else form.input(label + " (" + number.min() + "~" + number.max() + ")", "", value);
                }
                case SnowForm.Choice choice -> {
                    List<String> ids = List.copyOf(choice.options().keySet());
                    form.dropdown(label, ids.stream().map(id -> text(screen.options().get(field.key()).get(id))).toList(), Math.max(0, ids.indexOf(value)));
                }
            }
        }
        int skip = labels;
        form.closedOrInvalidResultHandler(screen.onCancel());
        form.validResultHandler(response -> screen.onSubmit().accept(read(screen, response, skip)));
        return form.build();
    }

    private static Map<String, String> read(Screen screen, CustomFormResponse response, int index) {
        Map<String, String> result = new HashMap<>();
        for (SnowForm.Field field : screen.fields()) {
            String value = switch (field) {
                case SnowForm.Text ignored -> response.asInput(index);
                case SnowForm.Toggle ignored -> String.valueOf(response.asToggle(index));
                case SnowForm.Number number -> slider(number) ? String.valueOf(response.asSlider(index)) : number(response.asInput(index), screen.values().get(field.key()));
                case SnowForm.Choice choice -> List.copyOf(choice.options().keySet()).get(Math.clamp(response.asDropdown(index), 0, choice.options().size() - 1));
            };
            result.put(field.key(), value == null ? "" : value);
            index++;
        }
        return result;
    }

    /** 숫자가 아니면 처음 값 */
    private static String number(String text, String def) {
        try {
            return String.valueOf(Double.parseDouble(text.trim()));
        } catch (NumberFormatException | NullPointerException e) {
            return def;
        }
    }

    public static SimpleForm buttons(String title, List<String> body, List<String> buttons, IntConsumer onPick) {
        SimpleForm.Builder form = SimpleForm.builder().title(text(title)).content(String.join("\n", body.stream().map(BedrockForms::text).toList()));
        for (String button : new ArrayList<>(buttons)) form.button(text(button));
        form.validResultHandler(response -> onPick.accept(response.clickedButtonId()));
        return form.build();
    }

    @Override
    public void open(Player player, Screen screen) { sender.accept(player, form(screen)); }

    @Override
    public void choose(Player player, String title, List<String> body, List<String> buttons, IntConsumer onPick) { sender.accept(player, buttons(title, body, buttons, onPick)); }

    /** Bedrock의 화면은 서버가 닫을 수 없음 */
    @Override
    public void close(Player player) {}
}
