# 心晴助手管理后台

基于 Vue 3、Vite 和 Element Plus 构建的 AI 心理咨询陪伴 Web，用户端聊天已接入 Spring Boot + MySQL + DeepSeek 后端。

## 当前功能

- 用户端 AI 对话（`/chat`）：新建对话、历史会话切换、会话重命名 / 置顶 / 删除（点会话右侧 `⋯` 打开菜单）、快捷话题、流式回复、消息时间戳与复制、重新生成最后一条回复、历史消息分页加载，输入框固定在页面底部。
- 对话安全提示：明确 AI 陪伴定位，不替代专业医疗建议。
- 登录注册（`/login`、`/register`）：对接后端 JWT，登录后按角色分流；注册只会创建普通用户。
- 退出登录会调用后端吊销当前 token，退出后旧 token 立即失效。
- 管理后台（`/back`）：数据分析、咨询记录和知识文章。
- 咨询记录（`/back/consultations`）：列表、搜索、状态筛选、分页、CSV 导出与会话详情均已对接真实接口。
- 知识库（`/knowledge`）：文章从后端读取，支持分类筛选与关键词搜索（公开页面，无需登录）。
- 知识文章（`/back/articles`）：列表、筛选、新增、编辑、发布/下线、删除均已对接真实接口并写入 MySQL。
- 数据分析（`/back/analysis`）：统计卡与咨询趋势都来自后端统计接口，支持近 7 天 / 近 30 天切换和手动刷新。

前端统一通过 `src/utils/api.js` 访问后端：

- `request(path, options)`：自动带上 `token` 请求头，`code !== 0` 时抛出错误，`401` 会清理本地登录态。
- `streamChat({ sessionId, userMessage }, handlers)`：SSE 流式对话，按 `start` / `delta` / `done` 分发事件。
- `regenerateChat({ sessionId }, handlers)`：SSE 重新生成最后一条回复。
- `logout()`：调用 `/user/logout` 吊销 token 后清理本地登录态。
- `downloadCsv(path, filename)`：下载后端生成的 CSV。
- `fetchCategories()`：读取后端知识分类，前端不再写死分类列表。
- 接口地址默认 `http://localhost:8081/api`，可用环境变量 `VITE_API_BASE_URL` 覆盖。

模型请求由后端代理，浏览器不接触 API Key；危机识别、人工转介等机制仍建议继续完善。

## 本地运行

### 1. 启动后端（Spring Boot）

**前置环境：**

- JDK 17+
- Maven 3.6+
- MySQL 8.0+

**第一步：创建数据库**

登录 MySQL 执行：

```sql
CREATE DATABASE IF NOT EXISTS psychological_ai
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;
```

**第二步：填写本地配置**

打开 `backend/src/main/resources/application-local.yml`，填入你的真实配置：

```yaml
spring:
  datasource:
    password: 你的MySQL密码
  ai:
    openai:
      api-key: 你的DeepSeek API Key
```

> 这个文件已加入 `.gitignore`，不会被提交到 Git。

**第三步：启动后端服务**

```powershell
cd "D:\Administrator\project\心理咨询助手\ai_code\ai-vue\backend"
mvn spring-boot:run
```

应用启动后：
- 端口：`8081`
- 会自动执行 `schema.sql` 建表（`CREATE TABLE IF NOT EXISTS`）
- 开发模式下会自动创建演示账号：普通用户 `user / 123456`、管理员 `admin / admin123`

### 2. 启动前端

```bash
npm install
npm run dev
```

开发服务器端口为 `5174`，默认通过 `http://localhost:8081/api` 访问后端（可通过环境变量 `VITE_API_BASE_URL` 覆盖）。

生产构建：

```bash
npm run build
```

## 路由

- `/`：根据登录状态进入用户端或登录页
- `/login`：统一登录入口
- `/chat`：普通用户 AI 心理陪伴聊天
- `/back/analysis`
- `/back/articles`
- `/back/consultations`

管理员登录后只使用后台：访问 `/`、`/chat` 等前台页面都会重定向到 `/back/analysis`。
未知路径会展示 404 页面。