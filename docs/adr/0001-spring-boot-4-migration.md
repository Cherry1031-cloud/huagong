# ADR 0001：升级 Spring Boot 4.2 / Spring Framework 7

- 日期：2026-11-27
- 状态：已采纳

## 背景

Spring Boot 3.5.16 使用 Spring Framework 6.2.19。Spring 6.2 已进入停止维护阶段，OSV 报告两个 critical 漏洞（XSLT View 路径限制导致 RCE、SSE 渲染问题），6.x 没有修复版本，只能升级到 Spring 7。

## 决策

- 父 POM 升级到 **Spring Boot 4.2.0**（Spring Framework 7.1.0、Tomcat 11、Jackson 3 默认）
- 使用 `spring-boot-starter-aspectj` 替代 Boot 4 中已重命名的 `spring-boot-starter-aop`
- MyBatis-Plus 使用 `mybatis-plus-spring-boot4-starter`
- Springdoc 升级到 3.x（Boot 4 兼容）
- 引入 `spring-boot-jackson2` 兼容模块，并设置
  `spring.http.converters.preferred-json-mapper=jackson2`，继续使用 Jackson 2 的
  `@JsonSerialize(ToStringSerializer)`（Long ID 字符串化）与现有 `ObjectMapper` 注入
- 更新 Boot 4 迁移后的包名：`UserDetailsServiceAutoConfiguration`、`Jackson2ObjectMapperBuilderCustomizer`、测试用 `AutoConfigureMockMvc`

## 结果

- 后端 163 个测试全部通过
- 7 条 Playwright E2E 在 Boot 4 后端上全部通过（含 Passkey）
- `/actuator/health` 与 `/v3/api-docs` 正常
- OSV 扫描后端依赖 0 个已知漏洞；原 `.trivyignore.yaml` 的 Spring 6.2 例外已删除

## 后续

- `preferred-json-mapper=jackson2` 在 Boot 4 中已标记 deprecated；后续可逐步把
  `com.fasterxml.jackson` 注解/注入迁移到 Jackson 3，再移除该兼容配置
- Boot 4 升级后需重新执行一轮 staging 压测与外部集成回归（支付/短信/SMTP）
