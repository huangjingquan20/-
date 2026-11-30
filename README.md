# 心晴助手 · 治愈心灵陪伴空间

基于 **Vue 3 + Vite + Element Plus** 与 **Spring Boot 3 + Spring AI + MySQL 8 + Redis** 构建的全栈 AI 心理咨询陪伴平台，包含面向用户的治愈系前台空间与面向运营/安全的管理中台 2.0。

---

## 技术栈

| 层级 | 主要技术 |
| :--- | :--- |
| **前端** | Vue 3.5、Vite 8、Vue Router 4、Element Plus、Fetch Event Source (SSE) |
| **后端** | Spring Boot 3.4.5 (Java 17)、Spring AI (DeepSeek)、MyBatis 3、JJWT |
| **存储与缓存** | MySQL 8.0、Redis 7（Token 会话缓存、登录防爆破、AI 接口限流、业务统计缓存，支持不可用时自动降级） |

---

## 核心功能

### 用户端 · 治愈心灵空间

- **首页 (`/`)**：全屏治愈系轮播空间与全局灵动微交互。
- **心理知识库 (`/knowledge`)**：公开科普阅读空间，支持分类筛选、关键词搜索、侧滑阅读抽屉（字号调节）与一键带着文章向 AI 倾诉。
- **AI 心理陪伴 (`/chat`)**：
  - 基于 SSE 的实时流式对话，支持会话新建、切换、置顶、重命名、删除、重新生成与历史消息分页加载。
  - **4 种陪伴人格**：支持切换不同倾听与引导风格（温柔倾听、CBT 认知重构、深夜安眠、行动拆解），配合深夜模式切换。
  - **实时情绪感知与危机护盾**：实时识别对话情绪与高风险表达，适时展示关怀提示与求助资源。
  - **疗愈工具箱**：心灵洞察胶囊（会话复盘卡片生成与 PNG 导出）、呼吸频率引导球、Web Audio 白噪音混音器、烦恼消散画布。
- **心情日记 (`/mood`)**：每日情绪记录与近 14 天情绪趋势统计。
- **账号与安全 (`/login`、`/register`)**：JWT + 服务端活跃令牌台账校验，退出登录或后台强制下线后令牌立即失效；登录失败次数过多自动锁定。

### 管理中台 2.0 (`/back`)

- **数据概览 (`/back/analysis`)**：KPI 指标、近 7/30 天咨询趋势、全站情绪光谱、24 小时活跃分布与近期会话。
- **情绪与危机预警 (`/back/alerts`)**：高风险会话预警流、待处理角标实时提醒与处置状态闭环。
- **知识管理 (`/back/articles`)**：科普文章与知识分类双标签页 CRUD，支持发布/下线状态切换。
- **咨询记录 (`/back/consultations`)**：多条件检索、侧滑会话详情查看与防公式注入的 CSV 导出。
- **用户管理 (`/back/users`)**：用户画像抽屉、在线状态查看、强制下线与角色权限调整。
- **系统与缓存监控 (`/back/system`)**：Redis 引擎状态、内存/命中率监控、`xq:*` 业务域 Key 浏览与按域清理、登录锁定解锁与依赖健康巡检。

> **安全边界说明**：所有大模型请求均由后端代理，浏览器端不接触 API Key；AI 陪伴定位为日常情绪支持，不替代专业心理治疗或医疗诊断。

---

## 本地运行

### 前置环境

- **JDK 17+**、**Maven 3.6+**
- **Node.js 18+**
- **MySQL 8.0+**
- **Docker**（可选，推荐用于一键启动 Redis；未启动 Redis 时系统会自动降级运行）

### 1. 启动 Redis（推荐）

在项目根目录执行：

```bash
docker compose up -d
```

默认会在 `127.0.0.1:6379` 启动 `xinqing-redis`（`redis:7-alpine`）。

### 2. 初始化数据库与本地配置

1. 登录 MySQL 创建数据库：

```sql
CREATE DATABASE IF NOT EXISTS psychological_ai
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;
```

2. 复制配置模板并填入真实凭据：

```powershell
Copy-Item backend/src/main/resources/application-local.yml.example backend/src/main/resources/application-local.yml
```

编辑 `backend/src/main/resources/application-local.yml`（已加入 `.gitignore`，不会被提交到 Git），配置 MySQL 密码、DeepSeek API Key 以及安全密钥：

```yaml
spring:
  datasource:
    password: 你的MySQL密码
  ai:
    openai:
      api-key: 你的DeepSeek_API_Key

security:
  jwt-secret: 替换为随机64位密钥
  data-encryption-key: 替换为随机64位AES密钥
```

### 3. 启动后端（Spring Boot）

```powershell
cd backend
mvn spring-boot:run
```

- 后端端口：`8081`
- 首次启动可通过 `spring.sql.init.mode=always` 或手动执行 `backend/src/main/resources/db/schema.sql` 建表；开发模式下会自动初始化演示账号与示例数据。
- **演示账号**：普通用户 `user / 123456`、管理员 `admin / admin123`（生产环境请将 `demo.accounts.enabled` 设为 `false`）。

### 4. 启动前端（Vite）

在项目根目录执行：

```bash
npm install
npm run dev
```

- 前端访问地址：`http://localhost:5174/`
- 后端接口默认地址：`http://localhost:8081/api`（可通过环境变量 `VITE_API_BASE_URL` 覆盖）
- 生产构建：`npm run build`

---

## 路由总览

| 路径 | 说明 | 权限 |
| :--- | :--- | :--- |
| `/` | 治愈系首页 | 公开 |
| `/knowledge` | 心理科普知识库 | 公开 |
| `/login`、`/register` | 登录 / 注册 | 访客 |
| `/chat` | AI 心理陪伴对话 | 普通用户 |
| `/mood` | 心情日记 | 普通用户 |
| `/back/analysis` | 管理中台 · 数据概览 | 管理员 |
| `/back/alerts` | 管理中台 · 情绪与危机预警 | 管理员 |
| `/back/articles` | 管理中台 · 知识管理 | 管理员 |
| `/back/consultations` | 管理中台 · 咨询记录 | 管理员 |
| `/back/users` | 管理中台 · 用户管理 | 管理员 |
| `/back/system` | 管理中台 · 系统与缓存监控 | 管理员 |

> 管理员登录后访问前台路径会统一跳转至 `/back/analysis`；未匹配路径将展示 404 页面。
