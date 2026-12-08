# 打印模板（通用能力）

所有业务服务通过 `services/common` 暴露打印模板接口：

```text
/api/v1/{service}/print-templates                 GET 模板列表（可按 bizType 过滤）
/api/v1/{service}/print-templates/{id}            GET 模板详情（含内容）
/api/v1/{service}/print-templates                 POST 新增模板
/api/v1/{service}/print-templates/{id}            PUT 修改模板
/api/v1/{service}/print-templates/{id}            DELETE 停用模板
/api/v1/{service}/print-templates/{id}/render     POST 渲染
```

单体额外提供：

```text
/api/v1/system/print-templates/{id}/pdf           POST 服务端 PDF
```

`{service}` 取 `service.tenant.service-name`，例如 `crm`、`finance`。

## 模板定义

```json
{
  "bizType": "SALES_CONTRACT",
  "code": "default",
  "name": "销售合同默认模板",
  "content": "<h1>{{customer}}</h1><p>{{amount}}</p>",
  "status": 1
}
```

- 同一租户、同一 `bizType + code` 唯一；重复创建返回 A0409
- 内容上限 200000 字符；停用模板不出现在列表且不能渲染
- 占位符语法：`{{key}}`，key 允许字母、数字、`_`、`.`、`-`

## 渲染

```json
{
  "data": { "customer": "上海某某有限公司", "amount": "1000.00" }
}
```

响应：

```json
{
  "content": "<h1>上海某某有限公司</h1><p>1000.00</p>",
  "missingKeys": []
}
```

- 替换值统一做 HTML 转义（`& < > " '`），避免模板注入脚本
- 数据中缺失的占位符会替换为空字符串，并在 `missingKeys` 中返回
- 模板内容本身按原样输出，调用方需确保模板由受信管理员维护

## 服务端 PDF

`POST /api/v1/system/print-templates/{id}/pdf`，请求体与渲染接口相同，
响应为 `application/pdf` 附件。

- A4、16mm 页边距；模板 HTML 外层包裹基础表格/标题样式
- 中文字体按以下顺序查找，也可用 `PRINT_PDF_FONT_PATH` 覆盖：
  `simhei.ttf`、`Deng.ttf`、DroidSansFallbackFull.ttf、wqy-microhei.ttf
- 后端 Docker 镜像已安装 `fonts-droid-fallback`；未找到字体且内容含非 ASCII
  字符时返回 A0400，避免生成乱码 PDF
- 前端 `PrintTemplateModal` 增加“下载 PDF”，与浏览器“打印”并存

## 存储与运维

- 表 `<service>_print_template` 在路由后的数据库中首次访问时创建，与自定义
  字段/outbox 表同一模式；备份/克隆会包含
- 尚未实现：可视化模板设计器、Word 导出、条形码/二维码、分页与复杂打印样式
- 服务端 PDF 目前只在单体提供，`services/common` 的服务级打印接口尚未接入
