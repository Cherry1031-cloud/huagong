# 大表时间分区

日期：2026-12-03  
决策：ADR 0003（Schema 隔离 + 时间分区）

## 已分区表

| 表 | 分区字段 | 分区 |
|---|---|---|
| `sys_login_log` | `created_at` | p_history / p2026 / p2027 / pmax |
| `sys_audit_log` | `created_at` | p_history / p2026 / p2027 / pmax |
| `inv_inventory_transaction` | `occurred_at` | p_history / p2026 / p2027 / pmax |

主键已改为 `(id, 时间字段)`，满足 MySQL 分区要求。

## 分区边界

```text
p_history  < 2026-01-01
p2026      < 2027-01-01
p2027      < 2028-01-01
pmax       其余数据
```

`pmax` 是兜底分区。必须在 2028 年前新增年度分区，否则数据都会进入 `pmax`。

## 新增年度分区

每年 12 月前执行一次，例如新增 2028：

```sql
ALTER TABLE `sys_login_log`
    REORGANIZE PARTITION pmax INTO (
        PARTITION p2028 VALUES LESS THAN ('2029-01-01 00:00:00'),
        PARTITION pmax VALUES LESS THAN (MAXVALUE)
    );

ALTER TABLE `sys_audit_log`
    REORGANIZE PARTITION pmax INTO (
        PARTITION p2028 VALUES LESS THAN ('2029-01-01 00:00:00'),
        PARTITION pmax VALUES LESS THAN (MAXVALUE)
    );

ALTER TABLE `inv_inventory_transaction`
    REORGANIZE PARTITION pmax INTO (
        PARTITION p2028 VALUES LESS THAN ('2029-01-01 00:00:00'),
        PARTITION pmax VALUES LESS THAN (MAXVALUE)
    );
```

## 历史数据清理

按年删除分区比 `DELETE` 更快：

```sql
ALTER TABLE `sys_login_log` DROP PARTITION p_history;
ALTER TABLE `sys_audit_log` DROP PARTITION p_history;
```

删除前必须确认备份和合规保留要求。

## 注意事项

- 分区裁剪依赖查询条件包含时间字段；按时间查询才能只扫对应分区
- `selectById(id)` 会扫描所有分区，日志类表不要按 id 做高频查询
- 生产执行 `ALTER TABLE ... PARTITION BY` 会重建表，先备份并安排在维护窗口
- 每租户独立 Schema 后，每个 Schema 都要执行本迁移
- 不能按 `tenant_id` 分区代替 Schema 隔离
