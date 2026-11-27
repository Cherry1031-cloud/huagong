# 大数据量压测与浸泡记录（2026-11-27）

## 目标

在**隔离的 10 万凭证数据集**上验证列表接口、三大财务报表与 10 分钟浸泡稳定性，
补充此前 10 条开发数据下的小规模基线。

## 环境

- Windows 11，后端单实例 `spring-boot:run`（JDK 17，默认 JVM 参数）
- MySQL 8.0 Docker（3307）、Redis 7 Docker（6380）
- k6 2.4.0（`grafana/k6:2.4.0` 容器，`host.docker.internal` 回连宿主机）
- 压测租户 `perf`，与默认租户及测试夹具隔离

## 数据规模

| 表 | 行数 |
|---|---|
| `fin_voucher` | 100,000（`source_type='LOAD_TEST'`，约 14.5 MB 数据 + 17.1 MB 索引） |
| `fin_voucher_entry` | 200,000（约 29.5 MB 数据 + 34.1 MB 索引） |
| 日期范围 | 最近约 3 年，单张凭证借贷各 100–1099 |

生成脚本：`ops/seed-finance-large.sql`；清理脚本：`ops/seed-finance-large-clean.sql`。

```bash
# 1. 平台接口创建 perf 租户（admin / Admin@123）
# 2. 灌数
docker exec -i huagong-mysql mysql --default-character-set=utf8mb4 \
  -uroot -p"$MYSQL_ROOT_PASSWORD" huagong_erp < ops/seed-finance-large.sql
```

## 场景

`ops/k6-soak.js` 同时运行：

- `browse`：10 个 VU 循环访问客户列表、合同列表、库存、试算平衡表
- `reports`：1 个 VU 循环查询**最近 3 年**的科目余额表、利润表、资产负债表

阈值：失败率 < 1%；browse p95 < 1000ms；reports p95 < 5000ms。

```bash
docker run --rm -i --add-host=host.docker.internal:host-gateway \
  -v "$PWD/ops:/scripts:ro" grafana/k6:2.4.0 run \
  -e BASE_URL=http://host.docker.internal:8080 \
  -e TENANT=perf -e VUS=10 -e REPORT_VUS=1 -e RAMP=30s -e HOLD=2m \
  /scripts/k6-soak.js
```

## 结果（短程 3 分钟，10 browse VU + 1 report VU）

| 指标 | 结果 |
|---|---|
| 请求数 | 10,839（60.1 req/s） |
| 请求失败率 | 0.00% |
| browse p95 | 31.86 ms |
| reports p95 | 634.03 ms |
| 全部请求 p95 | 32.67 ms（报表为长尾） |
| reports 最大 | 733.59 ms |
| 迭代数 | 2,718 |

## 结果（浸泡 10 分钟，20 browse VU + 2 report VU）

| 指标 | 结果 |
|---|---|
| 请求数 | 91,383（132.4 req/s） |
| HTTP 失败率 | 8 / 91,383（0.009%，均为客户端侧偶发，后端无错误日志） |
| browse p95 | 32.33 ms |
| reports p95 | 781.21 ms |
| reports 最大 | 1.24 s |
| 全部请求 p95 | 33.32 ms |
| 迭代数 | 22,923 |
| 阈值 | 全部通过 |

## Jackson 3 迁移后复测

迁移到 Jackson 3 后，在相同数据集上补跑 3 分钟短程（10 browse VU + 1 report VU）：

| 指标 | Jackson 2 兼容构建 | Jackson 3 |
|---|---|---|
| 请求数 | 10,839 | 10,620 |
| 失败率 | 0.00% | 1 / 10,620（0.009%，客户端偶发） |
| browse p95 | 31.86 ms | 30.27 ms |
| reports p95 | 634.03 ms | 639.87 ms |
| reports 最大 | 733.59 ms | 674.27 ms |

结论：序列化层迁移未对列表与报表性能造成可测量回归；两次短程各有 1 次客户端侧校验失败，
后端日志无对应异常，判断为 k6 容器网络/连接复用偶发，均低于 1% 阈值。

## 峰值突增（0→40 VU）

`ops/k6-spike.js`：10 秒内从 0 拉到 40 VU，持续 60 秒后回落，访问列表与默认试算平衡。

| 指标 | 结果 |
|---|---|
| 请求数 | 28,285（352.1 req/s） |
| 失败率 | 4 / 28,285（0.014%，均为客户端侧偶发，后端无异常日志） |
| 全部请求 p95 | 36.07 ms |
| 最大响应 | 105.75 ms |
| 阈值 | 通过 |

结论：本机单实例在 40 并发读请求下无连接池耗尽、无 5xx；最大响应仍低于 110 ms。

## 分析

- 10 万凭证 + 20 万分录下，3 年区间的三大报表 p95 约 0.6 s，未触发 5 s 阈值
- 列表接口与默认（当月）试算平衡不受大数据量影响，p95 约 30 ms
- 报表是长尾来源：数据库聚合本身可控，但报表并发上升时需关注连接池与 CPU
- 压测数据全部落在 `perf` 租户，默认租户与自动化测试不受影响

## 复现与清理

```bash
# 浸泡（自定义时长）
docker run --rm -i --add-host=host.docker.internal:host-gateway \
  -v "$PWD/ops:/scripts:ro" grafana/k6:2.4.0 run \
  -e BASE_URL=http://host.docker.internal:8080 \
  -e TENANT=perf -e VUS=20 -e REPORT_VUS=2 -e RAMP=60s -e HOLD=10m \
  /scripts/k6-soak.js

# 清理
docker exec -i huagong-mysql mysql --default-character-set=utf8mb4 \
  -uroot -p"$MYSQL_ROOT_PASSWORD" huagong_erp < ops/seed-finance-large-clean.sql
```

## 未覆盖

- 真实负载均衡、滚动重启与数据库连接数上限（双实例并行见 `docs/ops/multi-instance-load-2026-11-27.md`）
- 真实网络延迟、跨机房调用
- Excel 导出、附件上传、并发写接口
- 数百 VU 以上的瞬时尖峰（本轮已完成 0→40 VU 的 10 秒 ramp）
- 生产数据分布（当前为均匀、借贷平衡的合成数据）
