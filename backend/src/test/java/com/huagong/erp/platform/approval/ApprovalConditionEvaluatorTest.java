package com.huagong.erp.platform.approval;

import com.huagong.erp.platform.approval.service.ApprovalConditionEvaluator;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ApprovalConditionEvaluatorTest {

    private static final Map<String, String> VALUES = Map.of(
            "amount", "1500",
            "biztype", "PURCHASE_ORDER",
            "bizno", "CG-001",
            "payload.urgent", "true",
            "payload.supplier.level", "A",
            "payload.region", "华东");

    @Test
    void supportsAndOrAndParentheses() {
        assertThat(ApprovalConditionEvaluator.evaluate(
                "amount > 1000 AND bizType = PURCHASE_ORDER", VALUES)).isTrue();
        assertThat(ApprovalConditionEvaluator.evaluate(
                "amount < 1000 OR payload.urgent = true", VALUES)).isTrue();
        assertThat(ApprovalConditionEvaluator.evaluate(
                "(amount < 1000 OR amount > 1400) AND payload.region = '华东'", VALUES)).isTrue();
        assertThat(ApprovalConditionEvaluator.evaluate(
                "amount < 1000 AND (payload.urgent = true OR bizNo = CG-001)", VALUES)).isFalse();
    }

    @Test
    void supportsNestedPayloadAndContains() {
        assertThat(ApprovalConditionEvaluator.evaluate(
                "payload.supplier.level = A", VALUES)).isTrue();
        assertThat(ApprovalConditionEvaluator.evaluate(
                "bizNo contains CG", VALUES)).isTrue();
        assertThat(ApprovalConditionEvaluator.evaluate(
                "payload.region contains 华", VALUES)).isTrue();
    }

    @Test
    void rejectsInvalidExpressions() {
        assertThatThrownBy(() -> ApprovalConditionEvaluator.validate("amount >"))
                .isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> ApprovalConditionEvaluator.validate(
                "amount > 1 AND (bizType = PURCHASE_ORDER"))
                .isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> ApprovalConditionEvaluator.validate("unknownField = 1"))
                .isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> ApprovalConditionEvaluator.validate("amount = abc"))
                .isInstanceOf(RuntimeException.class);
    }
}
