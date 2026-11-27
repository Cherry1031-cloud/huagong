# 数据库恢复演练记录（2026-11-27）

## 目的

验证 `mysqldump` 备份可在独立库完整恢复，且关键业务表行数与源库一致。

## 环境

- MySQL 8.0，Docker 容器 `huagong-mysql`（本机 3307 → 3306）
- 源库 `huagong_erp`
- 演练库 `huagong_restore_drill`（演练后已删除）
- 备份文件：`tmp-downloads/restore-drill-20261127-152518.sql.gz`（1.4 MB，未提交）

## 步骤

```bash
# 1. 备份
docker exec huagong-mysql mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" \
  --single-transaction --routines --triggers --default-character-set=utf8mb4 huagong_erp \
  | gzip > restore-drill.sql.gz

# 2. 建演练库并恢复
docker exec huagong-mysql mysql -uroot -p"$MYSQL_ROOT_PASSWORD" \
  -e "CREATE DATABASE huagong_restore_drill CHARACTER SET utf8mb4;"
gunzip -c restore-drill.sql.gz | docker exec -i huagong-mysql mysql -uroot -p"$MYSQL_ROOT_PASSWORD" huagong_restore_drill

# 3. 对比行数，删除演练库
```

## 结果

| 指标 | 源库 | 恢复库 | 结果 |
|---|---|---|---|
| 表数量 | 80 | 80 | 一致 |
| `sys_user` | 11 | 11 | 一致 |
| `sal_contract` | 10 | 10 | 一致 |
| `fin_voucher` | 9 | 9 | 一致 |

- 恢复过程无报错，演练库已删除。
- `docker-compose.monitoring.yml` 与 `alerts.yml` 通过配置校验（BackendDown、5xx、JVM 堆、连接池四条规则）。

## 上传文件恢复

```bash
tar -czf files-backup.tar.gz -C backend/data files
mkdir -p files-restore && tar -xzf files-backup.tar.gz -C files-restore
diff <(cd backend/data/files && find . -type f -print0 | sort -z | xargs -0 sha256sum) \
     <(cd files-restore/files && find . -type f -print0 | sort -z | xargs -0 sha256sum)
```

结果：12 个文件全部恢复，源/恢复目录 SHA-256 列表完全一致，备份包 4 KB。

## 未覆盖

- 未执行生产 `.env.prod` 的 `backup.sh`（需要生产环境变量）
- 未恢复 Redis
- 未记录 RTO/RPO；未在恢复库启动后端做端到端登录验证
- Prometheus 告警已用 `promtool` 对 4 条规则做合成序列触发测试（`SUCCESS`），但未在真实 Prometheus 实例上对接 Alertmanager 演练
- Docker Desktop 容器无法回连宿主机，k6 改用 Windows 二进制在宿主机执行，结果见 `docs/ops/load-test-2026-11-27.md`

## 后续

- 每季度至少执行一次，并补充文件恢复与恢复后登录验证
- 生产环境记录实际 RTO/RPO 与备份保留周期
