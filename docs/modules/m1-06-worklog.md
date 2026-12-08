# M1-06 每日工作日志与客户意向

## 目标

按“员工 + 日期”查看当天客户工作：跟进了哪些客户、什么方式、是否意向客户，
并统计当天新增客户。解决原来只有“本人今日/逾期提醒”、经理看不到团队当天
拜访情况的问题。

## 数据

### crm_customer.intent_level

V105 增加，字典 `customer_intent`：

| 值 | 含义 |
|---|---|
| HIGH | 高意向 |
| MEDIUM | 中意向 |
| LOW | 低意向 |
| DEAL | 已成交 |
| LOST | 已流失 |

与原有 `level`（A 重点 / B 普通 / C 潜在，客户价值分级）是两个维度。

### 数据来源

- 跟进记录：`crm_follow_up.created_at` 落在所选日期
- 客户意向/等级：`crm_customer.intent_level` / `level`
- 新增客户：`crm_customer.created_at` 落在所选日期

## 接口

| 方法 | 路径 | 权限 |
|---|---|---|
| GET | `/api/v1/crm/work-logs?date=YYYY-MM-DD&ownerId=&type=&current=&size=` | `crm:worklog:query` |

返回：

```json
{
  "summary": {
    "date": "2026-12-08",
    "followUpCount": 12,
    "visitCount": 4,
    "customerCount": 8,
    "highIntentCustomerCount": 3,
    "newCustomerCount": 2
  },
  "records": {
    "records": [
      {
        "customerName": "某某化工",
        "customerLevel": "A",
        "customerIntent": "HIGH",
        "type": "VISIT",
        "content": "上门拜访，确认下月采购计划",
        "ownerName": "张三",
        "createdAt": "2026-12-08 10:20:00"
      }
    ],
    "total": 12,
    "current": 1,
    "size": 20
  }
}
```

## 规则

- `date` 不传默认今天；只查单日
- 始终套用登录人的数据范围：销售只看本人，经理看本部门及下级，管理员看全部
- `ownerId` 只在数据范围内进一步筛选；选了范围外员工结果为空
- `type` 可选，按跟进方式过滤
- 统计口径：
  - 跟进次数 = 当天跟进记录数
  - 拜访次数 = 当天 `type=VISIT` 的记录数
  - 覆盖客户 = 当天有跟进的不同客户数
  - 高意向客户 = 覆盖客户中 `intent_level=HIGH` 的数量
  - 新增客户 = 当天新建、且在当前数据范围内的客户数
  - 新签合同 = 当天 `sign_date` 的合同数，金额取合同含税总额
  - 收款 = 当天 `sal_receipt_record.received_at` 的收款笔数与金额
  - 考勤异常 = 当天打卡状态为 `LATE` 或 `EARLY` 的次数
- 返回 `employees`：按员工汇总当天跟进、拜访、客户、新增客户、合同数与
  合同金额、提交审批数、收款笔数/金额、考勤异常数，点击员工行可下钻
- `GET /api/v1/crm/work-logs/export` 导出同一筛选条件下的 Excel
- 菜单“客户管理 → 工作日志”（V105），权限授予 R_SUPER / R_ADMIN /
  R_SALES_MANAGER / R_SALES

## 前端

- 新页面 `/crm/work-log`（`views/crm/worklog`）：日期、员工、方式筛选，
  七个统计卡片 + 员工动态表 + 跟进明细表
- 客户列表增加“意向”列、筛选、表单字段和详情展示
- 原生 Android 增加“客户跟进”入口：今日/逾期列表 + 记录跟进（客户、方式、
  内容），版本 1.2.0

## 服务拆分

`services/crm` 同步支持：

- V2 迁移增加 `intent_level`
- `GET /api/v1/crm/work-logs`
- 管理员/销售经理可看团队，其他角色固定只看本人；服务侧令牌没有部门树，
  部门范围仍由单体应用保证

## 验证

- `FollowUpControllerTest` 新增工作日志用例：统计口径、意向标记、方式过滤
- `CrmApiTest` 新增服务侧工作日志用例
- 前端 typecheck 通过
- Android `assembleRelease` 通过（1.2.0 / versionCode 101）

## 待办

- 按周/月汇总与趋势图
- 缺卡/未打卡口径尚未纳入考勤异常
- 跟进附件、定位签到
- 服务拆分侧补齐部门数据范围
