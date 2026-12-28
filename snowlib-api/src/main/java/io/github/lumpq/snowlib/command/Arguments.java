package io.github.lumpq.snowlib.command;

import io.github.lumpq.snowlib.SnowProvider;
import io.github.lumpq.snowlib.system.SnowEntry;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * 명령어에서 자주 사용하는 타입화 인자를 생성하는 팩토리입니다.
 *
 * <p>각 인자는 입력을 검증하고, 지원되는 경우 자동완성 후보도 제공합니다. 파싱에 실패하면
 * {@link CommandException}을 던져 호출자에게 입력 오류를 표시할 수 있습니다.
 */
@SuppressWarnings("unused")
public final class Arguments {
    private static final Pattern DURATION = Pattern.compile("(?:(\\d+)d)?(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?");

    private Arguments() {}

    /**
     * 사용자 정의 parser로 단일 토큰 인자를 만듭니다.
     *
     * @param name context 조회에 사용할 인자 이름
     * @param parser sender와 입력 문자열을 값으로 변환하는 함수
     * @param <T> parser의 결과 타입
     * @return 자동완성 기본값이 비어 있는 필수 인자
     */
    public static <T> Argument<T> custom(String name, BiFunction<CommandSender, String, T> parser) {
        return new Argument<>(name, 1, parser, ctx -> List.of(), false, null);
    }

    /**
     * 입력 한 토큰을 그대로 반환하는 문자열 인자를 만듭니다.
     *
     * @param name 인자 이름
     * @return 필수 문자열 인자
     */
    public static Argument<String> string(String name) {
        return custom(name, (s, in) -> in);
    }

    /**
     * 현재 위치부터 남은 입력 전체를 공백으로 결합하는 문자열 인자를 만듭니다.
     *
     * @param name 인자 이름
     * @return greedy 필수 인자(width 0)
     */
    public static Argument<String> greedy(String name) {
        return new Argument<>(name, 0, (s, in) -> in, ctx -> List.of(), false, null);
    }

    /**
     * 범위에 포함되는 정수 인자를 만듭니다.
     *
     * @param name 인자 이름
     * @param min 허용 최솟값(포함)
     * @param max 허용 최댓값(포함)
     * @return 정수 parser와 범위 오류 메시지를 가진 인자
     */
    public static Argument<Integer> integer(String name, int min, int max) {
        return custom(name, (s, in) -> {
            try {
                int v = Integer.parseInt(in);
                if (v >= min && v <= max) return v;
            } catch (NumberFormatException ignored) {
            }
            throw new CommandException(name + ": " + min + "~" + max + " 사이의 정수를 입력하세요.");
        });
    }

    /**
     * 범위에 포함되는 실수 인자를 만듭니다.
     *
     * @param name 인자 이름
     * @param min 허용 최솟값(포함)
     * @param max 허용 최댓값(포함)
     * @return 실수 parser와 범위 오류 메시지를 가진 인자
     */
    public static Argument<Double> decimal(String name, double min, double max) {
        return custom(name, (s, in) -> {
            try {
                double v = Double.parseDouble(in);
                if (v >= min && v <= max) return v;
            } catch (NumberFormatException ignored) {
            }
            throw new CommandException(name + ": " + min + "~" + max + " 사이의 숫자를 입력하세요.");
        });
    }

    /**
     * 대소문자를 구분하지 않는 문자열 선택지 인자를 만듭니다.
     *
     * @param name 인자 이름
     * @param values 허용 값 및 자동완성 후보
     * @return 일치하는 원래 선택지 값을 반환하는 인자
     */
    public static Argument<String> choice(String name, String... values) {
        List<String> list = List.of(values);
        return custom(name, (s, in) -> list.stream().filter(v -> v.equalsIgnoreCase(in)).findFirst()
                .orElseThrow(() -> new CommandException("가능한 값: " + String.join(", ", list))))
                .suggests(ctx -> list);
    }

    /**
     * {@code true} 또는 {@code false}를 대소문자 구분 없이 파싱하는 인자를 만듭니다.
     *
     * @param name 인자 이름
     * @return boolean parser를 가진 필수 인자
     */
    public static Argument<Boolean> bool(String name) {
        return custom(name, (s, in) -> {
            if (in.equalsIgnoreCase("true")) return true;
            if (in.equalsIgnoreCase("false")) return false;
            throw new CommandException(name + ": true 또는 false");
        }).suggests(ctx -> List.of("true", "false"));
    }

    /**
     * enum 상수 이름을 대소문자 구분 없이 파싱하는 인자를 만듭니다.
     *
     * @param name 인자 이름
     * @param type 대상 enum 클래스
     * @param <E> enum 타입
     * @return enum 상수명 자동완성을 제공하는 인자
     */
    public static <E extends Enum<E>> Argument<E> enumOf(String name, Class<E> type) {
        return custom(name, (s, in) -> {
            for (E e : type.getEnumConstants()) {
                if (e.name().equalsIgnoreCase(in)) return e;
            }
            throw new CommandException("알 수 없는 값: " + in);
        }).suggests(ctx -> Arrays.stream(type.getEnumConstants())
                .map(e -> e.name().toLowerCase(Locale.ROOT)).toList());
    }

    /**
     * 현재 접속 중인 플레이어 이름을 정확히 조회하는 인자를 만듭니다.
     *
     * <p>플레이어 실행자는 자신이 볼 수 없는 플레이어를 대상으로 지정할 수 없습니다.
     *
     * @param name 인자 이름
     * @return 온라인 플레이어 parser 및 자동완성 후보를 가진 인자
     */
    public static Argument<Player> player(String name) {
        return custom(name, (sender, in) -> {
            Player p = Bukkit.getPlayerExact(in);
            if (p == null || (sender instanceof Player viewer && !viewer.canSee(p))) {
                throw new CommandException("접속 중이 아닙니다: " + in);
            }
            return p;
        }).suggests(ctx -> Bukkit.getOnlinePlayers().stream()
                .filter(p -> ctx.player() == null || ctx.player().canSee(p))
                .map(Player::getName).toList());
    }

    /**
     * 바닐라 엔티티 선택자를 평가하는 인자를 만듭니다(예: {@code @a}, {@code @p}, {@code @e[...]}).
     *
     * @param name 인자 이름
     * @return 선택된 entity 목록을 반환하는 인자
     */
    public static Argument<List<Entity>> entities(String name) {
        return custom(name, (sender, in) -> {
            try {
                List<Entity> found = Bukkit.selectEntities(sender, in);
                if (!found.isEmpty()) return found;
            } catch (IllegalArgumentException ignored) {
            }
            throw new CommandException("대상을 찾을 수 없습니다: " + in);
        }).suggests(ctx -> {
            List<String> list = new ArrayList<>(List.of("@a", "@p", "@s", "@e", "@r"));
            Bukkit.getOnlinePlayers().forEach(p -> list.add(p.getName()));
            return list;
        });
    }

    /**
     * 로드된 월드 이름을 조회하는 인자를 만듭니다.
     *
     * @param name 인자 이름
     * @return 월드 이름 자동완성을 제공하는 인자
     */
    public static Argument<World> world(String name) {
        return custom(name, (s, in) -> {
            World w = Bukkit.getWorld(in);
            if (w == null) throw new CommandException("없는 월드: " + in);
            return w;
        }).suggests(ctx -> Bukkit.getWorlds().stream().map(World::getName).toList());
    }

    /**
     * Bukkit material 이름 또는 key를 파싱하는 인자를 만듭니다.
     *
     * @param name 인자 이름
     * @return material 이름 자동완성을 제공하는 인자
     */
    public static Argument<Material> material(String name) {
        return custom(name, (s, in) -> {
            Material m = Material.matchMaterial(in);
            if (m == null) throw new CommandException("없는 아이템: " + in);
            return m;
        }).suggests(ctx -> Arrays.stream(Material.values())
                .map(m -> m.name().toLowerCase(Locale.ROOT)).toList());
    }

    /**
     * 공백으로 구분한 {@code x y z} 좌표 인자를 만듭니다. 각 좌표는 절대값 또는 {@code ~}/{@code ~숫자} 상대값입니다.
     *
     * <p>sender에게 위치가 있으면 해당 위치를 기준으로 상대 좌표를 계산합니다. 위치가 없는 sender는
     * 좌표 원점을 사용하며 첫 번째 로드 월드를 대상으로 합니다.
     *
     * @param name 인자 이름
     * @return 세 토큰을 소비하고 상대 좌표 힌트를 제공하는 인자
     */
    public static Argument<Location> location(String name) {
        Function<CommandContext, List<String>> hint = ctx -> List.of("~");
        return new Argument<>(name, 3, (sender, in) -> {
            Location base = CommandContext.locationOf(sender);
            String[] p = in.split(" ");
            World world = base != null ? base.getWorld() : Bukkit.getWorlds().getFirst();
            return new Location(world,
                    coordinate(p[0], base == null ? 0 : base.getX()),
                    coordinate(p[1], base == null ? 0 : base.getY()),
                    coordinate(p[2], base == null ? 0 : base.getZ()));
        }, hint, false, null);
    }

    /**
     * {@code 1d2h30m10s}처럼 일·시·분·초 단위를 조합하는 기간 인자를 만듭니다.
     *
     * @param name 인자 이름
     * @return 파싱된 {@link Duration}을 반환하는 인자; 표현할 수 없이 큰 값은 {@link CommandException}으로 거부
     */
    public static Argument<Duration> duration(String name) {
        return custom(name, (s, in) -> {
            var m = DURATION.matcher(in);
            if (in.isEmpty() || !m.matches()) throw new CommandException("시간 형식: 1h30m");
            try {
                Duration value = Duration.ofDays(number(m.group(1)))
                        .plusHours(number(m.group(2)))
                        .plusMinutes(number(m.group(3)))
                        .plusSeconds(number(m.group(4)));
                value.toMillis(); // 밀리초로 바꿀 수 없는 값도 여기서 거부
                return value;
            } catch (NumberFormatException | ArithmeticException e) {
                throw new CommandException("시간이 너무 깁니다: " + in);
            }
        });
    }

    /**
     * 능력치, 기술, 재화처럼 정의된 항목을 받는 인자를 만듭니다. ID를 자동완성합니다.
     *
     * @param name 인자 이름
     * @param type 항목의 타입
     * @param <T> 항목의 타입
     * @return 항목 인자
     */
    public static <T extends SnowEntry> Argument<T> entry(String name, Class<T> type) {
        return custom(name, (sender, in) -> {
            T entry = SnowProvider.get().systems().entry(type, in);
            if (!entry.exists()) throw new CommandException("없는 항목: " + in);
            return entry;
        }).suggests(context -> SnowProvider.get().systems().entries(type).stream().map(entry -> entry.id().startsWith("snowlib:") ? entry.id().substring(8) : entry.id()).toList());
    }

    /**
     * 목록에서 하나를 고르는 인자를 만듭니다. 목록은 입력할 때마다 다시 구합니다.
     *
     * <pre>{@code
     * var home = Arguments.pick("집", ctx -> homes.of(ctx.player()), Home::name);
     * }</pre>
     *
     * @param name 인자 이름
     * @param choices 고를 수 있는 것
     * @param label 입력할 이름; 대소문자를 구분하지 않음
     * @param <T> 고르는 것의 타입
     * @return 인자
     */
    public static <T> Argument<T> pick(String name, java.util.function.Function<CommandSender, ? extends java.util.Collection<T>> choices, java.util.function.Function<T, String> label) {
        return custom(name, (CommandSender sender, String in) -> {
            for (T choice : choices.apply(sender)) if (label.apply(choice).equalsIgnoreCase(in)) return choice;
            throw new CommandException("찾을 수 없습니다: " + in);
        }).suggests(ctx -> choices.apply(ctx.sender()).stream().map(label).toList());
    }

    /**
     * 플레이어 여러 명을 받는 인자를 만듭니다. 이름을 쉼표로 잇거나, {@code *}로 모두를, {@code @a[distance=..10]} 같은 선택자로 고를 수 있습니다.
     *
     * @param name 인자 이름
     * @return 한 명 이상의 플레이어
     */
    public static Argument<List<Player>> players(String name) {
        return custom(name, (CommandSender sender, String in) -> {
            List<Player> result = new java.util.ArrayList<>();
            if (in.equals("*")) result.addAll(Bukkit.getOnlinePlayers());
            else if (in.startsWith("@")) {
                for (Entity entity : entities(name).parser().apply(sender, in)) if (entity instanceof Player player) result.add(player);
            } else for (String each : in.split(",")) result.add(player(name).parser().apply(sender, each));
            if (result.isEmpty()) throw new CommandException("해당하는 플레이어가 없습니다: " + in);
            return List.copyOf(result);
        }).suggests(ctx -> {
            List<String> names = new java.util.ArrayList<>(player(name).suggester().apply(ctx));
            names.add("*");
            return names;
        });
    }

    /**
     * 커스텀 아이템, 몹, 구역처럼 {@code content}에 정의된 것의 ID를 받는 인자를 만듭니다.
     *
     * <pre>{@code
     * var mob = Arguments.content("몹", "mobs", CustomMob::new);
     * }</pre>
     *
     * @param name 인자 이름
     * @param kind {@code items}, {@code mobs}, {@code regions}처럼 폴더 이름
     * @param handle ID로 만들 객체
     * @param <T> 객체의 타입
     * @return 인자
     */
    public static <T> Argument<T> content(String name, String kind, java.util.function.Function<String, T> handle) {
        return custom(name, (CommandSender sender, String in) -> {
            String id = SnowProvider.get().content().resolve(kind, in);
            if (!SnowProvider.get().content().exists(kind, id)) throw new CommandException("없는 항목: " + in);
            return handle.apply(id);
        }).suggests(ctx -> SnowProvider.get().content().ids(kind).stream().map(id -> id.startsWith("snowlib:") ? id.substring(8) : id).toList());
    }

    private static long number(String value) {
        return value == null ? 0 : Long.parseLong(value);
    }

    private static double coordinate(String in, double base) {
        try {
            if (!in.startsWith("~")) return Double.parseDouble(in);
            return base + (in.length() == 1 ? 0 : Double.parseDouble(in.substring(1)));
        } catch (NumberFormatException e) {
            throw new CommandException("잘못된 좌표: " + in);
        }
    }
}
