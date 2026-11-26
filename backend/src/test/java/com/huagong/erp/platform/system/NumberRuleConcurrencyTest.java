package com.huagong.erp.platform.system;

import com.huagong.erp.platform.number.dto.NumberRuleRequest;
import com.huagong.erp.platform.number.mapper.SysNumberRuleMapper;
import com.huagong.erp.platform.number.service.NumberRuleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class NumberRuleConcurrencyTest {

    @Autowired
    private NumberRuleService numberRuleService;

    @Autowired
    private SysNumberRuleMapper ruleMapper;

    @Test
    void generatesUniqueNumbersUnderConcurrency() throws Exception {
        String code = "TEST_CONC_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        Long id = numberRuleService.create(new NumberRuleRequest(
                code, "并发测试", "C", "", 6, "NEVER", 1));

        int threads = 8;
        int perThread = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<List<String>>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    List<String> numbers = new ArrayList<>();
                    for (int j = 0; j < perThread; j++) {
                        numbers.add(numberRuleService.next(code));
                    }
                    return numbers;
                }));
            }
            start.countDown();

            Set<String> all = new HashSet<>();
            for (Future<List<String>> future : futures) {
                all.addAll(future.get());
            }
            assertThat(all).hasSize(threads * perThread);
        } finally {
            pool.shutdownNow();
            ruleMapper.deleteById(id);
        }
    }
}
