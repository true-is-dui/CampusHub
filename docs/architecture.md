# CampusHub 架构设计

版本：3.6

修订日期：2026-12-03

## 1. 系统结构

CampusHub 采用前后端分离、后端单体分层架构，本文定义模块协作、数据归属与运行边界。

| 层次 | 技术与职责 |
| --- | --- |
| 浏览器 | Vue 3、TypeScript、Vue Router、Pinia、Element Plus；页面、路由、会话及交互反馈 |
| 请求客户端 | Axios；统一 API 基址、Bearer 令牌与错误处理 |
| 后端 | Java 17、Spring Boot 3.5、Spring MVC、Spring Security；请求绑定、认证授权、业务编排 |
| 持久化 | MyBatis-Plus、MySQL 8.0 / InnoDB；查询、约束与本地事务 |
| 登录会话 | Spring Data Redis、Lettuce、Redis 8.2；刷新凭据轮换、会话撤销与自动过期 |
| 图片 | 本地文件系统保存内容，MySQL 保存元数据和业务引用 |
| 交付 | GitHub Actions、GHCR、Docker Compose；按变更范围检查和部署 |

后端源码顶层按业务域组织为 `user`、`verification`、`pickup`、`point`、`evaluation`、`notification` 和 `file`。各模块内聚 Controller、服务、Mapper、实体、DTO 和业务枚举；全局配置位于 `config`，认证适配位于 `security`。`common.error` 定义错误码和业务异常，`common.web` 负责响应结构、异常适配及请求编号，分页类型位于 `common`。

模块内部依赖方向为 Controller → Service → Mapper；跨模块通过公开服务接口协作，Mapper 由所属模块使用。接口按业务归属组织，URL 前缀与 Java 包结构独立；用户公开主页在 Controller 中按需组合用户资料与评价摘要。

条件查询、分页和简单更新由 Mapper 接口封装 Wrapper，并发状态迁移和余额条件更新使用 `resources/mapper/<模块>/` 下的 XML SQL，发布前的用户行锁使用 `FOR UPDATE` 查询；服务层检查影响行数、判定业务冲突并编排事务。更新仅写入当前操作负责的字段，避免覆盖其他操作已提交的数据。

前端按页面、组件、API 封装和用户状态组织；显示与路由控制不替代后端授权。

## 2. 业务模块与数据归属

| 模块 | 写入归属 | 协作职责 |
| --- | --- | --- |
| 账号与用户 | users、Redis 刷新会话 | 认证服务创建账号、核对密码、签发访问凭据并管理刷新会话；用户服务维护资料、实名状态、余额与签到日期 |
| 实名审核 | verification_reviews | 审核流程调用用户、积分、文件及通知服务 |
| 代取 | pickup_requests | 维护参与者、状态、截止时间及凭证引用；编排积分结算和通知 |
| 积分 | point_transactions | 定义积分变动及流水，通过用户服务调整余额 |
| 评价 | evaluations | 向代取服务读取参与关系与状态，写入评价并查询信誉统计 |
| 通知 | notifications | 创建通知，按接收人查询、统计与标记已读 |
| 文件 | stored_files 与磁盘文件 | 校验文件、保存内容与元数据、读取文件；业务服务先判定访问权 |

```mermaid
flowchart TD
    Review[实名审核] --> User[用户]
    Review --> Point[积分]
    Review --> File[文件]
    Review --> Notice[通知]
    Evaluation[评价] --> Pickup[代取]
    Evaluation --> User
    Evaluation --> Notice
    Pickup --> User
    Pickup --> Point
    Pickup --> File
    Pickup --> Notice
    Point --> User
    User --> File
    Auth[账号认证] --> Notice
    Timer[定时调度] --> Pickup
```

公开评价通过评价服务聚合读取，不回写用户表中的统计缓存；代取不反向依赖评价。文件元数据中的业务追踪字段不承担授权职责。

## 3. 数据模型

完整字段、索引、检查约束及外键以 [Schema](../backend/src/main/resources/schema.sql) 为定义来源。[部署初始化脚本](../deploy/prod/mysql/init/01-schema.sql)保留同样的建表定义，由调用方选择数据库；修改表结构时同步各环境初始化脚本。

```mermaid
erDiagram
    users ||--o{ verification_reviews : submits
    users ||--o{ pickup_requests : publishes_or_accepts
    users ||--o{ point_transactions : owns
    users ||--o{ evaluations : reviews_or_receives
    users ||--o{ notifications : receives
    users ||--o{ stored_files : uploads
    stored_files ||--o{ verification_reviews : material
    stored_files ||--o{ pickup_requests : credential_or_proof
    pickup_requests ||--o{ evaluations : business_reference
    pickup_requests ||--o{ point_transactions : related_pickup
```

图中的代取与评价、积分关联包含业务逻辑引用，不表示每条关系都有数据库外键。用户头像也通过文件 ID 引用文件元数据。

用户名、已认证学号有唯一约束；评价以业务类型、业务 ID、评价者的组合唯一约束限制重复提交。用户余额有非负检查约束。代取按状态、截止时间索引支持到期扫描。

## 4. 事务与并发

### 4.1 事务边界

| 操作 | 同一本地事务内的数据库写入 |
| --- | --- |
| 注册 | 用户与欢迎通知 |
| 提交实名认证 | 审核记录、文件元数据、用户认证状态及通知 |
| 审核通过 | 用户实名状态、审核结果、初始积分与流水及通知 |
| 发布代取 | 代取、文件元数据、有报酬扣分与流水及通知 |
| 接单与凭证上传 | 状态或凭证引用、相关文件元数据及通知 |
| 确认完成 | 完成状态、接单方积分与流水及通知 |
| 取消 | 取消状态、发布方退款及流水 |
| 评价 | 评价与接收方通知 |

Spring 事务在业务服务层开启，跨服务调用沿用同一事务。积分服务写流水，用户服务执行余额变更；积分结算不反向修改代取状态。

文件内容保存在持久卷中。元数据插入失败时文件服务立即删除本次新建的文件；外层业务事务回滚时，通过事务完成回调删除本次新建的文件。事务提交后保留文件，清理失败记录告警。数据库及上传卷共同构成需要持久保留的数据。

### 4.2 状态和余额竞争

代取接单、取消及完成使用“ID + 预期旧状态”的条件更新，业务操作要求影响一行才继续。取消只在状态更新成功时退款；确认完成只在状态更新成功时入账，重复调用返回冲突。

实名认证提交先将用户状态从未认证或已驳回条件更新为审核中，再写入材料与申请；审核以待审核状态作条件更新，成功后才更新用户身份和赠送积分。发布代取先锁定已认证用户行，再插入关联记录与扣分，避免并发发布时由外键共享锁升级为排他锁引发死锁。

积分余额以旧余额作为条件更新，签到额外要求最近签到日期不是当天。条件不满足时返回冲突并回滚当前业务事务。评价依靠唯一约束处理并发重复提交。

### 4.3 到期取消

Spring 定时调度默认每 30 秒调用代取服务，一轮按截止时间和 ID 取最多 100 条已到期的待接单记录。每条记录使用独立事务，重新读取状态和截止时间，再执行条件取消与退款。失败记录保留待接单状态并记录错误，后续轮次重试；单条失败不终止本轮其余处理。

接单入口同时校验截止时间：到期时取消并退款，然后返回到期冲突。只有专用到期异常不触发事务回滚，其他异常仍回滚。发布方取消复用同一取消退款逻辑。

大厅在分页查询中排除到期记录；详情只读，自动处理按固定周期与每轮上限推进，取消落库存在调度延迟。

## 5. 接口与授权

业务 API 基址为 `/api/v1`，业务接口返回 JSON，图片接口返回二进制内容。

### 5.1 身份与权限

访问令牌使用 Bearer 请求头。Spring Security 的过滤器链与 JWT Resource Server 完成验签、有效期检查和身份恢复，当前用户来自 SecurityContext。安全配置按 HTTP 方法与路径声明公开访问、登录和管理员权限，业务服务判断实时认证状态与资源参与关系。注册、登录、会话刷新、头像，以及大厅、详情和公开信誉等读接口允许匿名进入；会话刷新独立校验刷新凭据。密码使用 BCrypt 哈希。

用户名密码校验由 AuthenticationManager、DaoAuthenticationProvider 和 UserDetailsService 协作完成，Controller 使用 AuthenticationPrincipal 注入业务身份。访问令牌为有效期 15 分钟的 JWT，携带用户编号和身份快照；登录与刷新时读取当前用户状态后，通过框架 JwtEncoder 签发，由 JwtDecoder 验证。前端只在内存中保存访问令牌。认证与授权失败由安全框架的响应入口输出公共错误结构，请求编号在安全过滤器链之前生成。

### 5.2 刷新会话

账号模块拥有 Redis 刷新会话数据，专用存储类通过 Spring Data Redis 的 StringRedisTemplate 读写；Redis 原子脚本保存在资源文件中。Lettuce 作为连接客户端，相关依赖版本由 Spring Boot 管理。

每次登录创建独立会话，记录用户编号、当前刷新凭据的哈希、已经使用的凭据哈希和绝对到期时间。刷新凭据由会话标识与密码学安全随机值组成，Redis 保存哈希用于校验。会话 TTL 截止于登录后第 7 天，轮换保持该到期时间。

刷新时先验证凭据并读取当前用户资料、准备访问令牌，再原子校验当前凭据、记录其已使用状态并写入新凭据哈希，轮换成功后返回新令牌。已使用凭据重放时原子撤销整个会话。无法匹配的随机凭据只导致认证失败。退出校验所属会话凭据后撤销会话；同一浏览器重新登录时替换原会话。数据库用户读取与 Redis 会话操作按顺序执行，核心业务事务仍由 MySQL 管理。

刷新凭据由 HttpOnly、Secure、SameSite=Strict、限定认证路径且无 Domain 属性的 Cookie 携带。认证写操作使用 Spring Security 的 Cookie CSRF 机制，CSRF Cookie 可由浏览器脚本读取，Axios 自动通过请求头提交。开发环境通过配置适配本机 HTTP；生产环境通过 HTTPS 访问。认证凭据响应使用 Cache-Control: no-store。

前端在同一页面、同一登录会话内合并续期请求，并通过 Web Locks 串行化同源标签页的登录、续期和退出操作。标签页通过会话变更通知同步登录、切换账号和退出；通知只传递会话变更标识。登录会话变化时清理旧页面与通知，加载当前用户资料后重新检查路由权限；访问令牌续期保留会话标识与页面状态。请求绑定发起时的登录会话，自动续期只重试尚未进入业务处理的认证失败请求一次。网络超时与业务失败按原请求结果处理。

Redis 使用持久化卷、AOF 和 noeviction 策略保存会话，通过专用网络及访问凭据限制访问。Redis 暂时不可用时，登录、续期与退出返回认证服务暂不可用；现有有效访问令牌仍可通过验签访问业务接口。

### 5.3 公共契约

具体接口由 Controller、DTO 与校验注解声明并导出 OpenAPI 3.1 定义，前端据此生成请求、响应和枚举类型。格式校验使用 Jakarta Validation，跨字段规则在请求模型中声明并关联字段，权限与状态判断留在业务服务；全局异常处理器把业务错误码和框架异常转换为公共错误响应。错误码使用 `HttpStatus` 表达 HTTP 状态。

请求过滤器生成请求编号，通过 `X-Request-Id`、JSON 响应体及日志上下文关联同一次请求。业务编号以字符串传输，计数和积分保持整数，可空字段显式保留 `null`。前端请求层提取成功数据、解析 JSON 与图片请求的错误，并按错误码处理会话失效和提示；页面使用生成类型消费业务数据。

## 6. 部署架构与交付边界

```mermaid
flowchart LR
    Browser[浏览器] -->|HTTPS| Gateway[Nginx 网关]
    Gateway -->|页面与静态资源| Frontend[前端容器]
    Gateway -->|业务 API| Backend[后端容器]
    Backend --> Database[(MySQL)]
    Backend --> Sessions[(Redis 刷新会话)]
    Backend --> Files[(文件持久卷)]
```

网关负责 HTTPS 终止、页面与 API 路由。前后端及 Redis 会话服务由 Compose 管理应用生命周期；数据库和网关独立维护。应用使用独立数据库及限定权限的账号，上传内容和 Redis 数据保存在各自持久卷中。

合入主分支后按受影响组件构建并部署容器镜像，镜像以提交版本标识；数据库初始化及基础设施变更独立于日常应用部署。

## 7. 关键技术取舍

| 决策 | 原因与影响 |
| --- | --- |
| 单体与 MySQL 本地事务 | 核心操作跨代取、用户余额、流水与通知，可在一个事务中表达一致性 |
| 虚拟积分结算 | 业务范围为校园协作积分，不引入支付网关及支付回调状态 |
| Redis 刷新会话 | TTL 管理会话寿命，原子轮换控制并发，撤销操作终止续期 |
| 数据库通知与低频轮询 | 通知持久化在 MySQL，页面定期查询未读数量 |
| 定时扫描加接单检查 | 无访问时也回收过期记录，入口检查阻止已到期接单；条件更新约束重复退款 |
| Code-First 接口规范 | 从路由、类型和校验声明导出契约，避免手写字段清单与实现分别维护 |
