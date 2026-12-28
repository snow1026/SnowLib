package io.github.lumpq.snowlib.config;

import io.github.lumpq.snowlib.command.Arguments;
import io.github.lumpq.snowlib.command.CommandException;
import org.bukkit.Keyed;
import org.bukkit.configuration.ConfigurationSection;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 설정의 한 부분과 record를 서로 바꿈 */
final class RecordMapper {
    private RecordMapper() {}

    /** maxPlayers → max-players */
    static String key(String component) { return component.replaceAll("([a-z0-9])([A-Z])", "$1-$2").toLowerCase(Locale.ROOT); }

    static Object field(Record value, RecordComponent component) {
        try {
            component.getAccessor().setAccessible(true);
            return component.getAccessor().invoke(value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** @param defaults 없는 값을 채울 record; 없으면 null */
    static <R extends Record> R read(Map<String, ?> values, Class<R> type, R defaults, String path) {
        RecordComponent[] components = type.getRecordComponents();
        Object[] args = new Object[components.length];
        Class<?>[] types = new Class<?>[components.length];
        for (int i = 0; i < components.length; i++) {
            RecordComponent component = components[i];
            types[i] = component.getType();
            String where = path + "." + key(component.getName());
            Object raw = values.containsKey(key(component.getName())) ? values.get(key(component.getName())) : values.get(component.getName());
            Object fallback = defaults == null ? null : field(defaults, component);
            args[i] = raw == null ? fallback : convert(raw, component.getGenericType(), fallback, where);
            if (args[i] == null && types[i].isPrimitive()) throw new IllegalArgumentException(where + "을(를) 적으세요.");
        }
        try {
            var constructor = type.getDeclaredConstructor(types);
            constructor.setAccessible(true);
            return constructor.newInstance(args);
        } catch (InvocationTargetException e) { // record가 직접 확인한 값
            throw new IllegalArgumentException(path + ": " + e.getCause().getMessage(), e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    static Map<String, Object> values(Object section) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (section instanceof ConfigurationSection found) for (String key : found.getKeys(false)) result.put(key, found.get(key));
        else if (section instanceof Map<?, ?> map) map.forEach((key, value) -> result.put(String.valueOf(key), value));
        return result;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object convert(Object raw, Type type, Object fallback, String where) {
        if (type instanceof ParameterizedType generic) {
            Class<?> base = (Class<?>) generic.getRawType();
            Type[] arguments = generic.getActualTypeArguments();
            if (base == List.class) {
                List<Object> result = new ArrayList<>();
                for (Object item : raw instanceof List<?> list ? list : List.of(raw)) result.add(convert(item, arguments[0], null, where + "[" + result.size() + "]"));
                return List.copyOf(result);
            }
            if (base == Map.class) {
                if (!(raw instanceof ConfigurationSection) && !(raw instanceof Map<?, ?>)) throw new IllegalArgumentException(where + "에는 {이름: 값}을 적으세요: " + raw);
                Map<Object, Object> result = new LinkedHashMap<>();
                values(raw).forEach((key, value) -> result.put(convert(key, arguments[0], null, where), convert(value, arguments[1], null, where + "." + key)));
                return java.util.Collections.unmodifiableMap(result);
            }
            throw new IllegalArgumentException(where + ": 지원하지 않는 타입 " + type);
        }
        Class<?> target = (Class<?>) type;
        if (target.isRecord()) {
            if (!(raw instanceof ConfigurationSection) && !(raw instanceof Map<?, ?>)) throw new IllegalArgumentException(where + "에는 하위 설정을 적으세요: " + raw);
            return read(values(raw), (Class) target, (Record) fallback, where);
        }
        if (target == String.class) return String.valueOf(raw);
        if (target == boolean.class || target == Boolean.class) {
            if (raw instanceof Boolean) return raw;
            throw new IllegalArgumentException(where + "은(는) true나 false여야 합니다: " + raw);
        }
        if (target == Duration.class) {
            if (raw instanceof Number seconds) return Duration.ofMillis((long) (seconds.doubleValue() * 1000));
            try {
                return Arguments.duration("value").parser().apply(null, String.valueOf(raw));
            } catch (CommandException e) {
                throw new IllegalArgumentException(where + "은(는) 30s, 5m, 1h30m 형식이어야 합니다: " + raw);
            }
        }
        if (target.isEnum()) {
            for (Object constant : target.getEnumConstants()) if (((Enum<?>) constant).name().equalsIgnoreCase(String.valueOf(raw).replace('-', '_'))) return constant;
            throw new IllegalArgumentException(where + "에 쓸 수 없는 값: " + raw);
        }
        try {
            double number = raw instanceof Number value ? value.doubleValue() : Double.parseDouble(String.valueOf(raw));
            if (target == int.class || target == Integer.class) return Math.toIntExact((long) number);
            if (target == long.class || target == Long.class) return raw instanceof Number value ? value.longValue() : (Object) (long) number;
            if (target == double.class || target == Double.class) return number;
            if (target == float.class || target == Float.class) return (float) number;
        } catch (NumberFormatException | ArithmeticException e) {
            throw new IllegalArgumentException(where + "은(는) 숫자여야 합니다: " + raw);
        }
        if (target == Object.class) return raw;
        throw new IllegalArgumentException(where + ": 지원하지 않는 타입 " + target.getSimpleName());
    }

    /** yml에 적을 수 있는 값 */
    static Object write(Object value) {
        if (value instanceof Record record) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (RecordComponent component : record.getClass().getRecordComponents()) {
                Object field = field(record, component);
                if (field != null) result.put(key(component.getName()), write(field));
            }
            return result;
        }
        if (value instanceof List<?> list) return list.stream().map(RecordMapper::write).toList();
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            map.forEach((key, each) -> result.put(String.valueOf(write(key)), write(each)));
            return result;
        }
        if (value instanceof Enum<?> constant) return constant.name().toLowerCase(Locale.ROOT);
        if (value instanceof Duration time) return time(time);
        if (value instanceof Keyed keyed) return keyed.getKey().toString();
        return value;
    }

    private static Object time(Duration time) {
        long millis = time.toMillis();
        if (millis % 1000 != 0 || millis == 0) return millis / 1000.0;
        long seconds = millis / 1000;
        StringBuilder result = new StringBuilder();
        long[] sizes = {86400, 3600, 60, 1};
        String units = "dhms";
        for (int i = 0; i < 4; i++) {
            if (seconds / sizes[i] > 0) result.append(seconds / sizes[i]).append(units.charAt(i));
            seconds %= sizes[i];
        }
        return result.toString();
    }
}
