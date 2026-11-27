# M15-02c 银行账户与银行对账

## 银行账户

### 数据表

`fin_bank_account`：账户名称、银行账号（唯一）、开户行、对应总账科目编码
（默认 `1002`）、币种、期初余额、状态、备注。

- 已存在银行流水的账户不能删除，只能停用
- 对应科目必须在会计科目表中存在

### 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/finance/bank-accounts` | `fin:bank:query` |
| GET | `/api/v1/finance/bank-accounts/options` | `fin:bank:query` |
| POST/PUT/DELETE | `/api/v1/finance/bank-accounts[/{id}]` | `fin:bank:create/update/delete` |

## 银行流水与对账

### 数据表

`fin_bank_statement`：银行账户、交易日期、收支方向（收入/支出）、金额、
对方单位、摘要、状态（未匹配/已匹配）、匹配凭证、匹配时间、备注。

### 匹配规则

- 匹配对象为**已过账记账凭证**中该银行账户对应科目的分录
- 收入流水匹配借方金额相等的凭证；支出流水匹配贷方金额相等的凭证
- 一张凭证只能匹配一条流水；一条流水只能匹配一张凭证
- 支持手动选择候选凭证，也支持自动匹配（仅当候选唯一时自动匹配）
- 已匹配流水不能修改/删除，需先取消匹配

### 对账汇总

`GET /api/v1/finance/bank-recon/summary?bankAccountId&to`

- 账面余额：该科目在截止日前所有已过账凭证的借方 - 贷方
- 流水余额：期初余额 + 收入流水 - 支出流水
- 差异：账面余额 - 流水余额
- 未匹配流水数

### 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET/POST | `/api/v1/finance/bank-recon/statements` | `fin:recon:query/create` |
| PUT/DELETE | `/api/v1/finance/bank-recon/statements/{id}` | `fin:recon:create/delete` |
| GET | `/api/v1/finance/bank-recon/statements/{id}/candidates` | `fin:recon:query` |
| POST | `/api/v1/finance/bank-recon/statements/{id}/match?voucherId=` | `fin:recon:match` |
| POST | `/api/v1/finance/bank-recon/statements/{id}/unmatch` | `fin:recon:unmatch` |
| POST | `/api/v1/finance/bank-recon/auto-match?bankAccountId=` | `fin:recon:match` |
| GET | `/api/v1/finance/bank-recon/summary` | `fin:recon:query` |

## 银行流水导入

- `GET /api/v1/finance/bank-recon/statements/template` 下载 Excel 模板
- `POST /api/v1/finance/bank-recon/statements/import?bankAccountId=` 上传 `.xlsx`
- 列名：交易日期、收支方向、金额、对方单位、摘要
- 收支方向支持“收入/支出”或 `IN/OUT`
- 先整表校验，存在错误行时整批不导入，返回行级错误
- 导入后流水状态为未匹配，可直接参与自动/手动对账

## 前端

- 财务 → 银行账户：列表、新增/编辑/删除，维护对应科目与期初余额
- 财务 → 银行对账：选择账户、账面/流水/差异/未匹配汇总卡、流水列表
- 新增流水、Excel 导入、查看候选凭证、匹配、取消匹配、自动匹配、删除未匹配流水

## 验证

- `BankReconTest`
  - 凭证：借测试银行存款 500、贷应收账款 500
  - 收入流水 500 → 候选 1 张、账面 500、流水 500、差异 0
  - 匹配后未匹配数 0
  - 新增支出 100 → 流水余额 400、差异 100、自动匹配 0 条
  - 取消匹配后未匹配数 2
  - 非法收支方向 → `A0400`
  - Excel 导入 2 行（收入 300、支出 100）→ 流水余额 200
  - 非法日期/方向/金额 → 返回 3 条行级错误，整批不导入
- 浏览器验证
  - 银行账户列表显示测试账户与对应科目 `1003`
  - 对账页汇总卡：账面 500、流水 500、差异 0、未匹配 1
  - 点击“匹配”选择 `PZ000005` 后流水变为“已匹配”，匹配凭证号显示
- 后端全量 **122 个测试通过**；前端 `vue-tsc`、`pnpm build` 通过

## 已知限制

- 银行流水已支持 Excel 导入；银企直连（自动拉取流水）尚未实现
- 仅支持凭证匹配，未与收款单/付款单自动关联
- 不支持一对多、多对一拆分匹配
- 多币种已在 M15-02d 实现
