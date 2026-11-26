# M1-03 销售合同与明细

## 数据表

### sal_contract

合同编号、客户、主题、类型、状态、签订/开始/结束日期、负责人/部门、币种、税率、
未税金额、税额、含税金额、优惠、运费、合同总额、成本、毛利、付款条款、交货信息、备注。

### sal_contract_item

产品（M1 允许手填，预留 `product_id`）、规格、单位、数量、含税单价、税率、折扣率、
含税/未税/税额、成本价/成本额、交货日期、备注。

## 计算口径（全部 `DECIMAL(18,4)`，HALF_UP）

```
行含税金额 = 数量 × 含税单价 × (1 - 折扣率)
行未税金额 = 行含税金额 ÷ (1 + 行税率)
行税额     = 行含税金额 - 行未税金额
行成本     = 数量 × 成本价

合同总额   = Σ行含税金额 - 优惠金额 + 运费
合同未税   = 合同总额 ÷ (1 + 合同税率)
合同税额   = 合同总额 - 合同未税
合同成本   = Σ行成本
合同毛利   = 合同未税 - 合同成本
```

测试用例（10×100 九折 + 5×50，税率 13%，优惠 50，运费 20）：

| 指标 | 结果 |
|---|---|
| 含税总额 | 1120.0000 |
| 未税 | 991.1504 |
| 税额 | 128.8496 |
| 成本 | 750.0000 |
| 毛利 | 241.1504 |

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/sales/contracts` | `sal:contract:query` |
| GET | `/api/v1/sales/contracts/{id}` | `sal:contract:query` |
| POST | `/api/v1/sales/contracts` | `sal:contract:create` |
| PUT | `/api/v1/sales/contracts/{id}` | `sal:contract:update` |
| DELETE | `/api/v1/sales/contracts/{id}` | `sal:contract:delete` |
| POST | `/{id}/submit` | `sal:contract:status` |
| POST | `/{id}/activate` | `sal:contract:status` |
| POST | `/{id}/complete` | `sal:contract:status` |
| POST | `/{id}/close` | `sal:contract:status` |

## 状态流转

```
DRAFT --submit--> PENDING --activate--> ACTIVE --complete--> COMPLETED
  \______________________ close ______________________/ --> CLOSED
```

- 只有 `DRAFT` 可修改/删除
- 状态变更写审计日志
- V9 菜单：销售管理 → 合同列表，权限授予角色 1~4

## 其他规则

- 合同编号：`NumberRuleService.next("CONTRACT")`，如 `HT202611260001`
- 客户必须可见（复用客户数据范围）
- 合同数据范围：`owner_id` / `dept_id`
- 负责人/部门 = 创建人/创建人部门
- 税率/折扣率限制 0~1；数量/单价/成本非负

## 前端

- 列表：关键词/状态筛选、分页、详情、草稿编辑/删除
- 新增/编辑：客户选择、基础信息、动态明细行、实时汇总（含税/未税/税额/成本/毛利）
- 详情抽屉：合同资料、明细表、状态操作（提交/生效/完成/关闭）
- 截图：`shots/sales-contract.png`、`shots/sales-contract-detail.png`

## 验证

- `ContractControllerTest`：金额/税额/成本/毛利计算、状态流转、非草稿禁止修改、草稿删除
- 后端 **47 个测试**通过；前端 typecheck / lint 通过
- 浏览器实测：合同 `HT202611260001` 列表/详情/提交正常

## 后续（M1-04）

- 合同生效自动生成收款计划
- 收款登记与核销
- 合同执行跟踪
