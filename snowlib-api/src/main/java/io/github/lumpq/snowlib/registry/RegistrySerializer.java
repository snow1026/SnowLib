package io.github.lumpq.snowlib.registry;

import org.bukkit.configuration.serialization.ConfigurationSerializable;
import org.bukkit.configuration.serialization.ConfigurationSerialization;

import java.lang.invoke.MethodType;
import java.lang.reflect.Array;
import java.lang.reflect.RecordComponent;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * 사용자 정의 registry 값을 YAML 호환 map으로 변환하는 serializer 계약입니다.
 *
 * <p>map의 키는 문자열이어야 하며 값은 YAML에서 표현 가능한 scalar, list 또는 map이어야 합니다.
 * deserializer가 개별 항목에서 runtime exception을 던지면 loader는 그 항목만 건너뜁니다.
 * serializer는 YAML 호환 값을 반환해야 하며 저장 과정에서 예외를 던지지 않도록 입력을 검증해야 합니다.
 *
 * @param <T> 변환할 registry 값 타입
 */
@SuppressWarnings("unused")
public interface RegistrySerializer<T> {
    /**
     * 값을 YAML에 기록할 map으로 변환합니다.
     *
     * @param value registry 값
     * @return 문자열 키를 사용하는 YAML 호환 map
     */
    Map<String, Object> serialize(T value);

    /**
     * YAML에서 읽은 map으로 registry 값을 복원합니다.
     *
     * @param data 읽은 항목의 필드 값
     * @return 복원된 값
     */
    T deserialize(Map<String, Object> data);

    /**
     * 사용자 정의 직렬화·역직렬화 함수를 조합합니다.
     *
     * @param serializer 값을 map으로 변환하는 함수
     * @param deserializer map으로 값을 복원하는 함수
     * @param <T> 변환 값 타입
     * @return 지정 함수들을 사용하는 serializer
     */
    static <T> RegistrySerializer<T> of(Function<T, Map<String, Object>> serializer,
                                        Function<Map<String, Object>, T> deserializer) {
        return new RegistrySerializer<>() {
            @Override public Map<String, Object> serialize(T value) { return serializer.apply(value); }

            @Override public T deserialize(Map<String, Object> data) { return deserializer.apply(data); }
        };
    }

    /**
     * Bukkit {@link ConfigurationSerializable} 구현체용 serializer를 만듭니다.
     *
     * <p>역직렬화 전에 Bukkit {@link ConfigurationSerialization#registerClass(Class)} 요구사항을 충족해야 합니다.
     *
     * @param type 대상 직렬화 타입
     * @param <T> ConfigurationSerializable 구현 타입
     * @return Bukkit serialization 시스템을 사용하는 serializer
     */
    static <T extends ConfigurationSerializable> RegistrySerializer<T> serializable(Class<T> type) {
        return of(ConfigurationSerializable::serialize,
                data -> type.cast(ConfigurationSerialization.deserializeObject(data, type)));
    }

    /**
     * Java record의 구성요소 이름을 필드로 사용하는 serializer를 만듭니다.
     *
     * <p>enum은 상수명, UUID는 문자열로 저장합니다. 기본형·문자열·enum·UUID와 YAML 호환 list/map을 지원합니다.
     * null인 기본형 구성요소는 해당 기본형의 0 값으로 복원됩니다.
     *
     * @param type 변환할 record 클래스
     * @param <R> record 타입
     * @return record canonical constructor를 이용하는 serializer
     */
    static <R extends Record> RegistrySerializer<R> record(Class<R> type) {
        RecordComponent[] components = type.getRecordComponents();
        return new RegistrySerializer<>() {
            @Override
            public Map<String, Object> serialize(R value) {
                Map<String, Object> map = new LinkedHashMap<>();
                for (RecordComponent component : components) {
                    try {
                        component.getAccessor().setAccessible(true);
                        map.put(component.getName(), encode(component.getAccessor().invoke(value)));
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                }
                return map;
            }

            @Override
            public R deserialize(Map<String, Object> data) {
                Object[] args = new Object[components.length];
                Class<?>[] types = new Class<?>[components.length];
                for (int i = 0; i < components.length; i++) {
                    types[i] = components[i].getType();
                    args[i] = decode(data.get(components[i].getName()), types[i]);
                }
                try {
                    var constructor = type.getDeclaredConstructor(types);
                    constructor.setAccessible(true);
                    return constructor.newInstance(args);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
        };
    }

    private static Object encode(Object value) {
        if (value instanceof Enum<?> e) return e.name();
        if (value instanceof UUID id) return id.toString();
        return value;
    }

    private static Object decode(Object raw, Class<?> type) {
        if (raw == null) return type.isPrimitive() ? Array.get(Array.newInstance(type, 1), 0) : null;
        Class<?> wrapped = MethodType.methodType(type).wrap().returnType();
        if (wrapped.isInstance(raw)) return raw;
        if (raw instanceof Number n) {
            if (wrapped == Integer.class) return n.intValue();
            if (wrapped == Long.class) return n.longValue();
            if (wrapped == Double.class) return n.doubleValue();
            if (wrapped == Float.class) return n.floatValue();
            if (wrapped == Short.class) return n.shortValue();
            if (wrapped == Byte.class) return n.byteValue();
        }
        if (type.isEnum()) {
            for (Object constant : type.getEnumConstants()) {
                if (((Enum<?>) constant).name().equals(String.valueOf(raw))) return constant;
            }
            throw new IllegalArgumentException("알 수 없는 값: " + raw);
        }
        if (type == UUID.class) return UUID.fromString(String.valueOf(raw));
        return raw;
    }
}
