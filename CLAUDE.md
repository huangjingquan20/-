# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

# Claude Code 使用规则

- 始终使用简体中文回答。
- 代码中的变量名、类名等保持英文。
- 解释代码时使用适合中文。

## 项目概述

心晴助手：AI 心理陪伴服务，前端使用 Vue 3 + Vite + Element Plus，后端使用 Spring Boot 3 + MyBatis + MySQL，对话模型接入 DeepSeek。

**架构：**
- 前端（ai-vue 根目录）：用户端聊天界面 + 管理后台
- 后端（backend/ 目录）：Spring Boot REST API + SSE 流式对话

## 常用命令

### 前端开发

```bash
# 安装依赖
npm install

# 启动开发服务器（端口 5174）
npm run dev

# 生产构建
npm run build

# 预览生产构建
npm run preview
```

### 后端开发

```bash
# 设置 DeepSeek API Key（必需）
# PowerShell:
$env:DEEPSEEK_API_KEY="your-api-key"
# Bash:
export DEEPSEEK_API_KEY="your-api-key"

# 启动后端服务（端口 8081）
cd backend
mvn spring-boot:run

# 运行测试
mvn test

# 打包
mvn clean package
```

**后端自动重启：** 项目已集成 Spring Boot DevTools，保存 Java 文件后 IDE 重新编译 class 文件时应用会自动重启。

## 数据库初始化

1. 创建数据库：
```sql
CREATE DATABASE IF NOT EXISTS psychological_ai
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;
```

2. 配置连接：在 `backend/src/main/resources/application.yml` 中设置或使用环境变量：
   - `DB_URL`
   - `DB_USERNAME`
   - `DB_PASSWORD`

3. 启动应用：`schema.sql` 会自动执行，`DatabaseSchemaUpgrade` 会补齐缺失的列。

**演示账号：** 默认会自动创建 `user/123456`（普通用户）和 `admin/admin123`（管理员），可通过 `demo.accounts.enabled=false` 禁用。

## 代码架构

### 前端结构

```
src/
├── views/          # 页面组件
│   ├── chat.vue           # 用户端 AI 对话
│   ├── login.vue          # 登录页
│   ├── register.vue       # 注册页
│   ├── knowledge.vue      # 知识库（公开）
│   ├── analysis.vue       # 管理端数据分析
│   ├── articles.vue       # 管理端知识文章管理
│   └── consultations.vue  # 管理端咨询记录
├── components/     # 公共组件
│   ├── BackendLayout.vue  # 管理后台布局
│   ├── Navbar.vue         # 顶部导航栏
│   └── Sidebar.vue        # 侧边栏
├── router/         # 路由配置
│   └── index.js           # 路由定义和权限守卫
└── utils/          # 工具函数
    └── api.js             # 统一 API 封装
```

**API 封装（src/utils/api.js）：**
- `request(path, options)`：标准 HTTP 请求，自动带 token，处理 401
- `streamChat()`：SSE 流式对话
- `regenerateChat()`：重新生成最后一条回复
- `logout()`：退出登录并吊销 token
- `downloadCsv()`：下载后端生成的 CSV
- 接口地址：`VITE_API_BASE_URL` 环境变量或 `http://localhost:8081/api`

**路由守卫逻辑：**
- 管理员登录后访问 `/`、`/chat` 等前台页面会重定向到 `/back/analysis`
- 普通用户无法访问 `/back/*` 路径
- 未登录用户访问需要认证的页面会重定向到 `/login`

### 后端结构

后端按功能模块组织，每个模块包含 controller / service / mapper / dto 子包：

```
backend/src/main/java/com/xinqing/ai/
├── auth/           # 登录注册、JWT 鉴权
│   ├── controller/AuthController.java      # POST /api/user/login, /register, /logout
│   ├── service/AuthService.java            # 登录失败限流、token 吊销
│   ├── mapper/UserMapper.java              # sys_user 表
│   └── mapper/TokenMapper.java             # user_token 表
├── chat/           # 对话功能
│   ├── controller/ChatController.java      # POST /api/chat/stream, /regenerate
│   ├── service/ChatService.java            # 流式对话、历史记录
│   ├── service/ConversationService.java    # 会话管理（重命名、置顶、删除）
│   ├── mapper/ConversationMapper.java      # conversation 表
│   └── mapper/MessageMapper.java           # chat_message 表
├── knowledge/      # 知识库
│   ├── controller/KnowledgeController.java # GET /api/knowledge/* （公开接口）
│   ├── controller/AdminArticleController.java # 管理端文章增删改查
│   ├── service/KnowledgeService.java
│   └── mapper/ArticleMapper.java           # knowledge_article 表
├── analysis/       # 数据分析
│   ├── controller/AdminAnalysisController.java # GET /api/admin/analysis/overview
│   └── service/AnalysisService.java        # 统计卡和趋势图
└── config/         # 全局配置
    ├── SecurityConfig.java                 # JWT 拦截器、CORS
    └── DatabaseSchemaUpgrade.java          # 启动时自动补齐缺失字段
```

**认证机制：**
- 登录成功返回 JWT token，前端存储到 localStorage
- 所有 `/api/**` 接口（除登录/注册/知识库公开接口）需要在请求头带 `token: <jwt>`
- Token 的 SHA-256 指纹写入 `user_token` 表，退出登录后立即吊销
- `/api/admin/**` 额外要求 token 中的角色为 `ADMIN`

**对话流程：**
1. 用户发送消息 → POST `/api/chat/stream`（SSE 流式返回）
2. `sessionId` 为 `null` 时自动创建会话，标题取首条消息前 30 字
3. 后端将该会话最近 20 条消息发送给 DeepSeek 保证上下文连续
4. AI 回复通过 SSE 推送 `start` / `delta` / `done` 事件
5. 重新生成：POST `/api/chat/regenerate` 删除最后一条 AI 回复后重新生成

**分页和过滤：**
- 历史消息：`GET /api/chat/history/{id}?size=50&beforeId=19`（默认 50 条，上限 200）
- 咨询记录：`GET /api/admin/conversations?keyword=&status=ACTIVE&page=1&size=10`
- 知识文章：`GET /api/admin/articles?keyword=&category=&status=`

## 开发注意事项

1. **API Key 安全：** 不要将 `DEEPSEEK_API_KEY` 写入 `application.yml`，只通过环境变量注入
2. **CORS 配置：** 默认允许 `http://localhost:5174`，生产环境需通过 `ALLOWED_ORIGINS` 环境变量覆盖
3. **JWT Secret：** 生产环境必须用 `JWT_SECRET` 环境变量覆盖默认值
4. **演示账号：** 上线前设置 `demo.accounts.enabled=false`
5. **代码格式化：** 项目已配置 Prettier（`.prettierrc`），支持 Vue/Java/XML 格式化

## 测试前端功能

在开发模式下测试 UI 变更：
1. 确保后端服务运行在 `http://localhost:8081`
2. 启动前端 `npm run dev`
3. 浏览器访问 `http://localhost:5174`
4. 测试关键路径和边界情况

## 数据库表说明

| 表名 | 用途 |
|------|------|
| `sys_user` | 用户账号和角色（`ADMIN` / `USER`） |
| `user_token` | token 吊销台账（存 SHA-256 指纹） |
| `conversation` | 会话记录（`title` 为自动标题，`name` 为用户重命名后的标题） |
| `chat_message` | 消息记录（`role` 为 `user` / `assistant`） |
| `knowledge_category` | 知识分类树 |
| `knowledge_article` | 知识库文章 |

**会话状态判断：**
- 「进行中」：最近 30 分钟内有消息往来
- 会话列表按 `pinned` 倒序（置顶优先），再按 `updated_at` 倒序

## 依赖版本

- **前端：** Vue 3.5, Vite 8.3, Element Plus 2.14, Vue Router 4.6
- **后端：** Spring Boot 3.4.5, MyBatis 3.0.4, Spring AI 1.0.0-M6, JJWT 0.12.6, Java 17
- **数据库：** MySQL 8.0+（utf8mb4_unicode_ci）
