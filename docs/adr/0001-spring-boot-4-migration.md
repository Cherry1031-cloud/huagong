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
- 迁移初期临时引入 `spring-boot-jackson2` 兼容模块以缩短升级路径；该临时措施已在
  ADR 0002 中移除，最终使用 Boot 4 默认的 Jackson 3
- 更新 Boot 4 迁移后的包名：`UserDetailsServiceAutoConfiguration`、`Jackson2ObjectMapperBuilderCustomizer`、测试用 `AutoConfigureMockMvc`

## 结果

- 后端 163 个测试全部通过
- 7 条 Playwright E2E 在 Boot 4 后端上全部通过（含 Passkey）
- `/actuator/health` 与 `/v3/api-docs` 正常
- OSV 扫描后端依赖 0 个已知漏洞；原 `.trivyignore.yaml` 的 Spring 6.2 例外已删除

## 后续

- Jackson 2 兼容层已在 ADR 0002 中移除；后续随 JJWT/WebAuthn4J 升级可清理剩余 Jackson 2 传递依赖
- Boot 4 升级后需重新执行一轮 staging 压测与外部集成回归（支付/短信/SMTP）
