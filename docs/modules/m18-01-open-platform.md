# M18-01 开放平台 API Key 与只读接口

## API Key

### 数据表

`sys_api_key`：应用名称、Access Key、Secret 哈希、权限范围、状态、
最近调用时间、调用次数、备注。

- Secret 仅在创建/重置时返回一次，数据库只保存 SHA-256 哈希
- 权限范围：`READ_CUSTOMERS`、`READ_CONTRACTS`、`READ_RECEIVABLES`
- 重置密钥后旧 Secret 立即失效
- 停用的 Key 无法调用

### 管理接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/system/api-keys` | `system:openapi:query` |
| POST | `/api/v1/system/api-keys` | `system:openapi:create` |
| PUT/DELETE | `/api/v1/system/api-keys/{id}` | `system:openapi:update/delete` |
| POST | `/api/v1/system/api-keys/{id}/rotate` | `system:openapi:rotate` |

## 开放接口

请求头：

```
X-Api-Key: <Access Key>
X-Api-Secret: <Secret>
```

| 方法 | 路径 | 需要权限 |
|---|---|---|
| GET | `/api/open/v1/customers?current&size&keyword` | `READ_CUSTOMERS` |
| GET | `/api/open/v1/contracts?current&size&keyword` | `READ_CONTRACTS` |
| GET | `/api/open/v1/receivables?current&size` | `READ_RECEIVABLES` |

- 返回统一 `{code,msg,data,traceId}` 结构，`data` 为分页结果
- 客户返回编号、名称、等级、电话、状态
- 合同返回编号、主题、客户、状态、币种、原币/本位币金额
- 应收返回合同号、客户、计划日期、应收/已收/未收、状态
- 每个 Key 每分钟最多 120 次请求，超限返回 `A0409`
- Key 缺失/错误/停用返回 `A0400`，越权返回 `A0403`

## 前端

- 系统管理 → 开放平台（**仅平台租户管理员可见**）：Key 列表、创建/编辑/删除/重置
- 租户工作区不再显示开放平台菜单，平台专属菜单由 `platform_only` 控制
- 后端 API Key 管理接口只允许平台租户；历史租户 Key 在 `V73` 中统一停用
- 创建或重置后弹窗展示 Access Key 与 Secret，支持复制
- 列表显示权限范围、状态、调用次数、最近调用时间
- 页面顶部展示接口路径与请求头说明

## 验证

- `OpenApiTest`
  - 仅 `READ_CUSTOMERS` 的 Key 可读客户，读合同返回 `A0403`
  - 错误 Secret 返回 `A0400`
  - 重置后旧 Secret 失效、新 Secret 可用
  - 非法权限范围 `A0400`
  - 停用 Key 调用被拒
- 后端全量测试通过；前端 `vue-tsc`、`pnpm build` 通过

## 已知限制

- 仅提供只读客户/合同/应收三个接口，未开放写入
- 单一租户上下文，多租户隔离尚未实现（M18-02）
- 未提供 OpenAPI 文档/SDK、IP 白名单、按秒限流
- Secret 哈希采用 SHA-256（高熵随机值），未做密钥加密存储
