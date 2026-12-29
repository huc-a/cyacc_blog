# API 约定

同域 `/api`，JSON 使用 camelCase。所有管理接口要求管理员会话；写操作附带 `X-CSRF-TOKEN`。错误返回 `{ "message": "可展示的说明" }`，409 代表版本或约束冲突。

## 认证

- `GET /api/auth/csrf` 获取 `{ token, headerName }`，使用会话保存的令牌。
- `GET /api/auth/captcha` 获取与当前会话绑定的图片验证码；响应不缓存，刷新会替换之前的答案。
- `POST /api/auth/login` 表单编码 `username/password/captcha`，需要 CSRF；验证码必填且单次使用，答案错误或缺失都会在密码认证前拒绝。成功后重新获取 CSRF 令牌，避免沿用登录前令牌。
- `GET /api/auth/me` 返回 username/displayName/avatarAssetId/lockVersion，不返回密码哈希。管理员头像可空，图片使用已登录的 `/api/admin/media/{id}/file` 读取。
- `POST /api/auth/logout` 需要 CSRF，成功 204。

## 内容

数据库 V12 起只接受 `type=article`。查询时可省略类型。分页从 1 开始，每页最多 50 条，偏移量不得超过 10000。

- `GET /api/public/contents?type=&q=&page=1&size=10` 仅公开冻结版本，返回 items/total/page/size。
- 列表项包含 `tagNames` 字符串数组，用于卡片底部标签；公开列表读取已发布版本，管理列表读取当前工作版本，未发布的标签修改不会提前公开。
- `GET /api/public/contents/{slug}` 公开详情；不存在、草稿、下线和回收站均为 404。
- 公开详情的 `navigation` 返回 `{ previous, next }`；每项为 `{ id, contentType, slug, title }` 或 `null`。上一篇为同栏目更早发布的相邻内容，下一篇为更新的相邻内容，排序使用 `lastPublishedAt`、同时间按 ID，标题只读取已发布版本；跳过草稿、下线和回收站内容。
- `GET /api/admin/contents?type=&status=all&q=&page=1&size=10`，status 支持 all/draft/published/offline/trash；draft 包含已发布但有工作稿的内容。
- `GET /api/admin/contents/{id}` 返回工作稿（无工作稿时返回已发布版本），包括 lockVersion。
- `POST /api/admin/contents` 创建；`PUT /api/admin/contents/{id}` 保存。
- `POST /api/admin/contents/{id}/publish|offline|trash|restore`，请求 `{ lockVersion }`。
- `GET /api/admin/contents/{id}/revisions` 获取历史摘要。

内容请求为 `{ type, slug?, title, summary, bodyMarkdown, lockVersion, changeNote?, categoryId?, tagIds?, coverAssetId?, galleryAssetIds? }`。创建时可省略 slug 自动分配数字地址，保存时需传原地址。创建时 lockVersion=0，后续写操作须使用最新响应中的 lockVersion。slug 和 type 创建后固定。公开响应不返回工作版本指针或编辑锁。

恢复后需显式发布。公开列表可按 `categoryId`、`tagId` 和 `date`（上海时区首发日期）筛选，按最近发布时间及 ID 倒序。公开 JSON 的成功响应缓存 60 秒，可在后续 300 秒内后台刷新。公开媒体可缓存一年，草稿和未找到响应不缓存。

`POST /api/admin/contents/import` 以 multipart 字段 `files` 批量导入 UTF-8 的 .md 或 .markdown 文件。一次 1 至 20 个，每个不超过 1 MB，请求总大小上限 6 MB。每个文件单独提交草稿，结果包含 `created`、`items` 和 `failed`。支持文首的 title、summary 或 description 与 tags 行内列表或多行列表，最多 30 个标签。编辑器的单篇导入只载入表单，仍须手动保存文章。

## 站点与管理

为兼容旧链接仍接受 `home=true`。当前首页模块固定为文章。

- `GET /api/public/site` 公开配置；`GET /api/admin/site` 返回 settings 和 lockVersion；`PUT /api/admin/site` 原子更新同结构。未知字段拒绝。
- 公开配置使用 ETag 重新验证。管理员保存时提交完整的 `settings.appearance`，访客在浏览器中选择的外观不写入该接口。

  | 字段 | 可选值 | 默认值 |
  | --- | --- | --- |
  | `banner` | `coast` 夏日海岸、`wallpaper` 站点壁纸、`plain` 简洁 | `coast` |
  | `color` | `sky`、`mint`、`lilac`、`rose`、`amber` | `sky` |
  | `mode` | `light`、`dark`、`system` | `light` |

  读取旧配置时，`background` 的 `mist`、`blue`、`dusk` 分别映射到上述三种横幅。选择壁纸但没有 `backgroundAssetId` 时，前台暂时展示海岸插画，保留原选择。旧客户端省略 `appearance` 时保留已保存的主题色和明暗模式。
- v1.1.0 站点字段：`avatarAssetId`（可空、引用媒体）、`icpNumber`（最多 80 字符、空值不展示）、`navTopOpacity`（0–1，默认 0）、`navScrolledOpacity`（0.5–1，默认 0.92）。壁纸继续使用 `backgroundAssetId`。保存时传完整 settings 和最新 lockVersion。
- v1.4.0 新增 `policeNumber`（可空字符串；完整格式为地区简称、公网安备、14 位数字及“号”，最多 80 字符）。空值时前台显示“公安备案办理中”；正式号码链接到公安备案查询。`loginBackgroundAssetId` 可空，为登录页独立壁纸；空值时沿用博客背景，保存后可匿名读取，使用中的壁纸不可删除。
- `GET /api/public/taxonomy`、`GET /api/admin/taxonomy`；`POST/PUT/DELETE /api/admin/taxonomy/tags[/{id}]` 管理词汇，已引用词汇不可删除。
- `GET/POST /api/admin/media` 分页查询/上传（multipart 字段 file）；`DELETE /api/admin/media/{id}` 删除未引用素材。
- 图片支持 PNG/JPEG/GIF，输入最多 5 MB、单帧最多 1600 万像素且边长不超过 8000。GIF 最多 200 帧，画布面积乘帧数不超过 6400 万像素。全部重新编码，GIF 保留动画，处理后最多 10 MB；伪造类型和超限返回 400，引用中的素材删除返回 409。
- `GET /api/admin/media/{id}/file` 管理预览；`GET /api/public/media/{id}` 仅公开内容或站点引用的媒体可读取。草稿素材不会提前公开。
- `GET /api/public/summary` 内容汇总和发布日历；`GET /api/admin/dashboard` 工作台；`GET /api/admin/logs?page=1&size=20` 审计分页。
- `PUT /api/admin/account/profile` 参数 displayName/avatarAssetId/lockVersion；avatarAssetId 为可空正整数，头像独立于博客头像，仅管理员可读取，引用中不可删除。`POST /api/admin/account/password` 参数 currentPassword/newPassword/lockVersion，修改后重新登录，其他会话也失效。
- `GET /api/admin/analytics/overview?start=YYYY-MM-DD&end=YYYY-MM-DD` 最多 366 天，status 为 available/unconfigured/unavailable。Umami 凭据不返回浏览器。
## 分类与默认封面

- `GET /api/public/taxonomy` 与 `GET /api/admin/taxonomy` 同时返回 `tags` 和 `categories`。公开端只列出已发布版本实际引用的分类和标签，后台保留完整列表。文章可关联一个分类和多个标签。`GET/POST/PUT/DELETE /api/admin/taxonomy/categories[/{id}]` 提供分类维护，仍被任意版本引用的分类不能删除。分类字段为 `name/slug/sortOrder`。
- 创建或保存任意内容时可传 `categoryId`；公开与管理内容列表支持 `categoryId` 筛选，列表项包含 `categoryId/categoryName`。
- 站点设置新增可空 `defaultCoverAssetId`。内容卡片会在没有单独封面时使用默认封面；媒体被默认封面引用后对前台可读且不可删除。
