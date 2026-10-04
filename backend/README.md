# 心理健康 AI 助手后端

基于 Spring Boot 3、MyBatis 和 MySQL，使用 DeepSeek 提供心理陪伴回复。

## 接口

除登录、注册外，所有 `/api/**` 接口都需要在请求头带上登录返回的 JWT：

```http
token: <登录接口返回的 token>
```

`/api/admin/**` 额外要求 token 中的角色为 `ADMIN`，普通用户访问会返回 `403`。
`/api/knowledge/**` 是知识库的公开只读接口，不需要登录；文章的写操作一律放在
`/api/admin/articles` 下并强制 `ADMIN`。

登录成功后 token 的 SHA-256 指纹会写入 `user_token`，拦截器每次请求都校验它还没被吊销，
因此 `POST /api/user/logout` 之后同一个 token 立即失效（JWT 本身是无状态的，台账只负责吊销）。
同一账号 15 分钟内连续登录失败 5 次会返回 `429`。注册接口一律创建普通用户，不接受请求体里的
`userType` 或角色字段，管理员只能由初始化脚本或直接改数据库创建。

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/user/login` | 登录，返回 JWT 与角色 |
| POST | `/api/user/register` | 注册普通用户 |
| POST | `/api/user/logout` | 退出登录，吊销当前 token |
| POST | `/api/chat/stream` | 发送一条消息，SSE 流式返回回复 |
| POST | `/api/chat/regenerate` | 重新生成最后一条 AI 回复，SSE 流式返回 |
| GET | `/api/chat/conversations` | 当前用户的最近会话（最多 20 条） |
| GET | `/api/chat/history/{conversationId}` | 指定会话的消息记录，支持 `beforeId` / `size` 翻页 |
| PATCH | `/api/chat/conversations/{conversationId}/name` | 重命名会话 |
| PATCH | `/api/chat/conversations/{conversationId}/pin` | 置顶 / 取消置顶会话 |
| DELETE | `/api/chat/conversations/{conversationId}` | 删除会话及其全部消息 |
| GET | `/api/knowledge/category/tree` | 知识分类树 |
| GET | `/api/knowledge/article/published` | 已发布的知识文章列表（公开） |
| GET | `/api/knowledge/article/{id}` | 文章详情，读取时累加阅读量（公开） |
| GET | `/api/admin/articles` | 管理端文章列表，支持 `keyword` / `category` / `status` 筛选 |
| POST | `/api/admin/articles` | 新增文章 |
| PUT | `/api/admin/articles/{id}` | 修改文章，只更新请求体里出现的字段 |
| DELETE | `/api/admin/articles/{id}` | 删除文章 |
| GET | `/api/admin/conversations` | 管理端咨询记录列表（分页、筛选） |
| GET | `/api/admin/conversations/{conversationId}` | 管理员查看会话详情 |
| GET | `/api/admin/conversations/export` | 按当前筛选条件导出全部咨询记录（CSV） |
| GET | `/api/admin/analysis/overview` | 管理端数据分析概览（统计卡 + 咨询趋势） |

统一响应结构：

```json
{ "code": 0, "message": "success", "data": {} }
```

`code` 为 `0` 表示成功；`400` 参数或业务错误、`401` token 无效或已吊销、`403` 权限不足、
`429` 登录失败次数过多、`500` 服务端异常。

## 对话接口

流式回复（`text/event-stream`），字段名为 `sessionId` 与 `userMessage`：

```http
POST /api/chat/stream
token: <token>
Accept: text/event-stream

{ "sessionId": null, "userMessage": "最近总是睡不好，我有点焦虑" }
```

`sessionId` 传 `null` 时后端会自动创建会话，并用首条消息作为会话标题（截取前 30 个字）。

事件格式：

```
event: message
data: {"type":"start","sessionId":3,"title":"最近总是睡不好，我有点焦虑"}

event: message
data: {"type":"delta","content":"我听到了"}

event: message
data: {"type":"done","sessionId":3,"title":"最近总是睡不好，我有点焦虑"}
```

出错时会推送 `{"type":"error","message":"..."}`，前端据此提示用户。

重新生成最后一条回复（事件序列与 `/stream` 完全一致；后端会先删掉那条 AI 回复再重新生成）：

```http
POST /api/chat/regenerate
token: <token>
Accept: text/event-stream

{ "sessionId": 3 }
```

读取会话历史（默认最近 50 条，往上翻页时带上当前最早一条消息的 `id`）：

```http
GET /api/chat/history/3?size=50
GET /api/chat/history/3?size=50&beforeId=19
token: <token>
```

对话行为：

- 用户消息在调用模型之前就落库，模型异常时改为保存兜底话术，不会丢失用户输入。
- 每轮对话会把该会话最近 20 条消息一起发给模型，保证多轮上下文连续。
- `history` 与 `stream` 都会校验会话归属，其他用户无法读取或续写别人的会话。
- 历史消息按 `size`（默认 50，上限 200）分页返回，避免长会话一次性全量加载。

### 会话管理

```http
PATCH /api/chat/conversations/{conversationId}/name
token: <token>

{ "name": "最近的失眠" }
```

```http
PATCH /api/chat/conversations/{conversationId}/pin
token: <token>

{ "pinned": true }
```

```http
DELETE /api/chat/conversations/{conversationId}
token: <token>
```

- 重命名写入 `conversation.name`，长度上限 100 个字符；置顶写入 `conversation.pinned`（`1` 置顶 / `0` 取消）。
- 删除会同时清空该会话在 `chat_message` 中的全部消息，不可恢复。
- 三个接口都要求会话属于当前登录用户，否则返回 `400`「咨询会话不存在或无权访问」。

### 管理端咨询记录

```http
GET /api/admin/conversations?keyword=user&status=ACTIVE&page=1&size=10
token: <管理员 token>
```

| 参数 | 说明 |
|---|---|
| `keyword` | 可选，按用户名或会话标题模糊匹配 |
| `status` | 可选，`ACTIVE` 进行中 / `CLOSED` 已完成 |
| `page` / `size` | 分页，默认 `1` / `10`，`size` 上限 200 |

返回 `{ total, page, size, records[] }`，每条记录包含会话 id、用户、标题、消息数、
时长（首条到最后一条消息的分钟数）、开始/更新时间与状态。
「进行中」指最近 30 分钟内还有消息往来，窗口由 `AdminConversationService.ACTIVE_WINDOW_MINUTES` 决定。

### 管理端数据分析

```http
GET /api/admin/analysis/overview
token: <管理员 token>
```

返回的每个统计卡都是 `{ value, growth }`：

| 字段 | 口径 |
|---|---|
| `totalUsers` | `sys_user` 总用户数 |
| `monthConversations` | 本月新建的 `conversation` 数量 |
| `publishedArticles` | `status = '已发布'` 的知识文章数量 |
| `activeRate` | 最近 30 天内有消息往来的用户数 / 总用户数（百分比） |

`growth` 是与上一周期的比较：前三个卡对比一个月前，活跃率对比上一个 30 天窗口（单位是百分点）；
上一周期为 `0`、没有可比基数时 `growth` 为 `null`。

`trend7d` / `trend30d` 是近 7 天和近 30 天按天的咨询会话数，结构为
`[{ "date": "2026-09-24", "label": "09/24", "count": 3 }]`，没有数据的日期会补 `0`。

## 对话模型

对话走 Spring AI 的 OpenAI 兼容客户端，切换模型只要改配置，不需要改代码：

```powershell
$env:DEEPSEEK_API_KEY="你的 DeepSeek API Key"
$env:DEEPSEEK_MODEL="deepseek-flash"
$env:DEEPSEEK_BASE_URL="https://api.deepseek.com/v1"
```

| 配置项 | 默认值 | 说明 |
|---|---|---|
| `spring.ai.openai.api-key` | `sk-replace-with-your-own-key` | 必填，对应环境变量 `DEEPSEEK_API_KEY` |
| `spring.ai.openai.chat.options.model` | `deepseek-flash` | 模型名称 |
| `spring.ai.openai.base-url` | `https://api.deepseek.com/v1` | OpenAI 兼容地址 |

`application.yml` 里只留占位符，真实 Key 请通过环境变量注入，不要写回配置文件。
Key 未配置或网络异常时接口会返回兜底话术，后端日志会打印具体的 HTTP 状态，可据此排查。

其他安全相关配置：

| 配置项 | 默认值 | 说明 |
|---|---|---|
| `security.jwt-secret` | 本地开发用的占位串 | 部署时必须用 `JWT_SECRET` 环境变量覆盖 |
| `security.allowed-origins` | `http://localhost:5174,http://127.0.0.1:5174` | CORS 白名单，可用 `ALLOWED_ORIGINS` 覆盖 |
| `demo.accounts.enabled` | `true` | 是否自动创建 `user/123456`、`admin/admin123` 演示账号，上线前置为 `false` |

## 数据库

| 表 | 用途 | 主要字段 |
|---|---|---|
| `knowledge_category` | 知识分类树 | `id`, `parent_id`, `name`, `sort`, `deleted`, `created_at`, `updated_at` |
| `knowledge_article` | 知识库文章 | `id`, `title`, `category`, `summary`, `content`, `author`, `views`, `status`, `cover`, `tags`, `created_at`, `updated_at` |
| `sys_user` | 登录用户和角色 | `id`, `username`, `email`, `password_hash`, `role`, `user_type`, `created_at` |
| `user_token` | 登录令牌台账（存 token 的 SHA-256 指纹） | `id`, `user_id`, `token`, `expires_at`, `revoked`, `created_at` |
| `conversation` | AI 咨询会话 | `id`, `user_id`, `title`, `name`, `pinned`, `created_at`, `updated_at` |
| `chat_message` | 会话中的消息 | `id`, `conversation_id`, `user_id`, `role`, `content`, `created_at` |

约定：

- `conversation.title` 是创建时自动生成的标题，`conversation.name` 是用户重命名后的名称；列表接口优先展示 `name`，其次 `title`。
- `chat_message.role` 存 `user` / `assistant`，历史数据中的 `model`、`ai` 会在查询时统一按 AI 回复返回。
- 会话列表先按 `pinned` 倒序（置顶优先），再按 `updated_at` 倒序；每轮对话都会刷新 `updated_at`。

初始化：

1. 创建数据库（数据库本身不会由 `schema.sql` 自动创建）：

```sql
CREATE DATABASE IF NOT EXISTS psychological_ai
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;
```

2. 确认 `application.yml` 中的数据库账号密码，或设置 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`。
3. 启动应用。`spring.sql.init` 会执行 `src/main/resources/db/schema.sql`（`CREATE TABLE IF NOT EXISTS`），
   `DatabaseSchemaUpgrade` 会在启动时把老库缺失的列补齐（例如 `conversation.name`），因此升级后无需手动删表。

检查表和字段：

```sql
USE psychological_ai;
SHOW TABLES;
DESCRIBE conversation;
DESCRIBE chat_message;
```

## 运行

```powershell
$env:DEEPSEEK_API_KEY="你的 DeepSeek API Key"
cd "D:\Administrator\project\心理咨询助手\ai_code\ai-vue\backend"
mvn spring-boot:run
```

前端在 `ai-vue` 目录执行 `npm run dev`，默认通过 `http://localhost:8081/api` 访问后端（可设置 `VITE_API_BASE_URL` 覆盖）。

项目已加入 Spring Boot DevTools：保存 Java 文件后，只要 IDE 重新编译 class 文件，应用就会自动重启。

注意：应用端口为 `8081`；接口路径中的 `/api` 由 Controller 显式声明。

## 实现进度

| 阶段 | 内容 | 状态 |
|---|---|---|
| 1 | 登录、注册与 JWT 鉴权 | 已完成 |
| 2 | MySQL 用户、Token、会话和消息持久化 | 已完成 |
| 3 | 前端登录页接入后端并按角色分流 | 已完成 |
| 4 | 用户聊天页接入 DeepSeek，支持历史会话、重命名、置顶与删除 | 已完成 |
| 5 | 知识库文章落到 MySQL，管理端文章增删改查对接真实接口 | 已完成 |
| 6 | 数据分析的真实管理接口 | 已完成 |
| 7 | 退出登录吊销令牌、登录失败限流、注册越权与硬编码密钥修复 | 已完成 |
| 8 | 咨询记录后端 CSV 导出、会话历史分页与重新生成 | 已完成 |
