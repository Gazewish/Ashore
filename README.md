# Ashore — 考研全栈 + AI 学习助手

面向考研学习场景的全栈移动应用，整合了打卡专注、词汇记忆、统计分析与 AI 知识问答助手。

## 技术架构

- `android-app/`：Android 客户端（Gradle / Kotlin & Java）
- `spring-backend/`：Spring Boot 核心业务后端
- `python-ai/`：Python FastAPI / AI 推理与知识库服务
- `deploy/`：部署脚本与词库配置
- `docs/assets/`：应用界面截图与吉祥物素材

## 运行说明

1. 参考 `python-ai/.env.example` 配置所需的环境变量与 API Key。
2. 启动 `spring-backend` 与 `python-ai` 服务。
3. 使用 Android Studio 打开 `android-app/` 编译运行客户端。
