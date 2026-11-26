# -*- coding: utf-8 -*-
"""Create M0/M1 implementation issues in GitHub and add them to Project #1."""
import json
import re
import subprocess
import sys

GH = r"C:\Program Files\GitHub CLI\gh.exe"
REPO = "Cherry1031-cloud/huagong"
OWNER = "Cherry1031-cloud"
PROJECT = "1"

ISSUES = [
    {
        "key": "M0-01",
        "title": "[M0-01] 初始化 monorepo、前后端工程与本地环境",
        "body": """## 目标
建立可运行的前后端工程与本地开发环境，作为后续所有模块的起点。

## 范围
- monorepo 目录：`frontend/`、`backend/`、`deploy/`、`docs/`、`tools/`
- 前端：从 Soybean Admin `example` 分支初始化（Vue3 + TS + Naive UI），删除演示页面
- 后端：Spring Boot 3.5 + Java 21 + Maven，接入 MyBatis-Plus、MySQL
- 根 README（启动步骤）、`.env.example`、`.editorconfig`

## 验收标准
- [ ] `pnpm dev` 前端可启动
- [ ] `mvn spring-boot:run` 后端可启动，`/actuator/health` 返回 UP
- [ ] 目录结构符合 `docs/modules/m0-m1-spec.md` §2
- [ ] README 能让新成员在 30 分钟内跑起来

## 依赖
无
""",
        "blocked_by": [],
    },
    {
        "key": "M0-02",
        "title": "[M0-02] 后端基座：统一响应、异常、日志、配置、OpenAPI",
        "body": """## 目标
搭建后端公共基座，统一所有接口的行为与错误处理。

## 范围
- `Result<T>`、`ErrorCode`、`BizException`、`GlobalExceptionHandler`
- 分页请求/响应、参数校验（Jakarta Validation）
- traceId 日志、请求耗时、慢 SQL 日志
- Jackson 配置（时间、金额、空值）
- springdoc / Knife4j OpenAPI
- MyBatis-Plus 配置（分页插件、乐观锁、逻辑删除、自动填充）

## 验收标准
- [ ] 任意接口返回 `{ code, message, data, traceId }`
- [ ] 业务异常/参数异常/未捕获异常分别返回正确 code
- [ ] OpenAPI 页面可访问，接口分组清晰
- [ ] 单元测试覆盖异常处理与分页

## 依赖
- M0-01
""",
        "blocked_by": ["M0-01"],
    },
    {
        "key": "M0-03",
        "title": "[M0-03] 数据库基座与 Flyway 迁移（sys_*）",
        "body": """## 目标
建立平台表结构与种子数据，所有环境通过迁移脚本初始化。

## 范围
- Flyway 基线；`sys_user/role/menu/user_role/role_menu/role_dept/dept/post/dict_type/dict_item/config/file/audit_log/login_log/number_rule`
- 公共字段：`tenant_id`、`created_at/updated_at/deleted_at/version`
- 索引：用户名、部门、角色、字典类型、业务编码
- 种子：admin 账号、超级管理员角色、基础菜单、常用字典、编号规则
- 字符集 utf8mb4，金额 `DECIMAL(18,4)`

## 验收标准
- [ ] 空库执行 `flyway migrate` 成功
- [ ] 种子数据可登录（密码 BCrypt）
- [ ] 表结构文档/ER 图更新到 `docs/`
- [ ] 重复执行迁移幂等

## 依赖
- M0-02
""",
        "blocked_by": ["M0-02"],
    },
    {
        "key": "M0-04",
        "title": "[M0-04] 认证登录与 JWT（登录/刷新/登出/me）",
        "body": """## 目标
实现安全的登录态，作为所有前端页面的入口。

## 范围
- `POST /auth/login`、`POST /auth/refresh`、`POST /auth/logout`、`GET /auth/me`
- 密码 BCrypt；登录失败计数与锁定；登录日志
- JWT 访问令牌 + 刷新令牌；登出加入黑名单（Redis）
- 验证码开关（配置项）
- 首次登录强制改密（可选，先预留字段）

## 验收标准
- [ ] 正确账号登录返回 token；错误账号返回统一错误码
- [ ] 无 token/过期 token 返回 401；刷新后可继续访问
- [ ] 登出后旧 token 失效
- [ ] 登录成功/失败写入 `sys_login_log`

## 依赖
- M0-03
""",
        "blocked_by": ["M0-03"],
    },
    {
        "key": "M0-05",
        "title": "[M0-05] RBAC 权限与数据范围",
        "body": """## 目标
实现"菜单/按钮可见 + 接口可访问 + 数据可见范围"三层权限。

## 范围
- `@RequiresPermission` 注解 + 拦截器/切面
- 角色-菜单、用户-角色；菜单类型 M/C/F
- 数据范围：ALL / DEPT / DEPT_AND_CHILD / SELF / CUSTOM
- MyBatis 拦截器自动拼接数据范围条件
- 越权返回 403；权限变更即时生效（缓存失效）

## 验收标准
- [ ] 无权限接口返回 403
- [ ] 不同角色登录后菜单/按钮不同
- [ ] 销售角色只能看到本人/本部门数据（按配置）
- [ ] 单元测试覆盖 5 种数据范围

## 依赖
- M0-04
""",
        "blocked_by": ["M0-04"],
    },
    {
        "key": "M0-06",
        "title": "[M0-06] 组织/用户/角色/菜单管理",
        "body": """## 目标
提供平台管理页面与接口，能独立完成组织与权限配置。

## 范围
- 部门树、岗位、用户、角色、菜单的 CRUD
- 用户分配角色、重置密码、启用/停用
- 角色配置菜单权限树与数据范围
- 菜单树排序、显示/隐藏、按钮权限标识
- 前端页面：`/system/user`、`/system/role`、`/system/menu`、`/system/dept`

## 验收标准
- [ ] 管理员可创建部门/岗位/用户/角色并分配
- [ ] 新用户登录后按角色看到对应菜单
- [ ] 菜单树拖拽/排序保持稳定
- [ ] 关键操作写入审计日志

## 依赖
- M0-05
""",
        "blocked_by": ["M0-05"],
    },
    {
        "key": "M0-07",
        "title": "[M0-07] 字典、编号规则、附件、审计日志",
        "body": """## 目标
补齐业务模块反复使用的平台能力。

## 范围
- 字典类型/字典项 CRUD + 缓存 + 前端下拉组件
- 编号规则引擎：前缀 + 日期 + 流水，按日/月/年重置，并发安全
- 附件上传/下载/预览（本地存储抽象，后续换 MinIO）
- 审计日志 AOP：模块、动作、before/after、操作人、IP、UA
- 登录日志查询

## 验收标准
- [ ] 客户/合同编号可按规则生成且并发不重复
- [ ] 字典变更后前端下拉即时更新
- [ ] 附件上传/下载/删除可用，大小与类型受限
- [ ] 审计日志能查到 before/after（敏感字段脱敏）

## 依赖
- M0-03
""",
        "blocked_by": ["M0-03"],
    },
    {
        "key": "M0-08",
        "title": "[M0-08] 前端基座：Soybean Admin 接入、登录、动态路由",
        "body": """## 目标
前端能登录、按后端返回的菜单渲染路由，并具备统一请求与错误处理。

## 范围
- 基于 Soybean Admin `example` 分支，移除演示页
- 登录页对接 `/auth/login`；Token 存储与刷新
- 动态路由由 `/auth/routes` 生成；按钮权限指令
- Axios 封装：统一错误码、401 跳转、traceId
- 布局/主题/多标签保留；首页占位
- 403/404 页面

## 验收标准
- [ ] 登录成功进入首页，刷新不掉登录
- [ ] 菜单与后端配置一致，无权限路由不可访问
- [ ] Token 过期自动刷新，刷新失败回登录页
- [ ] 生产构建 `pnpm build` 通过

## 依赖
- M0-01
- M0-04
""",
        "blocked_by": ["M0-01", "M0-04"],
    },
    {
        "key": "M1-01",
        "title": "[M1-01] 客户档案与联系人",
        "body": """## 目标
实现客户主数据与联系人，作为合同与后续模块的基础。

## 范围
- `crm_customer`、`crm_contact` 表与 CRUD
- 客户类型（单位/个人）、分类、等级、来源、行业、区域（字典）
- 客户编号自动生成 `KH-YYYYMMDD-0001`
- 列表：关键词、分类、等级、负责人、部门筛选；分页
- 详情：基本信息 + 联系人 Tab
- 导入/导出（EasyExcel，含错误行回传）
- 数据范围：按负责人/部门

## 验收标准
- [ ] 新增/编辑/删除/恢复客户可用
- [ ] 客户编号唯一且按规则生成
- [ ] 一个客户可维护多个联系人，主联系人唯一
- [ ] 导入 1000 行成功，错误行返回原因
- [ ] 销售只能看到权限范围内客户

## 依赖
- M0-06
- M0-08
""",
        "blocked_by": ["M0-06", "M0-08"],
    },
    {
        "key": "M1-02",
        "title": "[M1-02] 客户跟进记录",
        "body": """## 目标
记录销售跟进过程，形成客户时间轴，并为后续提醒/提成分析提供数据。

## 范围
- `crm_follow_up` 表与 CRUD
- 跟进方式（电话/拜访/微信/邮件等，字典）
- 跟进内容、下次跟进时间、附件
- 客户详情时间轴；我的待跟进列表
- 跟进人默认当前用户，可指派

## 验收标准
- [ ] 客户详情按时间倒序展示跟进记录
- [ ] 可设置下次跟进时间并查询"今日/逾期"
- [ ] 跟进记录支持附件
- [ ] 非本人记录受数据范围限制

## 依赖
- M1-01
""",
        "blocked_by": ["M1-01"],
    },
    {
        "key": "M1-03",
        "title": "[M1-03] 合同与明细（含金额/毛利计算）",
        "body": """## 目标
实现合同主档与明细，金额计算准确，为收款、出库、提成提供源头。

## 范围
- `sal_contract`、`sal_contract_item` 表与 CRUD
- 合同编号 `HT-YYYYMMDD-0001`
- 明细行：产品名称（M1 允许手填，预留 product_id）、规格、单位、数量、含税单价、税率、折扣率、成本价、交货日期
- 金额计算：行金额、未税、税额、合同总额、成本、毛利
- 合同状态：草稿 → 待生效 → 生效执行 → 已完成 → 已关闭
- 乐观锁、软删除；草稿可删
- 列表/详情/编辑页

## 验收标准
- [ ] 合同金额/税额/成本/毛利计算正确，单元测试覆盖边界（0 数量、折扣、多税率）
- [ ] 明细增删改后汇总实时更新
- [ ] 并发编辑触发乐观锁提示
- [ ] 非草稿状态不可删除
- [ ] 合同详情展示客户、明细、金额汇总

## 依赖
- M1-01
""",
        "blocked_by": ["M1-01"],
    },
    {
        "key": "M1-04",
        "title": "[M1-04] 收款计划与合同状态流转",
        "body": """## 目标
合同生效后自动生成收款计划，支撑应收账款与后续提成计算。

## 范围
- `sal_payment_plan` 表与 CRUD
- 默认按 30% / 60% / 10% 生成，可手工调整
- 校验：比例合计 100%，金额合计等于合同总额
- 计划状态：待收款/部分/已收/逾期（M1 手工登记实收，M4 对接收款单）
- 合同状态流转：提交待生效、生效、关闭；状态变更写审计

## 验收标准
- [ ] 合同生效自动生成收款计划
- [ ] 比例/金额校验生效，非法保存被拦截
- [ ] 手工登记实收后状态正确变化
- [ ] 状态流转有权限控制与审计记录

## 依赖
- M1-03
""",
        "blocked_by": ["M1-03"],
    },
    {
        "key": "M1-05",
        "title": "[M1-05] 客户/合同列表、详情、导出与工作台卡片",
        "body": """## 目标
把 M1 的能力串成可日常使用的闭环，并在首页给出关键数字。

## 范围
- 合同列表：状态、客户、负责人、日期范围筛选；合计行
- 合同详情 360°：基本信息、明细、收款计划、变更记录
- 客户/合同导出 Excel
- 首页卡片：客户总数、本月新增、合同总额、待收款、逾期收款
- 空态、加载态、错误态

## 验收标准
- [ ] 合同列表筛选/分页/合计正确
- [ ] 详情页可看到明细与收款计划
- [ ] 导出文件字段与列表一致
- [ ] 首页卡片数字与列表口径一致
- [ ] 前端冒烟测试通过

## 依赖
- M1-03
- M1-04
""",
        "blocked_by": ["M1-03", "M1-04"],
    },
]


def run(args, check=True):
    p = subprocess.run(args, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if check and p.returncode != 0:
        print("CMD FAILED:", " ".join(args))
        print(p.stdout)
        print(p.stderr)
        sys.exit(1)
    return p


def main():
    key_to_num = {}
    created = []
    for issue in ISSUES:
        args = [
            GH, "issue", "create",
            "--repo", REPO,
            "--title", issue["title"],
            "--body", issue["body"],
            "--label", "needs-triage",
        ]
        p = run(args)
        url = p.stdout.strip().splitlines()[-1].strip()
        m = re.search(r"/issues/(\d+)$", url)
        if not m:
            print("Could not parse issue URL:", url, p.stderr)
            sys.exit(1)
        num = int(m.group(1))
        key_to_num[issue["key"]] = num
        created.append((issue["key"], num, url))
        print(f"created {issue['key']} -> #{num}")
        # add to project
        run([GH, "project", "item-add", PROJECT, "--owner", OWNER, "--url", url], check=False)

    print("\nAdding dependencies...")
    for issue in ISSUES:
        child = key_to_num[issue["key"]]
        for blk in issue["blocked_by"]:
            blocker = key_to_num[blk]
            run([GH, "issue", "edit", str(child), "--repo", REPO, "--add-blocked-by", str(blocker)], check=False)
            print(f"  #{child} blocked by #{blocker}")

    print("\nDone:")
    for key, num, url in created:
        print(f"{key}\t#{num}\t{url}")


if __name__ == "__main__":
    main()
