package io.github.lumpq.snowlib.pack.engine;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;

/** 여러 팩을 우선순위대로 합침. 목록 형태의 JSON은 항목끼리 합치고, 나머지는 우선순위가 높은 파일을 씀 */
public final class PackMerger {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Pattern KEYED = Pattern.compile("assets/[^/]+/(?:lang/.+|sounds)\\.json");
    private static final Pattern FONT = Pattern.compile("assets/[^/]+/font/.+\\.json");
    private static final Pattern ATLAS = Pattern.compile("assets/[^/]+/atlases/.+\\.json");
    private static final Pattern ITEM_MODEL = Pattern.compile("assets/[^/]+/models/item/.+\\.json");
    private static final Pattern DEFINITION = Pattern.compile("assets/[^/]+/items/.+\\.json");

    private record Version(String layer, byte[] data) {}

    private final Set<String> conflicts = new LinkedHashSet<>();
    private final PackReport report;

    public PackMerger(PackReport report) {
        this.report = report;
    }

    /** 자동으로 합칠 수 없어 한쪽을 골라야 했던 파일 */
    public List<String> conflicts() { return List.copyOf(conflicts); }

    /**
     * 우선순위 설정에 따라 이름을 정렬함. 정확한 이름이 *보다 먼저 적용되고, 어디에도 없으면 맨 뒤로 감.
     *
     * @param patterns 앞에 있을수록 우선하는 이름 또는 plugin:*, folder:*
     */
    public static List<String> order(List<String> names, List<String> patterns, PackReport report) {
        List<String> rules = patterns.stream().map(PackMerger::lower).toList();
        for (String rule : rules) {
            if (!rule.endsWith(":*") && !rule.equals("snowlib") && names.stream().noneMatch(name -> lower(name).equals(rule))) {
                report.warn("pack.merge.priority", "'" + rule + "'에 해당하는 팩이 없습니다.");
            }
        }
        return names.stream().distinct().sorted(Comparator.<String>comparingInt(name -> {
            int exact = rules.indexOf(lower(name));
            int group = rules.indexOf(lower(name).replaceFirst(":.*", ":*"));
            return exact >= 0 ? exact : group >= 0 ? group : Integer.MAX_VALUE;
        }).thenComparing(name -> !name.equals("snowlib")).thenComparing(PackMerger::lower)).toList();
    }

    /** @param layers 우선순위가 높은 것부터 */
    public SortedMap<String, byte[]> merge(List<PackLayer> layers) {
        Map<String, List<Version>> paths = new TreeMap<>();
        for (PackLayer layer : layers) {
            layer.files().forEach((path, data) -> paths.computeIfAbsent(path, key -> new ArrayList<>()).add(new Version(layer.name(), data)));
        }
        TreeMap<String, byte[]> result = new TreeMap<>();
        paths.forEach((path, versions) -> result.put(path, versions.size() == 1 ? versions.getFirst().data() : combine(path, versions)));
        return result;
    }

    /** 외부 팩이 추가한 언어를 pack.mcmeta에 넣음. 앞에 있는 팩이 우선함 */
    public static byte[] addLanguages(byte[] metadata, List<ExternalPack> packs) {
        JsonObject languages = new JsonObject();
        for (ExternalPack pack : packs) {
            if (pack.languages() == null) continue;
            Objects.requireNonNull(pack.languages()).entrySet().forEach(entry -> {
                if (!languages.has(entry.getKey())) languages.add(entry.getKey(), entry.getValue());
            });
        }
        if (languages.isEmpty()) return metadata;
        JsonObject root = JsonParser.parseString(new String(metadata, StandardCharsets.UTF_8)).getAsJsonObject();
        root.add("language", languages);
        return GSON.toJson(root).getBytes(StandardCharsets.UTF_8);
    }

    private byte[] combine(String path, List<Version> versions) {
        Version top = versions.getFirst();
        if (path.equals("pack.png") || versions.stream().allMatch(v -> Arrays.equals(v.data(), top.data()))) return top.data();
        boolean json = KEYED.matcher(path).matches() || FONT.matcher(path).matches() || ATLAS.matcher(path).matches()
                || ITEM_MODEL.matcher(path).matches() || DEFINITION.matcher(path).matches();
        if (!json) {
            conflict(path, top.layer(), versions.stream().skip(1).filter(v -> !Arrays.equals(v.data(), top.data())).map(Version::layer).toList());
            return top.data();
        }
        JsonObject merged = null;
        String owner = null;
        for (Version version : versions) {
            JsonObject next;
            try {
                next = JsonParser.parseString(new String(version.data(), StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (RuntimeException e) {
                report.warn(version.layer(), path + "을(를) 읽을 수 없어 건너뜁니다: " + e.getMessage());
                continue;
            }
            if (merged == null) {
                merged = next;
                owner = version.layer();
            } else {
                add(path, merged, next, owner, version.layer());
            }
        }
        return merged == null ? top.data() : GSON.toJson(merged).getBytes(StandardCharsets.UTF_8);
    }

    private void add(String path, JsonObject high, JsonObject low, String owner, String layer) {
        if (KEYED.matcher(path).matches()) {
            for (String key : low.keySet()) if (!high.has(key)) high.add(key, low.get(key));
        } else if (FONT.matcher(path).matches()) {
            checkCharacters(path, high, low, owner, layer);
            append(high, low, "providers");
        } else if (ATLAS.matcher(path).matches()) {
            append(high, low, "sources");
        } else if (ITEM_MODEL.matcher(path).matches()) {
            mergeOverrides(path, high, low, owner, layer);
        } else {
            mergeDefinition(path, high, low, owner, layer);
        }
    }

    private static void append(JsonObject high, JsonObject low, String key) {
        JsonArray target = array(high, key);
        for (JsonElement element : array(low, key)) if (!target.contains(element)) target.add(element);
        high.add(key, target);
    }

    // ---- 1.21.3 이하: custom model data 목록 ----
    private void mergeOverrides(String path, JsonObject high, JsonObject low, String owner, String layer) {
        JsonArray highList = array(high, "overrides");
        JsonArray lowList = array(low, "overrides");
        if (!withoutKey(high, "overrides").equals(withoutKey(low, "overrides"))) conflict(path, owner, List.of(layer));
        if (highList.isEmpty() && lowList.isEmpty()) return;
        Map<JsonElement, JsonElement> byPredicate = new LinkedHashMap<>();
        for (JsonElement entry : lowList) byPredicate.put(entry.getAsJsonObject().get("predicate"), entry);
        for (JsonElement entry : highList) {
            JsonElement predicate = entry.getAsJsonObject().get("predicate");
            JsonElement old = byPredicate.remove(predicate); // 같은 번호 안에서 높은 쪽이 뒤에 와야 적용됨
            if (old != null && !old.equals(entry)) conflict(path + " " + predicate, owner, List.of(layer));
            byPredicate.put(predicate, entry);
        }
        // 클라이언트는 조건에 맞는 마지막 항목을 쓰므로 번호가 작은 것부터
        List<JsonElement> sorted = new ArrayList<>(byPredicate.values());
        sorted.sort(Comparator.comparingDouble(entry -> number(entry.getAsJsonObject().get("predicate"), "custom_model_data")));
        JsonArray result = new JsonArray();
        sorted.forEach(result::add);
        high.add("overrides", result);
    }

    // ---- 1.21.4 이상: items/*.json ----
    /** 같은 기준으로 나누는 range_dispatch나 select라면 항목끼리 합침 */
    private void mergeDefinition(String path, JsonObject high, JsonObject low, String owner, String layer) {
        if (high.get("model") instanceof JsonObject a && low.get("model") instanceof JsonObject b) {
            String type = type(a);
            String list = type.equals("range_dispatch") ? "entries" : type.equals("select") ? "cases" : null;
            String key = "entries".equals(list) ? "threshold" : "when";
            if (list != null && type.equals(type(b)) && settings(a, list).equals(settings(b, list))) {
                Map<JsonElement, JsonElement> entries = new LinkedHashMap<>();
                for (JsonElement entry : array(a, list)) entries.put(normal(entry.getAsJsonObject().get(key)), entry);
                for (JsonElement entry : array(b, list)) {
                    JsonElement old = entries.putIfAbsent(normal(entry.getAsJsonObject().get(key)), entry);
                    if (old != null && !old.equals(entry)) {
                        conflict(path + " " + key + "=" + entry.getAsJsonObject().get(key), owner, List.of(layer));
                    }
                }
                JsonArray result = new JsonArray();
                entries.values().forEach(result::add);
                a.add(list, result);
                if (!a.has("fallback") && b.has("fallback")) a.add("fallback", b.get("fallback"));
                return;
            }
        }
        if (!high.equals(low)) conflict(path, owner, List.of(layer));
    }

    private static JsonObject settings(JsonObject model, String list) {
        JsonObject copy = withoutKey(withoutKey(model, list), "fallback");
        copy.addProperty("type", type(model));
        for (String key : new String[] {"property"}) {
            if (copy.has(key)) copy.addProperty(key, copy.get(key).getAsString().replaceFirst("^minecraft:", ""));
        }
        if (!copy.has("index")) copy.addProperty("index", 0);
        if (!copy.has("scale")) copy.addProperty("scale", 1.0);
        return copy;
    }

    private static String type(JsonObject model) {
        return model.has("type") ? model.get("type").getAsString().replaceFirst("^minecraft:", "") : "";
    }

    /** 1과 1.0을 같은 값으로 봄 */
    private static JsonElement normal(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()
                ? new com.google.gson.JsonPrimitive(value.getAsDouble()) : value;
    }

    // ---- 폰트 ----
    /** 두 팩이 같은 사용자 정의 문자를 쓰면 한쪽 그림이 보이지 않음 */
    private void checkCharacters(String path, JsonObject high, JsonObject low, String owner, String layer) {
        JsonArray known = array(high, "providers");
        JsonArray fresh = new JsonArray();
        for (JsonElement provider : array(low, "providers")) if (!known.contains(provider)) fresh.add(provider);
        Set<Integer> shared = characters(known);
        shared.retainAll(characters(fresh));
        if (!shared.isEmpty()) {
            String list = String.join(", ", shared.stream().limit(5).map(c -> String.format("U+%04X", c)).toList());
            conflict(path + " 문자 " + list + (shared.size() > 5 ? " 외 " + (shared.size() - 5) + "개" : ""), owner, List.of(layer));
        }
    }

    private static Set<Integer> characters(JsonArray providers) {
        Set<Integer> result = new TreeSet<>();
        for (JsonElement element : providers) {
            JsonObject provider = element.getAsJsonObject();
            for (JsonElement row : array(provider, "chars")) row.getAsString().codePoints().forEach(result::add);
            if (provider.get("advances") instanceof JsonObject advances) {
                advances.keySet().forEach(key -> key.codePoints().forEach(result::add));
            }
        }
        result.removeIf(c -> Character.getType(c) != Character.PRIVATE_USE);
        return result;
    }

    // ---- 내부 ----
    private void conflict(String what, String winner, List<String> losers) {
        conflicts.add(what + " → " + winner + " 사용 (제외: " + String.join(", ", losers) + ")");
    }

    private static JsonArray array(JsonObject object, String key) {
        return object.get(key) instanceof JsonArray array ? array : new JsonArray();
    }

    private static JsonObject withoutKey(JsonObject object, String key) {
        JsonObject copy = object.deepCopy();
        copy.remove(key);
        return copy;
    }

    @SuppressWarnings("SameParameterValue")
    private static double number(JsonElement predicate, String key) {
        return predicate instanceof JsonObject object && object.has(key) ? object.get(key).getAsDouble() : 0;
    }

    private static String lower(String text) { return text.toLowerCase(Locale.ROOT); }
}
