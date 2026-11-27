# ADR 0002：迁移到 Jackson 3

- 日期：2026-11-27
- 状态：已采纳
- 关联：ADR 0001（Spring Boot 4.2 升级）

## 背景

Boot 4.2 默认使用 Jackson 3（`tools.jackson.*`）。ADR 0001 为了规避 Long ID
精度与 `ObjectMapper` 注入差异，临时引入 `spring-boot-jackson2` 兼容模块并设置
`spring.http.converters.preferred-json-mapper=jackson2`。该配置在 Boot 4 中已废弃，
长期保留会与 Spring 7/Springdoc 3 的默认 JSON 链路分叉。

## 决策

- 移除 `spring-boot-jackson2` 依赖与 `preferred-json-mapper` 配置，改用 Boot 4 默认的 Jackson 3
- 迁移 import：
  - `com.fasterxml.jackson.databind.*` → `tools.jackson.databind.*`
  - `com.fasterxml.jackson.core.JsonProcessingException` → `tools.jackson.core.JacksonException`
  - `com.fasterxml.jackson.annotation.*` 保持不变（Jackson 3 仍使用 annotations 2.x）
- `ObjectNode#fieldNames()` 改为 `propertyNames()`
- 删除 `JacksonConfig`，改用 `spring.jackson.*` 配置：
  - `default-property-inclusion: non_null`
  - `serialization.write-dates-as-timestamps: false`
  - `time-zone: Asia/Shanghai`
- Long ID 继续显式使用 `@JsonSerialize(using = ToStringSerializer.class)`，不依赖全局 Long 字符串化（分页 total 等仍为数字）

## 结果

- 后端全量测试通过（含 MockMvc JSON 断言）
- Playwright E2E 通过（合同/库存/财务链路、账单、Passkey、MFA）
- CI/Security（含 Trivy、SBOM、promtool、Alertmanager 投递演练）通过
- 运行时 Jackson 3 版本由 Boot 4.2 BOM 管理；`jjwt-jackson` 与 WebAuthn4J 内部仍使用 Jackson 2，
  两者互不共享 `ObjectMapper`，不冲突

## 后续

- 当 JJWT 与 WebAuthn4J 升级到 Jackson 3 后，可移除剩余 Jackson 2 传递依赖
- 新增对外 DTO 的 Long ID 必须继续标注 `@JsonSerialize(ToStringSerializer.class)`
- 若后续需要全局 Long 序列化策略，必须先区分“ID”和“数字指标”，避免分页/统计字段被字符串化
