package com.huagong.erp.platform.report;

import com.huagong.erp.platform.report.custom.ComputedExpression;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ComputedExpressionTest {

    private final Set<String> fields = Set.of("amount", "cost", "trade_date");

    private BigDecimal eval(String expression, Map<String, BigDecimal> values) {
        return ComputedExpression.parse(expression, fields).eval(values);
    }

    @Test
    void evaluatesArithmeticAndFunctions() {
        Map<String, BigDecimal> values = Map.of(
                "amount", new BigDecimal("1200"),
                "cost", new BigDecimal("800"),
                "trade_date", new BigDecimal("20261209"));

        assertThat(eval("ROUND((amount - cost) / amount * 100, 1)", values))
                .isEqualByComparingTo("33.3");
        assertThat(eval("IF(amount > cost, amount - cost, 0)", values))
                .isEqualByComparingTo("400");
        assertThat(eval("IF(amount < cost, 1, 0)", values)).isEqualByComparingTo("0");
        assertThat(eval("MAX(amount, cost, 500)", values)).isEqualByComparingTo("1200");
        assertThat(eval("MIN(amount, cost)", values)).isEqualByComparingTo("800");
        assertThat(eval("ABS(cost - amount)", values)).isEqualByComparingTo("400");
        assertThat(eval("YEAR(trade_date)", values)).isEqualByComparingTo("2026");
        assertThat(eval("MONTH(trade_date)", values)).isEqualByComparingTo("12");
    }

    @Test
    void rejectsUnknownFunctionsAndFields() {
        assertThatThrownBy(() -> eval("HACK(amount)", Map.of("amount", BigDecimal.ONE)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("不支持的函数");
        assertThatThrownBy(() -> eval("secret + 1", Map.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("不可用字段");
    }
}
