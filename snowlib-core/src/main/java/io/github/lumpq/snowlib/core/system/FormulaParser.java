package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.math.Maths;
import io.github.lumpq.snowlib.system.Formula;
import org.bukkit.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 글로 적은 계산식을 한 번 읽어 노드로 바꿈. 우선순위가 낮은 연산부터 내려가며 읽음 */
final class FormulaParser {
    /** 비교 기호와 헷갈리지 않게, 이름으로 시작하고 공백이 없는 것만 치환자로 봄 */
    private static final Pattern PLACEHOLDER = Pattern.compile("<[A-Za-z_][A-Za-z0-9_-]*(:[^<>\\s]*)*>");

    record Scope(LivingEntity self, LivingEntity target, Map<String, Double> values) {}

    @FunctionalInterface
    interface Node {
        double eval(Scope scope);
    }

    /** 변수와 함수, 치환자를 찾아 주는 곳 */
    interface Lookup {
        double variable(String name, Scope scope);

        Formula.Function function(String name);

        double placeholder(String text, Scope scope);
    }

    record Compiled(String text, Node node) implements Formula {
        @Override
        public double eval(LivingEntity self, LivingEntity target, Map<String, Double> values) {
            double value = node.eval(new Scope(self, target, values));
            return Double.isFinite(value) ? value : 0;
        }
    }

    private final String text;
    private final Lookup lookup;
    private int at;

    private FormulaParser(String text, Lookup lookup) {
        this.text = text;
        this.lookup = lookup;
    }

    static Formula parse(String text, Lookup lookup) {
        FormulaParser parser = new FormulaParser(text, lookup);
        Node node = parser.ternary();
        parser.space();
        if (parser.at < text.length()) throw parser.error("읽을 수 없는 부분");
        return new Compiled(text, node);
    }

    private IllegalArgumentException error(String reason) {
        return new IllegalArgumentException("수식 '" + text + "'의 " + (at + 1) + "번째 글자: " + reason);
    }

    // ---- 연산 ----
    private Node ternary() {
        Node condition = or();
        if (!take("?")) return condition;
        Node yes = ternary();
        if (!take(":")) throw error("? 뒤에는 :이 필요합니다");
        Node no = ternary();
        return scope -> condition.eval(scope) != 0 ? yes.eval(scope) : no.eval(scope);
    }

    private Node or() {
        Node left = and();
        while (take("||")) {
            Node a = left;
            Node b = and();
            left = scope -> a.eval(scope) != 0 || b.eval(scope) != 0 ? 1 : 0;
        }
        return left;
    }

    private Node and() {
        Node left = compare();
        while (take("&&")) {
            Node a = left;
            Node b = compare();
            left = scope -> a.eval(scope) != 0 && b.eval(scope) != 0 ? 1 : 0;
        }
        return left;
    }

    private Node compare() {
        Node a = sum();
        for (String operator : List.of(">=", "<=", "==", "!=", ">", "<")) {
            if (!take(operator)) continue;
            Node b = sum();
            return switch (operator) {
                case ">=" -> scope -> a.eval(scope) >= b.eval(scope) ? 1 : 0;
                case "<=" -> scope -> a.eval(scope) <= b.eval(scope) ? 1 : 0;
                case "==" -> scope -> a.eval(scope) == b.eval(scope) ? 1 : 0;
                case "!=" -> scope -> a.eval(scope) != b.eval(scope) ? 1 : 0;
                case ">" -> scope -> a.eval(scope) > b.eval(scope) ? 1 : 0;
                default -> scope -> a.eval(scope) < b.eval(scope) ? 1 : 0;
            };
        }
        return a;
    }

    private Node sum() {
        Node left = product();
        while (true) {
            Node a = left;
            if (take("+")) {
                Node b = product();
                left = scope -> a.eval(scope) + b.eval(scope);
            } else if (take("-")) {
                Node b = product();
                left = scope -> a.eval(scope) - b.eval(scope);
            } else {
                return left;
            }
        }
    }

    private Node product() {
        Node left = unary();
        while (true) {
            Node a = left;
            if (take("*")) {
                Node b = unary();
                left = scope -> a.eval(scope) * b.eval(scope);
            } else if (take("/")) {
                Node b = unary();
                left = scope -> {
                    double by = b.eval(scope);
                    return by == 0 ? 0 : a.eval(scope) / by;
                };
            } else if (take("%")) {
                Node b = unary();
                left = scope -> {
                    double by = b.eval(scope);
                    return by == 0 ? 0 : a.eval(scope) % by;
                };
            } else {
                return left;
            }
        }
    }

    private Node unary() {
        if (take("-")) {
            Node a = unary();
            return scope -> -a.eval(scope);
        }
        space();
        if (at < text.length() && text.charAt(at) == '!' && !text.startsWith("!=", at)) {
            at++;
            Node a = unary();
            return scope -> a.eval(scope) == 0 ? 1 : 0;
        }
        return power();
    }

    private Node power() {
        Node a = value();
        if (!take("^")) return a;
        Node b = unary(); // 오른쪽부터 계산: 2 ^ 3 ^ 2 = 2 ^ 9
        return scope -> Math.pow(a.eval(scope), b.eval(scope));
    }

    // ---- 값 ----
    private Node value() {
        space();
        if (at >= text.length()) throw error("값이 필요합니다");
        char c = text.charAt(at);
        if (c == '(') {
            at++;
            Node inner = ternary();
            if (!take(")")) throw error(")가 필요합니다");
            return inner;
        }
        if (c == '<') {
            Matcher tag = PLACEHOLDER.matcher(text).region(at, text.length());
            if (!tag.lookingAt()) throw error("치환자는 <이름> 형식이어야 합니다");
            at = tag.end();
            String placeholder = tag.group();
            return scope -> lookup.placeholder(placeholder, scope);
        }
        if (c == '{') {
            int end = text.indexOf('}', at);
            if (end < 0) throw error("}가 필요합니다");
            String name = text.substring(at + 1, end).trim();
            at = end + 1;
            return scope -> lookup.variable(name, scope);
        }
        if (Character.isDigit(c) || c == '.') return number();
        if (Character.isLetter(c) || c == '_') return name();
        throw error("알 수 없는 글자 '" + c + "'");
    }

    private Node number() {
        int start = at;
        while (at < text.length() && (Character.isDigit(text.charAt(at)) || text.charAt(at) == '.')) at++;
        try {
            double value = Double.parseDouble(text.substring(start, at));
            return scope -> value;
        } catch (NumberFormatException e) {
            throw error("숫자가 아닙니다: " + text.substring(start, at));
        }
    }

    /** 점이 나온 뒤에는 stat.plugin:name처럼 :도 이름에 넣음. 삼항 연산의 :는 앞뒤에 공백을 둠 */
    private Node name() {
        int start = at;
        boolean dotted = false;
        while (at < text.length()) {
            char c = text.charAt(at);
            if (c == '.') dotted = true;
            else if (!Character.isLetterOrDigit(c) && c != '_' && !(c == ':' && dotted && at + 1 < text.length() && Character.isLetter(text.charAt(at + 1)))) break;
            at++;
        }
        String name = text.substring(start, at);
        if (!take("(")) {
            if (name.equals("true") || name.equals("false")) return scope -> name.equals("true") ? 1 : 0;
            if (name.equals("pi")) return scope -> Math.PI;
            return scope -> lookup.variable(name, scope);
        }
        List<Node> args = new ArrayList<>();
        if (!take(")")) {
            do args.add(ternary()); while (take(","));
            if (!take(")")) throw error(")가 필요합니다");
        }
        Formula.Function function = lookup.function(name);
        if (function == null) throw error("알 수 없는 함수 " + name);
        Node[] nodes = args.toArray(Node[]::new);
        return scope -> {
            double[] values = new double[nodes.length];
            for (int i = 0; i < nodes.length; i++) values[i] = nodes[i].eval(scope);
            return function.apply(values);
        };
    }

    private void space() {
        while (at < text.length() && Character.isWhitespace(text.charAt(at))) at++;
    }

    private boolean take(String symbol) {
        space();
        if (!text.startsWith(symbol, at)) return false;
        at += symbol.length();
        return true;
    }

    // ---- 기본 함수 ----
    static Formula.Function builtin(String name) {
        return switch (name) {
            case "min" -> args -> reduce(args, Math::min);
            case "max" -> args -> reduce(args, Math::max);
            case "clamp" -> args -> Math.max(args[1], Math.min(args[2], args[0]));
            case "floor" -> args -> Math.floor(args[0]);
            case "ceil" -> args -> Math.ceil(args[0]);
            case "round" -> args -> args.length > 1 ? Math.round(args[0] * Math.pow(10, args[1])) / Math.pow(10, args[1]) : Math.round(args[0]);
            case "abs" -> args -> Math.abs(args[0]);
            case "sqrt" -> args -> Math.sqrt(args[0]);
            case "pow" -> args -> Math.pow(args[0], args[1]);
            case "log" -> args -> Math.log(args[0]);
            case "exp" -> args -> Math.exp(args[0]);
            case "sin" -> args -> Math.sin(Math.toRadians(args[0]));
            case "cos" -> args -> Math.cos(Math.toRadians(args[0]));
            case "lerp" -> args -> Maths.lerp(args[0], args[1], args[2]); // 시작, 끝, 0~1
            case "reduce" -> args -> Maths.reduce(args[0], args[1], args.length > 2 ? args[2] : 100); // 피해, 방어력, 절반이 되는 방어력
            case "softcap" -> args -> Maths.softCap(args[0], args[1], args.length > 2 ? args[2] : 0.5); // 값, 기준, 넘는 만큼의 비율
            case "random" -> args -> {
                double low = args.length > 1 ? args[0] : 0;
                double high = args.length > 1 ? args[1] : args.length > 0 ? args[0] : 1;
                return low + Math.random() * (high - low);
            };
            default -> null;
        };
    }

    private static double reduce(double[] args, java.util.function.DoubleBinaryOperator operator) {
        double result = args[0];
        for (int i = 1; i < args.length; i++) result = operator.applyAsDouble(result, args[i]);
        return result;
    }
}
