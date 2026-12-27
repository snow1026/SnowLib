package io.github.lumpq.snowlib.platform.dialog;

import io.github.lumpq.snowlib.core.platform.FormBridge;
import io.github.lumpq.snowlib.input.SnowForm;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;

/** PaperAdapter가 이름으로 불러옴 */
@SuppressWarnings({"UnstableApiUsage", "unused"})
public final class PaperDialogs implements FormBridge {
    private static final ClickCallback.Options ONCE = ClickCallback.Options.builder().uses(1).lifetime(Duration.ofHours(1)).build();

    @Override
    public void open(Player player, Screen screen) {
        ActionButton submit = ActionButton.builder(mini(screen.submit()))
                .action(DialogAction.customClick((response, audience) -> screen.onSubmit().accept(read(response, screen.fields())), ONCE)).build();
        ActionButton cancel = ActionButton.builder(mini(screen.cancel()))
                .action(DialogAction.customClick((response, audience) -> screen.onCancel().run(), ONCE)).build();
        List<DialogBody> body = new ArrayList<>();
        screen.body().forEach(line -> body.add(DialogBody.plainMessage(mini(line))));
        player.showDialog(Dialog.create(factory -> factory.empty()
                .base(DialogBase.builder(mini(screen.title())).body(body)
                        .inputs(screen.fields().stream().map(field -> input(field, screen)).toList()).build())
                .type(DialogType.confirmation(submit, cancel)))); // Esc는 취소 버튼과 같음
    }

    @Override
    public void choose(Player player, String title, List<String> body, List<String> buttons, IntConsumer onPick) {
        List<DialogBody> lines = new ArrayList<>();
        body.forEach(line -> lines.add(DialogBody.plainMessage(mini(line), 300)));
        List<ActionButton> actions = new ArrayList<>();
        for (int i = 0; i < buttons.size(); i++) {
            int index = i;
            actions.add(ActionButton.builder(mini(buttons.get(i))).width(250)
                    .action(DialogAction.customClick((response, audience) -> onPick.accept(index), ONCE)).build());
        }
        player.showDialog(Dialog.create(factory -> factory.empty().base(DialogBase.builder(mini(title)).body(lines).build())
                .type(DialogType.multiAction(actions).columns(1).build())));
    }

    @Override
    public void close(Player player) { player.closeDialog(); }

    private static DialogInput input(SnowForm.Field field, Screen screen) {
        Component label = mini(screen.labels().get(field.key()));
        String value = screen.values().getOrDefault(field.key(), "");
        return switch (field) {
            case SnowForm.Text text -> DialogInput.text(text.key(), label).initial(value).maxLength(text.maxLength()).width(300).build();
            case SnowForm.Toggle toggle -> DialogInput.bool(toggle.key(), label).initial(Boolean.parseBoolean(value)).build();
            case SnowForm.Number number -> DialogInput.numberRange(number.key(), label, (float) number.min(), (float) number.max())
                    .step((float) number.step()).initial(Float.parseFloat(value)).width(300).build();
            case SnowForm.Choice choice -> DialogInput.singleOption(choice.key(), label, choice.options().keySet().stream()
                    .map(id -> SingleOptionDialogInput.OptionEntry.create(id, mini(screen.options().get(choice.key()).get(id)), id.equals(value))).toList()).build();
        };
    }

    private static Map<String, String> read(DialogResponseView response, List<SnowForm.Field> fields) {
        Map<String, String> values = new HashMap<>();
        for (SnowForm.Field field : fields) {
            Object value = switch (field) {
                case SnowForm.Toggle toggle -> response.getBoolean(toggle.key());
                case SnowForm.Number number -> response.getFloat(number.key());
                default -> response.getText(field.key());
            };
            if (value != null) values.put(field.key(), String.valueOf(value));
        }
        return values;
    }

    private static Component mini(String text) { return MiniMessage.miniMessage().deserialize(text); }
}
