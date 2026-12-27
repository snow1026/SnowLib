package io.github.lumpq.snowlib.pack.engine;

import io.github.lumpq.snowlib.pack.engine.HudView.*;

import java.util.*;

/** 플레이어 한 명의 HUD를 그림. 부드럽게 움직이는 막대의 현재 길이를 기억함 */
public final class HudPainter {
    /** HUD에 표시할 값. 서버에서는 플레이어의 값, 미리보기에서는 정해진 값 */
    public interface Values {
        boolean test(String condition);

        /** @return 값과 최댓값 */
        double[] value(String value, String max);

        /** @return 치환자를 바꾼 MiniMessage */
        String text(String template);

        List<Active> effects(boolean potions, boolean statuses);
    }

    /**
     * 걸려 있는 효과 하나.
     *
     * @param names 이미지를 찾을 이름. 앞에 있을수록 먼저 찾음
     * @param kind 0 이로움, 1 해로움, 2 그 밖
     * @param seconds 남은 시간. 끝이 없으면 무한대
     */
    public record Active(List<String> names, int kind, int level, double seconds) {}

    private final Map<String, double[]> bars = new HashMap<>(); // 채움, 뒤따라 줄어드는 막대

    public void paint(HudView view, Values values, long tick, Line line) {
        for (Part part : view.parts()) {
            Base base = part.base();
            if (base.when() != null && !values.test(base.when())) continue;
            switch (part) {
                case Image image -> image(image, values, tick, line);
                case Bar bar -> bar(view.id() + " " + base.name(), bar, values, line);
                case Icons icons -> icons(icons, values, line);
                case Text text -> line.text(text.face(), values.text(text.text()), base.x(), text.align(), text.shadow(), base.color());
                case Effects effects -> effects(effects, values, tick, line);
            }
        }
    }

    private static double ratio(double[] value) {
        double ratio = value[1] <= 0 ? 0 : value[0] / value[1];
        return Double.isFinite(ratio) ? Math.clamp(ratio, 0, 1) : 0;
    }

    private static void image(Image image, Values values, long tick, Line line) {
        int count = image.frames().size();
        Integer frame;
        if (image.choice() != null) {
            frame = image.cases().get(values.text(image.choice()).replaceAll("<[^<>]*>", "").trim().toLowerCase(Locale.ROOT));
            if (frame == null) frame = image.cases().get("default");
        } else if (image.value() != null) {
            frame = Math.min(count - 1, (int) (ratio(values.value(image.value(), image.max())) * count));
        } else {
            frame = (int) (tick / image.interval() % count);
        }
        if (frame != null) line.draw(image.frames().get(frame), image.base().x(), image.base().color());
    }

    private void bar(String key, Bar bar, Values values, Line line) {
        double ratio = ratio(values.value(bar.value(), bar.max()));
        double[] shown = bars.computeIfAbsent(key, name -> new double[] {ratio, ratio});
        double step = 0.5 / bar.full().size();
        shown[0] = bar.smooth() ? toward(shown[0], ratio, 0.4, step) : ratio;
        shown[1] = ratio >= shown[1] ? Math.max(ratio, shown[0]) : toward(shown[1], ratio, 0.08, step);
        int x = bar.base().x();
        line.draw(bar.empty(), x, null);
        fill(bar.trail(), shown[1], x + bar.inset(), null, line);
        fill(bar.full(), shown[0], x + bar.inset(), bar.base().color(), line);
    }

    private static double toward(double from, double to, double speed, double step) {
        return Math.abs(to - from) <= step ? to : from + Math.copySign(Math.max(step, Math.abs(to - from) * speed), to - from);
    }

    /** 조금이라도 남아 있으면 한 칸은 보이게 함 */
    private static void fill(List<Sprite> steps, double ratio, int x, String color, Line line) {
        int step = Math.min(steps.size(), (int) Math.ceil(ratio * steps.size() - 1.0E-6));
        if (step > 0) line.draw(steps.get(step - 1), x, color);
    }

    private static void icons(Icons icons, Values values, Line line) {
        double[] value = values.value(icons.value(), icons.max());
        int room = icons.count() * icons.rows().size();
        double per = icons.per() > 0 ? icons.per() : value[1] / room;
        if (per <= 0 || !Double.isFinite(per)) return;
        int total = (int) Math.min(room, Math.ceil(value[1] / per - 1.0E-6));
        for (int i = 0; i < total; i++) {
            IconRow row = icons.rows().get(i / icons.count());
            int column = i % icons.count();
            int x = icons.base().x() + (icons.fromRight() ? icons.count() - 1 - column : column) * icons.spacing();
            double amount = value[0] / per - i;
            line.draw(row.empty(), x, null);
            if (amount > 0.5 + 1.0E-6 || row.half() == null && amount >= 0.5 - 1.0E-6) line.draw(row.full(), x, icons.base().color());
            else if (amount > 1.0E-6) line.draw(row.half(), x, icons.base().color());
        }
    }

    private static void effects(Effects effects, Values values, long tick, Line line) {
        List<Active> shown = new ArrayList<>();
        for (Active active : values.effects(effects.potions(), effects.statuses())) {
            if (effects.show().equals("buff") && active.kind() != 0 || effects.show().equals("debuff") && active.kind() != 1) continue;
            if (active.names().stream().noneMatch(effects.exclude()::contains) && icon(effects, active) != null) shown.add(active);
        }
        shown.sort(effects.byTime() ? Comparator.comparingDouble(Active::seconds).reversed().thenComparing(active -> active.names().getFirst()) : Comparator.comparing(active -> active.names().getFirst()));
        int total = Math.min(shown.size(), effects.columns() * effects.rows());
        for (int i = 0; i < total; i++) {
            Active active = shown.get(i);
            int row = i / effects.columns();
            int inRow = Math.min(effects.columns(), total - row * effects.columns());
            int width = (inRow - 1) * effects.spacing() + effects.size();
            int x = effects.base().x() - (int) (width * effects.align().share) + i % effects.columns() * effects.spacing();
            List<Sprite> background = effects.backgrounds().get(active.kind());
            if (!background.isEmpty()) line.draw(background.get(row), x - (effects.backgroundWidth() - effects.size()) / 2, null);
            if (active.seconds() > effects.blink() || tick / 8 % 2 == 0) line.draw(Objects.requireNonNull(icon(effects, active)).get(row), x, effects.base().color());
            if (!effects.level().isEmpty() && active.level() > 1) line.text(effects.level().get(row), String.valueOf(active.level()), x + effects.size() + 1, Align.RIGHT, true, null);
            if (!effects.time().isEmpty()) line.text(effects.time().get(row), time(active.seconds()), x + effects.size() / 2.0 + 0.5, Align.CENTER, true, null);
        }
    }

    private static List<Sprite> icon(Effects effects, Active active) {
        for (String name : active.names()) {
            List<Sprite> icon = effects.icons().get(name);
            if (icon != null) return icon;
        }
        return null;
    }

    private static String time(double seconds) {
        if (Double.isInfinite(seconds)) return "";
        long left = (long) Math.ceil(seconds);
        return left < 60 ? String.valueOf(left) : left < 3600 ? left / 60 + ":" + (left % 60 < 10 ? "0" : "") + left % 60 : left / 3600 + "h";
    }
}
