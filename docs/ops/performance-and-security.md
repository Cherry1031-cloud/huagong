# 性能与安全加固

## 报表性能

原先科目余额表/利润表/资产负债表会把区间内全部凭证和分录加载进 JVM 再聚合。
现改为数据库聚合：

- `fin_voucher_entry` JOIN `fin_voucher` / `fin_account`
- `GROUP BY account`，只返回汇总行
- 资产负债表期初余额单独聚合后合并
- 按租户过滤，避免跨租户扫描
- 新增索引（V49）：
  - `fin_voucher(tenant_id, status, voucher_date)`
  - `fin_voucher_entry(tenant_id, voucher_id)`
  - `fin_voucher_entry(tenant_id, account_id)`

## 压测

提供 `ops/k6-smoke.js`：

```bash
k6 run -e BASE_URL=http://localhost:8080 ops/k6-smoke.js
```

场景：登录 → 客户列表 → 合同列表 → 试算平衡表 → 资产负债表。
默认 10 虚拟用户、持续 30 秒，阈值：

- 失败率 < 1%
- 95% 请求 < 1500ms

建议在 staging 环境先用真实规模数据（10 万凭证/分录）执行，再调整连接池与 JVM。

## 密码策略

新增统一密码策略：

- 长度 8–64
- 必须同时包含字母和数字
- 拒绝 `12345678`、`password` 等弱密码
- 应用于：创建用户、管理员重置密码、用户修改密码

## 备份恢复演练清单

1. 停止写入或进入维护窗口
2. `mysqldump` 全量备份并记录校验和
3. 在独立实例恢复备份
4. 校验关键表行数与金额汇总
5. 启动后端连接恢复库，抽查登录、合同、库存、报表
6. 记录恢复耗时（RTO）与可接受丢失窗口（RPO）
7. 恢复生产连接并解除维护

## 已完成

- MFA、密钥外置与多版本轮换、依赖漏洞扫描（Trivy/OSV）、上传类型/魔数/ClamAV 检测
- 数据库与上传文件恢复演练，Prometheus 4 条告警规则用 promtool 合成序列验证触发
- CI 已接入后端测试、前端构建、Playwright E2E、Trivy/SBOM/镜像扫描
- 本机 k6 基线：读接口 10 VUs 下 85 req/s、p95 27ms；含 BCrypt 登录 42 req/s、p95 130ms，0 失败。详见 `docs/ops/load-test-2026-11-27.md`

## 仍待补

- 真实负载均衡、滚动重启、数据库主从切换与数百 VU 瞬时尖峰（本机已完成 10 万凭证 soak、0→40 VU 突增与双实例并行，见 `docs/ops/load-test-soak-2026-11-27.md`、`docs/ops/multi-instance-load-2026-11-27.md`）
- 链路追踪（日志已接入 Loki + Promtail）；Alertmanager 已做 webhook 投递演练，真实值班渠道按要求不接入
- 生产数据分布下的连接池/JVM 参数调优
