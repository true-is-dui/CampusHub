# CampusHub

校园快递代取服务平台。用户通过实名认证后发布或承接代取，上传交付凭证，由发布方确认完成；有报酬服务使用平台积分结算，并支持双方评价与站内通知。

## 项目文档

- [需求规格](docs/srs.md)：业务范围、角色权限、状态流转与验收条件。
- [架构设计](docs/architecture.md)：模块协作、数据归属、事务边界与部署拓扑。
- [公共响应与异常规范](docs/contract.md)：响应结构、错误码、校验详情与公共数据表示。
- [OpenAPI 契约](docs/openapi.yaml)：由后端代码生成的具体接口定义。
- [软件工程 II 大作业归档](archive/software-engineering-ii/)：课程要求、历史文档与附件。

## 本地开发

需要 Java 17、Node.js 20、MySQL 8.0 和 Redis 8.2；下面使用 Maven Wrapper 和 Docker Compose。命令从仓库根目录执行。

1. 复制 `deploy/dev/.env.example` 为同目录的 `.env`，填写 MySQL 与 Redis 密码，然后启动开发依赖：

   ```sh
   docker compose --env-file deploy/dev/.env -f deploy/dev/docker-compose.yml up -d
   ```

   初始化 SQL 和演示数据只在空数据卷首次启动时执行。已有数据库不会因为重启容器重新导入。演示账号与数据说明见[开发种子脚本](deploy/dev/mysql/init/02-seed-dev.sql)。

2. 复制 `backend/src/main/resources/application-example.yaml` 为同目录的 `application-local.yaml`，填写对应的 MySQL、Redis 连接与独立 JWT 密钥，再启动后端：

   ```sh
   cd backend
   ./mvnw spring-boot:run
   ```

3. 在另一个终端启动前端：

   ```sh
   cd frontend
   npm ci
   npm run dev
   ```

通过 Vite 输出的本地地址打开页面，开发代理将 `/api` 请求转发到后端。端口、数据库连接和文件目录的默认值分别以 [Vite 配置](frontend/vite.config.ts)、[后端配置](backend/src/main/resources/application.yaml)及各环境模板为准。私有配置与上传内容已纳入 Git 忽略规则。

## 验证

从仓库根目录创建临时 MySQL、Redis 并执行全部后端验证：

```sh
bash backend/test-integration.sh
```

脚本使用正式 Schema 初始化一次性 MySQL，并启动独立 Redis；两者分配临时端口，退出时删除容器，不读取私有数据库配置。CI 使用同一入口。可以追加 Maven 参数，例如 `bash backend/test-integration.sh -Dtest=PickupExpiryTransactionTest -Djacoco.skip=true`。

不需要数据库的快速验证，在 `backend/` 中运行：

```sh
./mvnw verify
```

该命令运行单元测试、Web 层测试、OpenAPI 一致性检查和覆盖率检查。设置 `CAMPUSHUB_TEST_DB_URL`、`CAMPUSHUB_TEST_DB_USERNAME`、`CAMPUSHUB_TEST_DB_PASSWORD` 后，才会额外执行真实 MySQL 事务测试；未设置连接时这些测试跳过。事务测试需要以 [Schema](backend/src/main/resources/schema.sql) 初始化的独立测试库，会清理测试数据，不应连接日常开发或部署数据库。CI 提供隔离 MySQL 执行这些测试。

真实 MySQL 测试覆盖注册、实名认证、发布、接单、完成与评价的业务链，以及并发审核、签到、扣分、接单、结算和事务回滚。Redis 测试覆盖会话轮换、重放撤销、过期及并发退出；Web 层测试负责输入、授权与响应契约。

前端在 `frontend/` 中运行：

```sh
npm run types:check
npm test
npm run build
```

`types:check` 检查生成类型与 OpenAPI 一致；`build` 先执行 `vue-tsc` 严格类型检查，再构建静态资源。日常开发可单独运行 `npm run typecheck`。Vitest 使用 happy-dom 和 Vue Test Utils 验证会话切换、路由授权、请求错误处理、上传序列化、登录注册表单和代取发布交互；网络边界使用模拟响应，表单校验与组件使用实际实现。浏览器完整业务验收仍按需求规格中的验收条件执行。

## 接口契约维护

修改 Controller、DTO、校验或接口元数据后，在 `backend/` 中重新导出：

```sh
./mvnw -Dtest=OpenApiContractTest -Dopenapi.check=false test
cp target/openapi.yaml ../docs/openapi.yaml
```

导出在测试 Web 上下文中进行，不需要数据库或线上服务。测试校验路由覆盖、鉴权声明、分页、上传字段、图片响应、公共数据类型及 Schema 引用；正常 `verify` 还会比较生成结果与已提交契约。

导出后在 `frontend/` 中同步生成 TypeScript 类型：

```sh
npm run types:generate
npm run typecheck
```

OpenAPI 3.1 定义与 `frontend/src/api/schema.d.ts` 随对应代码一起提交。接口参数、响应和枚举类型由生成文件派生；上传 API 将类型明确的表单对象转换为 `FormData`。两份生成文件均通过命令维护。

需要查看运行中的定义时，可在本地启用 `OPENAPI_ENABLED=true`，通过 API 基址下的 `/v3/api-docs.yaml` 获取；运行时默认关闭文档端点。

## 持续集成与部署

GitHub Actions 根据[变更过滤规则](.github/filters.yml)运行受影响组件的检查。主分支的应用变更通过验证后部署对应镜像，普通文档修改不触发应用构建和部署。应用编排、数据库初始化及网关配置位于 [deploy](deploy/)，各环境参数通过配置模板与私有配置管理。

已有数据库的结构变更由 [迁移脚本](deploy/migrations/) 单独执行，每份脚本执行一次，执行顺序与数据前提见脚本说明。CD 更新应用镜像，数据库迁移由部署人员安排；新建数据库直接使用当前初始化 Schema。
