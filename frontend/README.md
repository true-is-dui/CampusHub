# CampusHub 前端

Vue 3、TypeScript 与 Element Plus 单页应用。应用、Vue 组件和测试执行严格类型检查，API 类型由后端 OpenAPI 生成。

运行和构建命令见[项目说明](../README.md)，业务行为见[需求规格](../docs/srs.md)，接口定义见[OpenAPI 契约](../docs/openapi.yaml)。

## 源码组织

| 目录 | 职责 |
| --- | --- |
| `views/` | 路由页面，组合业务组件、读取页面数据并处理导航 |
| `views/user/components/` | 资料编辑、实名认证、头像操作和公开资料面板 |
| `views/pickup/components/` | 订单概览、参与者卡片、评价表单与截止时间选择 |
| `components/layout/` | 导航、用户菜单与入口操作；`views/Layout.vue` 管理页面出口、会话边界及全局弹层 |
| `components/` | 跨页面复用的信誉卡片、评价列表与评分标签 |
| `composables/` | 分页请求、图片 Object URL 生命周期及签到反馈 |
| `store/` | 跨页面共享的登录用户、积分签到和通知状态 |
| `api/` | 请求客户端、会话与业务接口；`schema.d.ts` 为自动生成类型 |
| `utils/` | 日期格式及校区、订单状态等显示映射 |
| `styles/` | 跨页面反馈样式；组件外观就近保存在 Vue 单文件组件中 |

表单字段由 Element Plus Form 统一校验；可复用表单通过 `v-model` 或组件事件与页面协作。分页列表统一处理页码、每页条数和请求乱序，页面只提供业务查询条件。大厅连续加载和通知实时合并保留各自的请求流程。

积分余额与签到状态由 Pinia 维护，积分页订阅签到动作以刷新流水。图片预览在切换、关闭及组件卸载时释放 Object URL，并忽略失效请求的结果。业务组件保留原有 DOM 与样式，跨页面尺寸差异通过明确的组件变体表达。
