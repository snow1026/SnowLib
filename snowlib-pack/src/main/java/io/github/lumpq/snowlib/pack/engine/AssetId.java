package io.github.lumpq.snowlib.pack.engine;

import org.jetbrains.annotations.NotNull;

import java.util.Locale;
import java.util.regex.Pattern;

/** 리소스팩 안에서 쓰는 namespace:path. 항상 Minecraft가 허용하는 문자만 가짐 */
public record AssetId(String namespace, String path) implements Comparable<AssetId> {
    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern PATH = Pattern.compile("[a-z0-9_.-]+(?:/[a-z0-9_.-]+)*");

    public AssetId {
        if (!NAMESPACE.matcher(namespace).matches()) {
            throw new IllegalArgumentException("namespace에는 영문 소문자, 숫자, _ . - 만 쓸 수 있습니다: " + namespace);
        }
        if (!PATH.matcher(path).matches() || ("/" + path + "/").contains("/../") || ("/" + path + "/").contains("/./")) {
            throw new IllegalArgumentException("이름에는 영문, 숫자, _ . - / 만 쓸 수 있습니다: " + path);
        }
    }

    /** 대문자는 소문자로, 공백은 _로 바꿈. 한글처럼 바꿀 수 없는 문자가 있으면 예외 */
    public static AssetId of(String namespace, String path) {
        return new AssetId(clean(namespace), clean(path.replace('\\', '/')));
    }

    /** namespace가 없으면 기본값을 씀 */
    public static AssetId parse(String text, String defaultNamespace) {
        int colon = text.indexOf(':');
        return colon < 0 ? of(defaultNamespace, text) : of(text.substring(0, colon), text.substring(colon + 1));
    }

    private static String clean(String text) {
        return text.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
    }

    @Override
    public int compareTo(AssetId other) {
        int result = namespace.compareTo(other.namespace);
        return result != 0 ? result : path.compareTo(other.path);
    }

    @NotNull
    @Override
    public String toString() {
        return namespace + ":" + path;
    }
}
