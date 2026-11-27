# 多实例并行压测记录（2026-11-27）

## 目标

验证两个后端实例共享 MySQL/Redis 时的读写一致性、JWT 互通与定时任务互斥，
补齐此前“单实例压测”未覆盖的横向扩展场景。

## 环境

- 两个 `spring-boot:run` 实例：8080、8081
- 共享 MySQL 8.0（3307）与 Redis 7（6380）
- 压测租户 `perf`：10 万凭证 / 20 万分录（见 `load-test-soak-2026-11-27.md`）
- k6 2.4.0 容器，`ops/k6-multi.js` 按 VU/迭代轮询两个实例

## 定时任务互斥

多实例共享调度时，以下任务通过 Redis 锁保证同一窗口只有一个实例执行
（`SchedulerLock`，锁不可用时跳过本轮而不是重复执行）：

| 任务 | 锁键 | TTL |
|---|---|---|
| 租户日结（自动续费/逾期） | `huagong:scheduler:billing-daily` | 30 分钟 |
| 催缴发件箱投递 | `huagong:scheduler:dunning-dispatch` | 10 分钟 |
| 自动扣款 | `huagong:payment:auto-charge:lock` | 10 分钟 |

## 压测

```bash
docker run --rm -i --add-host=host.docker.internal:host-gateway \
  -v "$PWD/ops:/scripts:ro" grafana/k6:2.4.0 run \
  -e BASE_URLS=http://host.docker.internal:8080,http://host.docker.internal:8081 \
  -e TENANT=perf -e VUS=20 -e DURATION=2m /scripts/k6-multi.js
```

| 指标 | 结果 |
|---|---|
| 请求数 | 25,513（210.8 req/s） |
| 失败率 | 0.00% |
| 全部请求 p95 | 39.23 ms |
| 最大响应 | 647 ms |
| 迭代数 | 6,378 |
| 两个实例 | 8080、8081 的 4 类请求全部成功 |

两个实例的校验项均为 100% 成功，说明 JWT 在共享密钥下互通、Redis/MySQL 共享正常。

## 跨实例读写一致性

- 在 8081 创建客户 `MultiCheck-*`，随后携带同一 JWT 在 8080 按关键字查询，返回 `total=1` 且 ID 一致
- 反向在 8080 创建客户 `MultiReverse-*`，在 8081 查询同样返回 `total=1` 且 ID 一致
- 两次写入均返回 `code=0000`，ID 以字符串返回（Jackson 3 下 Long 精度保持）

说明：多实例共享数据库与 Redis，JWT 无状态，不依赖粘性会话；定时任务由 Redis 锁互斥。

## 限制

- 未部署真正的负载均衡器/健康检查摘除；k6 直接轮询两个实例
- 未测试共享文件存储、WebSocket/SSE 粘性会话
- 未模拟实例滚动重启与数据库主从切换
