# M0-07 字典 / 编号规则 / 附件 / 审计日志

## 字典

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/system/dict-types` | `system:dict:query` |
| GET | `/api/v1/system/dict-types/all` | `system:dict:query` |
| POST/PUT/DELETE | `/api/v1/system/dict-types[/{id}]` | `system:dict:create/update/delete` |
| GET | `/api/v1/system/dict-items?type=...` | `system:dict:query` |
| POST/PUT/DELETE | `/api/v1/system/dict-items[/{id}]` | `system:dict:create/update/delete` |
| GET | `/api/v1/system/dicts/{type}` | 登录即可（下拉用，仅启用项） |

- 类型编码、`(type,value)` 唯一
- 字典项按 `sort, id` 排序
- 进程内缓存 `type:enabled` / `type:all`，写操作精确失效
- 删除字典类型时若仍有字典项则拒绝

## 编号规则

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/system/number-rules` | `system:number-rule:query` |
| POST/PUT/DELETE | `/api/v1/system/number-rules[/{id}]` | `number-rule:create/update/delete` |
| GET | `/api/v1/system/number-rules/{code}/preview` | `system:number-rule:query` |

规则字段：`prefix / datePattern / seqLength / resetCycle(DAILY|MONTHLY|YEARLY|NEVER)`。

- `preview` 不消耗流水
- `next(code)` 在事务内 `select ... for update`，并发安全
- 周期变化（跨天/月/年）自动从 1 重新开始
- 生成格式：`prefix + period + 补零流水`，如 `KH202611260001`
- 业务模块通过 `NumberRuleService.next(code)` 调用

已种子规则：`CUSTOMER(KH)`、`CONTRACT(HT)`、`RECEIPT(SK)`、`PAYMENT(FK)`、`INVOICE(FP)`。

## 附件

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/v1/files` | multipart，字段名 `file` |
| GET | `/api/v1/files/{id}` | 下载（Content-Disposition） |
| DELETE | `/api/v1/files/{id}` | 上传者或超管可删 |

- 存储抽象 `FileStorage`，当前实现 `LocalFileStorage`
- 配置：`app.file.root`（默认 `./data/files`）、`app.file.max-size`（默认 10MB）
- 对象键：`yyyy/MM/dd/{uuid}{ext}`，路径穿越校验
- 元数据：原始文件名、大小、Content-Type、SHA-256、上传人
- 上传大小同时受 `spring.servlet.multipart.max-file-size=10MB` 限制
- 后续换 MinIO 只需替换 `FileStorage` 实现

## 审计日志

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/system/audit-logs` | `system:audit:query` |
| GET | `/api/v1/system/login-logs` | `system:login-log:query` |

- 注解：`@AuditLog(module="dept", action="create")`
- 记录：模块、动作、HTTP 方法/路径、目标 ID（路径中的数字）、before/after JSON、操作人、IP、UA、时间
- `before` 为方法参数（过滤 Servlet/文件/绑定结果），`after` 为返回值或异常信息
- 敏感字段（password/token/secret）自动替换为 `***`
- JSON 超长截断 4000 字符
- 审计写入使用 `REQUIRES_NEW`：业务回滚不影响审计
- 切面顺序：权限（`@Order(1)`）→ 审计（`@Order(2)`），无权限的请求不会被记为成功操作
- 已覆盖：部门/用户/角色/菜单的写操作

## 测试

- `PlatformSupportTest`：字典 CRUD + 缓存失效、编号预览/递增/周期重置、文件上传/下载/删除、审计日志与登录日志查询
- `NumberRuleConcurrencyTest`：8 线程 × 10 次，80 个编号无重复
- 后端当前共 **37 个测试**通过

## 已知边界

- 字典缓存为进程内，多实例需换 Redis 或本地缓存失效广播
- 审计 before/after 为“参数 + 返回值”，不是数据库行级快照；后续可在 Service 层补充旧值
- 文件本地存储适合单机；生产建议 MinIO/S3
