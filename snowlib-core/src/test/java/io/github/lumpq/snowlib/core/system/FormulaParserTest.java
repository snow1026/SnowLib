package io.github.lumpq.snowlib.core.system;

import io.github.lumpq.snowlib.system.Formula;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FormulaParserTest {
    private static final FormulaParser.Lookup LOOKUP = new FormulaParser.Lookup() {
        @Override
        public double variable(String name, FormulaParser.Scope scope) {
            Double value = scope.values().get(name);
            return value != null ? value : name.equals("stat.plugin:power") ? 7 : name.equals("stat.example/power") ? 9 : 0;
        }

        @Override
        public Formula.Function function(String name) { return FormulaParser.builtin(name); }

        @Override
        public double placeholder(String text, FormulaParser.Scope scope) { return text.equals("<var:kills>") ? 12 : text.length(); }
    };

    private static double eval(String text) { return FormulaParser.parse(text, LOOKUP).eval(null, null, Map.of("level", 3.0, "x", 5.0)); }

    @ParameterizedTest
    @CsvSource(delimiter = '~', value = {
            "1 + 2 * 3 ~ 7", "(1 + 2) * 3 ~ 9", "2 ^ 3 ^ 2 ~ 512", "-2 ^ 2 ~ -4", "10 - 4 - 3 ~ 3", "100 / 10 / 5 ~ 2", "7 % 4 ~ 3", "1 / 0 ~ 0",
            "level * 2 ~ 6", "level>2 ? 10 : 20 ~ 10", "level < 2 ? 1 : level == 3 ? 5 : 6 ~ 5", "x >= 5 && level != 3 ~ 0", "x > 9 || level <= 3 ~ 1", "!0 + !5 ~ 1",
            "min(4, 2, 8) + max(1, 9) ~ 11", "clamp(15, 0, 10) ~ 10", "round(2.345, 2) ~ 2.35", "floor(-1.5) ~ -2", "abs(-3) ~ 3", "sqrt(16) ~ 4",
            "stat.plugin:power + 1 ~ 8", "{stat.example/power} * 2 ~ 18", "<var:kills> * 2 ~ 24", "x<9 ~ 1", "true + false ~ 1", ".5 * 4 ~ 2"
    })
    void calculates(String text, double expected) { assertEquals(expected, eval(text), 1e-9, text); }

    @ParameterizedTest
    @ValueSource(strings = {"", "1 +", "(1", "1 2", "foo(", "없는함수(1)", "1 ? 2", "* 3", "{a", "1..2", "a $ b"})
    void rejects(String text) { assertThrows(IllegalArgumentException.class, () -> eval(text), text); }

    @Test
    void randomStaysInRange() {
        for (int i = 0; i < 1000; i++) {
            double value = eval("random(2, 5)");
            assertTrue(value >= 2 && value < 5);
        }
    }

    @Test
    void infiniteBecomesZero() { assertEquals(0, eval("exp(10000)")); }
}
