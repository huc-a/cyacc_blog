# 菜牙爱吃菜

个人博客，支持自定义首页横幅、主题色和明暗模式。

技术栈：Nuxt / Vue / TypeScript、Spring Boot / Spring Security、PostgreSQL / MyBatis / Flyway。

- [开发方案](docs/开发方案.md)
- [阶段验收记录](docs/阶段验收记录.md)
- [上线前检查与待办](docs/上线前检查.md)
- [cyacc.cn / Ubuntu ECS 部署步骤](docs/cyacc.cn-ECS部署.md)

## 当前功能

首页在桌面端分栏展示作者、文章和站点信息，在手机上优先显示文章。通过 `/topics` 浏览分类与标签，或在 `/articles` 同时按分类、标签和关键词筛选。阅读页可查看阅读进度、按目录跳转、放大封面、调整字体和字号、切换专注模式和浏览相邻文章。

导航栏的调色板只影响当前浏览器。访客可独立调整首页横幅、主题色和明暗模式，也可以选择「恢复站点默认」。没有单独调整过的选项会跟随站点设置。

- `/admin/articles` 管理草稿、公开文章和回收站。新文章默认分配数字地址，保存工作稿不会更新公开版本。
- `/admin/site-info` 编辑网站名称、首页标题与副标题、作者、头像、联系方式和备案信息。
- `/admin/settings` 预览并保存站点默认外观，管理自定义背景图、登录壁纸和默认封面，可导出当前内容 JSON。媒体文件和版本历史需要完整备份。
- `/admin/profile` 管理登录账号的个人资料。 [管理员账号恢复](docs/管理员账号恢复.md) 说明了无法登录时的处理流程。

## 本地开发

需要 Java 17、Maven 3.9、PostgreSQL 18、Chrome；备份工具需要 Python 3.12+。首次安装前端依赖：

```powershell
.\scripts\setup-web.ps1
```

该脚本下载经过校验的项目内 Node 24.22.1 和 pnpm 10.32.1，不修改系统 Node。PostgreSQL 默认位置是 `D:\Tool\Postgres\bin`，其他位置通过环境变量 `PG_BIN` 指定。

本机启动（各命令保持在独立终端运行）：

```powershell
.\scripts\dev-server.ps1
.\scripts\web.ps1 dev
```

前台默认 `http://127.0.0.1:3000`，API 默认 `http://127.0.0.1:8080`。首次启动会在 `.local/admin-credentials.json` 生成开发管理员凭据，该文件被 Git 忽略。数据库使用独立 `.local/pgdata`，不会接管已有 PostgreSQL 实例。

后台入口：<http://127.0.0.1:3000/admin>。修改密码后自行保管新密码，初始化凭据文件不会自动同步。数据、媒体和工具都在 `.local/`，不要为重新安装依赖而删除整个目录。

测试：`scripts/test-server.ps1`、`scripts/web.ps1 typecheck`、`scripts/web.ps1 test`、`scripts/web.ps1 test:e2e`。浏览器测试要求前后端已启动。仅在独立的本地测试环境中，启动后端前设置 `$env:LOGIN_CAPTCHA_ALWAYS_REQUIRED = 'false'` 以便测试夹具登录。浏览器测试会修改本地账号、文章、媒体与站点配置，请勿连接线上环境。日常启动保留默认验证码设置。

生产构建：`scripts/web.ps1 build`；预览：`scripts/web.ps1 preview`。Windows 重建前先在预览终端 Ctrl+C，释放 `.output` 文件。

如需示例，在上述本地测试环境执行 `node scripts/seed-demo.mjs`。脚本会创建 6 篇标有「示例内容」的文章，仅允许回环地址。生产环境不会自动创建示例。

## 维护资料

- [部署与维护](docs/部署与维护.md)
- [备份恢复](docs/备份恢复.md)
- [安全检查与告警处置](docs/安全检查.md)
- [Git 回滚与 GitHub 提交](docs/版本控制.md)
- [API](docs/API.md)

回滚标签：`v0.0.0-plan`、`v0.1.0-core`、`v0.2.0-services`、`v0.3.0-public`、`v0.4.0-admin`、`v1.0.0`、`v1.1.0`、`v1.2.0`、`v1.3.0`、`v1.4.0`、`v1.4.1`。

cyacc.cn 已于 2026-10-23 在 ECS 上线，实际容器、生产权限、HTTPS、隔离恢复和桌面/手机检查通过，见 [ECS 上线记录](docs/ECS上线记录.md)。新部署使用 `ecs-2026-10-23.5` 修订包；打包前可运行 `python scripts/check-image-manifests.py`，验证固定镜像摘要包含 linux/amd64。现已接入自建 Umami 3.4.0，免费只读 API、真实浏览器采集及后台图表验证通过，见 [自建上线与运维](docs/Umami自建上线与运维.md)。Umami 已配置本机每日备份和证书续期；博客定时完整备份、GitHub 远程、云端 CI 与异地副本尚未配置。依赖扫描的 4 项限定告警及复核期限已记录，不宣称“零漏洞”。
