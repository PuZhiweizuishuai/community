# 项目长期笔记（Community）

## Git

- 默认只推 GitHub `https://github.com/PuZhiweizuishuai/community.git`（origin 单 URL）。Gitee 需手动 `git push https://gitee.com/puzhiweizuishuai/community.git master`。两边历史已于 2026-11-15 用 `git merge -s ours` 合并。
- 本环境访问 GitHub 报 `CRYPT_E_REVOCATION_OFFLINE` 时用 `git -c http.sslBackend=openssl ...`，不要长期关 sslVerify。

## 技术栈基线

- Spring Boot 4.1.2 / Java 25 / Jakarta 11 / Tomcat 11，前后端分离：后端只出 `/api/**` JSON，页面在 `web/`（Vue 3 + Vite 8）。
- 前端：daisyUI 5 + Tailwind 4（`@tailwindcss/vite`）、Vditor ^4、ECharts 6、Pinia、Vue Router、`@stomp/stompjs`+sockjs；统一 fetch 在 `web/src/api/request.js`。
- 后端：MyBatis starter 4.1.0 + MySQL Connector/J 9.7.0 + HikariCP；Spring Session + Redis（Jackson 3）；AWS SDK v2 S3（兼容 MinIO）、JJWT 0.13.0、自研图形验证码。
- JDK 23+ 必须给 `maven-compiler-plugin` 配 `annotationProcessorPaths` 指向 Lombok。
- **分类已动态化**：`classification` 表（`kind=question|topic`）由 `ClassificationSchemaInitializer` 建表+播种，`/api/meta`、`/api/admin/classifications` 读写；不要写死分类枚举；删分类前校验关联问题数。
- **缓存**：`SiteCacheService.get(key, ttl, loader)` + 写操作 `invalidate(prefix)`；`/api/admin/cache` 看命中率。
- **DB 变更**：`databases.sql` 只面向全新安装；升级脚本放 `SQL_Upgrade/`（幂等 + rollback）。MySQL 用 `information_schema.statistics`+存储过程代替 `CREATE INDEX IF NOT EXISTS`。本机无 mysql CLI，用 Connector/J JDBC runner 验证。
- **排序规则不统一**：`question_contents.content` 是 `utf8mb4_0900_ai_ci`，`comments.content`/`questions.description` 是 `utf8mb4_unicode_ci`——REGEXP 里别用 `@变量`，也别把这些列塞进同一个 `UNION`（见 `SQL_Upgrade/004_*` 备注）。
- **文件链接**：`/api/file/{storageId}/{用户名}/{类型目录}/{文件名}`，与 `file_records.url` 一致。

## 前端约定

- **设计系统（2026-11-16）**：只用 `main.css` 的 CSS 变量与语义类 `ui-text-strong|base|muted|brand`、`ui-bg|ui-bg-soft|ui-bg-page`、`ui-border`、`--radius-*`/`--shadow-*`、`.section-title`/`.empty-state`/`.chip`。**禁止** `text-slate-*`/`bg-white`/`border-slate-*`。
- **没有 `dark:` 变体**：主题靠 `<html data-theme>`（可选 light/dark/其它 daisyUI 主题）+ `main.css` 变量。强调色用 daisyUI 语义色（`bg-warning/10`、`text-warning`、`hover:bg-base-200/60`）。
- **覆盖第三方样式必须放 `@layer` 外**（`main.css` 移动端段在 `@layer utilities` 内，压不过 Vditor；修正写文件末尾的 vditor 区）。
- **Markdown 链接**：正文 a 的品牌色由 `main.css` 的 `.markdown-body a, .vditor-reset a` 提供（仅颜色、无下划线；`a.vditor-anchor` 要 inherit）。外链新窗口靠 `utils/vditorCsp.js` 的 `openVditorLinksInNewTab` / 预览面板用 `bindVditorPreviewLinks`（捕获阶段委托）。
- **吸顶/锚点**：占位统一 `--app-header-offset`（5.5rem）；锚点用 `.markdown-body` 标题 `scroll-margin-top`。问题详情右栏**不整栏吸顶**，`MarkdownToc.vue` 判断右栏滚完要看 `lastElementChild` 底边（栅格项 stretch）；目录点击前端接管，高亮按**下标**（多段渲染 id 会重复）。
- **z-index**：ToastHost `z-[120]`、ImageCropper `z-[1000]`（daisyUI `.modal` 自带 999，叠弹窗的自绘浮层必须 ≥1000）。图片上传前必走 `ImageCropper.vue`（工具在 `utils/image.js`）。
- **移动端**：`<lg` 底部导航（`App.vue` main 保留 `pb-24 lg:pb-6`）；后台侧栏 `<md` 抽屉；全屏页 `100dvh` + safe-area；`<sm` 输入框强制 16px 防 iOS 缩放。
- **Vditor**：代码/内容主题由运行时 CDN `<link>` 注入，统一 `utils/vditorTheme.js` 的 `vditorPreviewTheme(isDark)`，切主题调 `setTheme(editor, content, code)` 三参；`main.css` 的 `[data-theme='dark']` GitHub Dark 兜底别删。窄屏 `<=520px` 每项约 49px，完整工具栏折 4 行 → 用 `mobileHeight`/`mobileToolbar`（初始化时定型）传精简子集；`comment-editor` 类已收紧评论框。
- **后台列表页范式**（评论/问题/用户管理）：页头 surface + 筛选 surface（`ui-bg-soft` 胶囊标签、`共 N 条`、join 搜索）+ `surface overflow-hidden` 表格（空状态 Inbox、`colspan`）+ `Pagination` + `dialog.modal modal-open` 详情；条件全放路由 query。激活标签用 `ui-bg`；中文标题列 `min-w-[260px]`；操作列定宽 `whitespace-nowraop`→`whitespace-nowrap`。

## 业务模块

- **投票帖（2026-12-11）**：V26 四张表，选票表 `question_poll_ballots(pollId,userId)` 唯一键保证一人一票；`voterCount`=参与人数、选项 `voteCount`=被选次数，百分比分母用参与人数。「投票后可见」必须服务端清零票数；有人投票后投票设置不可改。接口 `POST /api/questions/{id}/poll/vote`（需登录）。测试时验证码可直接从 Redis 读：`HGET spring:session:sessions:<base64解码SESSION> sessionAttr:captcha`。
- **投票标题（2026-12-12）**：V27 给 `question_polls` 加 `title varchar(100) default ''`，空串回退「投票」；DTO/Mapper/Service 全链路带 `title`，长度上限 `QuestionPollService.MAX_TITLE_LENGTH`。投票卡片下外边距靠 `QuestionPoll` 的 `mb-6` 与标签隔开（别只在标签上加 mt）。
- **评论置顶（2026-12-11）**：`comments.isTop`（V25）；`PUT /api/comment/{id}/top` 放在用户侧路径，权限=帖子作者或 `admin:comment`；只允许一级评论、每条内容最多 3 条（`CommentService.MAX_TOP_COMMENTS`）。排序必须 `isTop desc` 打头，热门排序的候选集要 `isTop desc, createTime desc limit 500` 才能保住老置顶。
- **用户标识统一走主键（2026-12-11）**：`/user/:id`、`/api/users/{id}` 与 `/api/users/{id}/block` 一律 `users.id`（bigint），不做兼容；账号 `userId` 只用于登录、邀请输入与 `@账号` 展示。链接取值按 DTO：`User.id`、`AdminCommentDto.authorId`、`ReviewItemDto.authorId`、`ContentReportDto.reporterId`、`TopicMemberDto/TopicModeratorDto.userId`（这两个 DTO 的 `userId` 是 bigint，账号叫 `userCode`）。通知 `notifierId` 已改 Long；聊天席位 key 也是主键字符串。
- **用户标识统一走主键（2026-12-11）**：`/user/:id`、`/api/users/{id}` 与 `/api/users/{id}/block` 一律 `users.id`（bigint），不做兼容；账号 `userId` 只用于登录、邀请输入与 `@账号` 展示。链接取值按 DTO：`User.id`、`AdminCommentDto.authorId`、`ReviewItemDto.authorId`、`ContentReportDto.reporterId`、`TopicMemberDto/TopicModeratorDto.userId`（这两个 DTO 的 `userId` 是 bigint，账号叫 `userCode`）。通知 `notifierId` 已改 Long；聊天席位 key 也是主键字符串。
- **@提及（2026-12-11）**：规则唯一来源 `util/MentionUtil`（`@昵称` 2~20 字，中英文/数字/下划线/连字符），前端 `utils/mentions.js` 镜像同一套。接口 `GET /api/mentions/suggest`（登录，昵称**前缀**匹配，前端只补写剩余部分）与 `GET /api/mentions/resolve`（**公开**，渲染用）。消息分栏按 `NotificationTypeEnum.Group`（REPLY 含 MENTION type 28），**不要再用 type 区间判断分类**。Vditor 插入用 `insertValue`；`Vditor.preview` 的 `after` 回调时正文可能还是空的（Lute 异步），补链要靠 MutationObserver。

- **分类/标签/话题**见上「分类已动态化」。**聊天室单窗口**：`ChatPresenceRegistry` 按 userId 占席位，JOIN/CHAT 必带 `clientToken`；气泡用互斥类名。
- **后台用户列表**：`GET /api/admin/users?keyword&status&power&role&sort`（`status`=normal|temporary|permanent|banned，`power`=1|2，`sort`=new|old|active），实现 `UserServiceImpl.getAdminUserList`，条件一律 `EXISTS` 子查询；表名复数 `sys_user_roles`/`sys_roles`/`user_permissions`。
- **内容审核**：读列表/详情时按当前词库**复检**（`SensitiveWordService.findAll`），回传 `ReviewItemDto.sensitiveWords`（≤8）与 `QuestionContentDto.sensitiveWords`。长文复检缓存 `SensitiveScanCache`（本地 Map，key 带内容版本号零失效，只缓存 >8000 字，TTL 30s，`app.review.sensitive-cache.ttl-seconds=0` 关闭）；多构造器组件在 Spring 7 必须给目标构造器加 `@Autowired`。
- **通知（2026-11-24）**：`NotificationTypeEnum` 带 `Actor`（USER 写动词短语 / SYSTEM 写完整句子），别用 `type>=5` 判断系统消息。详情只写补充说明，展示侧 `NotificationTextUtil.cleanDetail()` 兜底清洗。列表须回填 `commentId`/`notifierAvatar`/`notifierId`；就地回复复用 `CommentComposer`（`topLevel`）；已读走 `applyRead()` 同步角标；分页记得 `setAllCount()`。
- **聊天室（2026-11-23）**：`ChatComposer.vue` 用 Vditor ir 模式纯 Markdown 不接上传；Enter 发送 / Shift+Enter 换行（`insertParagraph`）/ Ctrl+Enter 发送。三个坑：IR 根节点本身就是 `<pre.vditor-reset>`（判断代码块要排除它）、外层卡片不能 `overflow:hidden`（裁 tooltip，工具栏 `z-index:5`）、`.vditor-content{min-height:60px}` 需覆盖为 0。中文输入法：keydown 只拦截，发送放 keyup + `compositionend.capture`。渲染用 `ChatMarkdown.vue`（`Vditor.md2html`+LRU，Lute 约 3.7MB 未加载时先显示纯文本）。`ChatMessage` 带 `time`/`members`，服务端限 4000 字。

## 安全基线

- `SecurityHeadersFilter` 注入 XFO/nosniff/Referrer-Policy/Permissions-Policy/COOP/CSP（HTTPS 加 HSTS）；`/api/file/**` 不设 CSP。CSP `script-src 'self'` 无 unsafe-inline → Vditor 内联 onclick 必须由 `utils/vditorCsp.js` 剥离+委托，HTML 不写内联 script（首屏主题在 `public/theme-boot.js`）。
- Cookie：`SESSION` 的 Secure/HttpOnly/SameSite 由 `HttpSessionConfig.cookieSerializer` 控制（`COOKIE_SECURE`）；记住我走 `app.cookie.secure`。生产 `SPRING_PROFILES_ACTIVE=prod`。
- 鉴权：`PermissionInterceptor` 对 `/api/admin/**` 默认拒绝（白名单 login/logout/session），后台接口必须 `@RequirePermission`；用户侧操作不放 `/api/admin/`（删帖 `DELETE /api/questions/{id}`、删评论 `DELETE /api/comment/{id}`）。
- 登录：邮箱+IP 双维度限流（`RateLimitService.isLocked`），统一 `SIGN_IN_CREDENTIALS_ERROR`，日志 maskEmail；密码 8~30 含字母数字，前端校验在 `utils/validate.js`。上传：`FileUtil.detectMagicType`/`isMagicConsistent` 全类型头校验。
- HTTPS 由 Nginx 终止：应用 `server.forward-headers-strategy: native`，Nginx 传 `X-Forwarded-Proto`/`X-Forwarded-For`。

## 测试环境

- MySQL `192.168.0.100:3306` root/123456 库 `community`；Redis 同机 6379 无密码。
- `playwright-cli` 本机无 Chrome，须 `--browser=msedge`，会话只在同一 Bash 链存活。Spring Session `SESSION` cookie 是 sessionId 的 base64，可 `curl -b "SESSION=<base64>"` 复用管理员会话。
- 旧 MinIO `192.168.147.132:9000` 不可达，`s3.endpoint` 需改实际地址。
- 记录写 `CHANGELOG.md`；`README.md` 只留简介与链接。
