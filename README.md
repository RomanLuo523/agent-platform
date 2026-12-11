<div align="center">

<img src="docs/images/logo.svg" width="72" alt="Agent Platform" />

# Agent Platform

**企业级智能体平台 · 开箱即用的 Agentic 应用构建、编排与运行底座**

聚合大模型、知识库（RAG）、技能 / MCP 工具与工作流，让 AI 能力快速融入业务。

</div>

---

## 这是什么

Agent Platform 是一套**前后端完整、开箱即用**的企业级智能体平台：

- **构建智能体**：可视化编排页配置人设、模型、知识库、技能、MCP、工作流挂载与高级模型参数，保存草稿 / 一键发布，通过 API Key 或飞书 / 微信等渠道对外提供服务；
- **运行智能体**：自主规划（ReAct 风格工具调用）与对话流（工作流驱动）两种执行模式，内置会话记忆、上下文变量、长期记忆召回；
- **治理与观测**：多租户与 RBAC、模型调用监控（Token / 成功率 / 失败率）、插件与渠道管理、安全审计。

> 前端基于 [vben-admin](https://github.com/vbenjs/vue-vben-admin) 深度定制；工作流编排能力参考了 [Coze Studio](https://github.com/coze-dev/coze-studio)（Apache-2.0）的设计。

## 界面速览

| 工作台 | 智能体列表 |
| --- | --- |
| ![工作台](docs/images/workbench.png) | ![智能体列表](docs/images/agent-list.png) |
| **可视化编排（配置 + 调试双栏）** | **对话流模式** |
| ![编排页](docs/images/agent-builder.png) | ![对话流模式](docs/images/agent-chatflow.png) |
| **知识库 / 文档（RAG）** | **模型管理** |
| ![知识库](docs/images/knowledges.png) | ![模型管理](docs/images/models.png) |
| **工作流** | **插件** |
| ![工作流](docs/images/workflow.png) | ![插件](docs/images/plugins.png) |
| **调用监控** | **智能问数** |
| ![调用监控](docs/images/monitor.png) | ![智能问数](docs/images/data-analysis.png) |

登录页与更多页面见 [`docs/images/`](docs/images/)（登录页 [login.png](docs/images/login.png)、MCP [mcp.png](docs/images/mcp.png)）。

## 核心功能

### 智能体
- **双执行模式**：自主规划（ReAct 工具调用链）与对话流（工作流严格编排）一键切换，编排页随模式联动
- **可视化编排**：人设与回复逻辑（提示词库 / AI 优化）、模型参数（温度 / TopP / 携带轮数 / 重复惩罚等高级项）、知识库、技能、MCP、工作流挂载、上下文变量、数据库挂载
- **开场白与建议**：欢迎语、预置问题（启用开关 / 排序 / 全部显示）
- **发布**：草稿自动保存、发布 / 取消发布、API Key 与飞书 / 企微 / 微信公众号等渠道接入

### 知识库（RAG）
- 文档上传、解析、切片、向量化与混合检索（向量 + 关键词融合）
- **召回测试**：输入问题查看命中切片与得分
- 支持表格 / 图片 / 音视频等多模态素材

### 工作流
- 可视化画布编排（节点 / 连线 / 参数 / 校验 / 试运行）
- 工作流与对话流双形态，发布版本管理

### 资源与集成
- **模型中心**：多供应商（OpenAI / DashScope / 智谱 / Ollama / DeepSeek / Gemini，全部走 OpenAI 兼容协议），连通性测试
- **MCP 与插件**：MCP 服务管理、结构化插件工具、被引用分析
- **数据源**：外部数据库接入、表结构浏览、只读查询

### 平台能力
- 多租户、RBAC（用户 / 角色 / 菜单）、调用监控与 CSV 导出
- 智能问数（NL2SQL + 图表）、图片生成 / 图片识别（OCR）、媒体处理
- ⌘K 全局命令面板、`/` 快捷聚焦搜索、骨架屏 / 空态 / 触屏可达等完整交互规范
- 设计系统：语义令牌（色彩 / 字阶 / 圆角 / 阴影 / 动效）、明暗双主题、`prefers-reduced-motion` 支持

## 技术栈

| 层 | 技术 |
| --- | --- |
| 后端 | Java 17 · Spring Boot 4 · Spring AI 2.1 · Spring AI Alibaba 2.1（Graph 工作流引擎）· MyBatis-Plus · Sa-Token（Redis 会话） |
| 存储 | MySQL 8 · PGVector（向量检索）· Redis 7 · S3 兼容对象存储（MinIO / RustFS） |
| 前端 | Vue 3 · TypeScript · Vite · Tailwind CSS v4 · Naive UI · vben-admin · Pinia |
| 工作流编辑器 | 自研 Vue 画布（设计参考 Coze Studio） |

## 快速开始（Docker 一键部署）

> 依赖：Docker 与 Docker Compose。

```bash
git clone https://github.com/RomanLuo523/agent-platform.git
cd agent-platform/docker
cp application-docker.example.yml application-docker.yml   # 按需调整配置
docker compose up -d
```

启动后访问 `http://localhost`（端口经 `AGENT_PLATFORM_HTTP_PORT` 调整）。

- MySQL 首次启动会自动导入 [`docs/db/agent-platform.sql`](docs/db/agent-platform.sql)（含菜单与角色授权）
- 静态字段加密密钥（AES）留空时自动生成并落盘，模型 API Key 等敏感配置一律密文存储
- 对象存储默认使用内置 RustFS（S3 兼容），可在 `application-docker.yml` 中替换为 MinIO / AWS S3

**默认管理员**：`admin / 123456`（本地开发兜底账户，生产环境务必修改）

## 本地开发

### 0. 启动中间件（Docker）

```bash
docker compose -f docs/docker/mysql/docker-compose.yml up -d     # MySQL 8，root/123456，库名 agent-platform
docker compose -f docs/docker/pgvector/docker-compose.yml up -d  # PGVector
docker compose -f docs/docker/redis/docker-compose.yml up -d     # Redis 7
docker compose -f docs/docker/minio/docker-compose.yml up -d     # MinIO（S3 兼容存储）
```

导入数据库：`mysql -h127.0.0.1 -uroot -p123456 agent-platform < docs/db/agent-platform.sql`

### 1. 后端（端口 8080）

依赖 JDK 17 与 Maven：

```bash
mvn clean install -DskipTests
mvn spring-boot:run -pl aip-server
```

模型供应商 API Key 通过环境变量或「模型管理」页面配置（密钥落库自动 AES 加密）：

```bash
export AI_DASHSCOPE_API_KEY=sk-xxx      # 按需，任选一家供应商即可
```

### 2. 前端（端口 5888，/api 代理到 8080）

依赖 Node.js 20+ 与 pnpm：

```bash
cd aip-ui
pnpm install
pnpm dev
```

浏览器打开 <http://localhost:5888>，使用 `admin / 123456` 登录。

> 工作流编辑器的设计参考源 `flow-ui/` 未随本仓库分发，运行不依赖它。

## 工程门禁

前端三道门禁（提交时经 lefthook 自动执行）：

```bash
cd aip-ui
pnpm exec stylelint "apps/langchat/src/**/*.{vue,css,scss}"   # 样式规范 + 禁止硬编码色
node scripts/i18n-check.mjs                                   # i18n 双向校验（缺 key 即失败）
pnpm typecheck                                                # vue-tsc + i18n 校验
```

## 目录结构

```
├── aip-server        # Spring Boot 启动入口，聚合所有模块（端口 8080）
├── aip-common/*      # 共享库：ApiResponse / 异常 / 分页 / AI 抽象 / 认证 / OSS / 任务
├── aip-auth          # 认证授权（Sa-Token），多租户与菜单 RBAC
├── aip-aigc          # REST API 层 + 业务层：Agent / 知识库 / 对话 / 模型 / MCP / 技能 / 向量存储
├── aip-core          # 核心运行时：模型工厂 / RAG 检索 / 聊天 SSE / 记忆 / 图片生成与识别
├── aip-agent-core    # Agent 框架（ReAct 工具调用）与沙箱工具
├── aip-workflow      # 工作流引擎（编译 / 执行 / 校验 / Coze 画布翻译）
├── aip-datasource    # 外部数据源连接管理
├── aip-monitor       # 模型调用监控与统计
├── aip-media-server  # 媒体处理服务
├── aip-ui            # 前端 Monorepo（pnpm + Turbo）：apps/langchat 应用 + packages 共享包
├── docker            # 生产部署（docker-compose / nginx / supervisor）
└── docs              # 数据库脚本 / 中间件 compose / 截图
```

## 安全说明

- 所有供应商 API Key 落库前经 AES 加密（密钥经 `AIP_SECURITY_DATA_KEY` 注入，留空自动生成）
- 前端仅存储本地偏好加密，业务鉴权全部走后端 Sa-Token 会话
- 数据源查询接口强制只读（语句白名单 + 行数限制 + 超时）
- 生产部署请务必：修改默认管理员密码、更换 MySQL / Redis / MinIO 默认口令、启用 HTTPS

## Roadmap

- [ ] 多 Agent 协作画布（节点式编排多智能体协作）
- [ ] 工作流市场与模板中心
- [ ] 更多渠道接入（钉钉 / Slack / Telegram）
- [ ] 评测（Evaluation）与体验回流

## 贡献

Issue 与 PR 均欢迎。提交前请确保三道门禁通过，并遵循现有代码风格（后端遵循各模块分层约定，前端遵循设计令牌与组件规范）。

## License

本项目基于 Apache-2.0 协议开源，详情见 [LICENSE](LICENSE)。

<div align="center">
<sub>Built with ❤️ by the Agent Platform Team</sub>
</div>
