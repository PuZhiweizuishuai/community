# 更新日志（Changelog）

## 2026-12-12 · 投票标题、详情页间距、关于页 Gitee

### 数据模型（Flyway V27）

- `question_polls` 增加 `title varchar(100) not null default ''`：空串表示作者没填，展示侧回退为「投票」；列变更用 `information_schema` 判断，可安全重跑。

### 后端

- `QuestionPoll` / `QuestionPollCreateDto` / `QuestionPollDto` 增加 `title`；`QuestionPollMapper.POLL_COLUMNS`、`insertPoll`、`updateSettings` 同步带上这一列。
- `QuestionPollServiceImpl#prepare` 用 `normalizeTitle` 去首尾空白并卡 100 字上限（`QuestionPollService.MAX_TITLE_LENGTH`，与 DTO 上的 `@Size` 双保险）；`getForQuestion` 把标题回传给前端。

### 前端

- `PublishView`：投票区块顶部新增「投票标题」输入框（`maxlength=100` + 字数提示），编辑已有投票时回填；`buildPollPayload` 带上 `title`。已有人投票时与其他设置一样只读。
- `QuestionPoll`：标题改由 `poll.title` 提供，未填回退「投票」。
- `QuestionView`：投票卡片底部增加 `mb-6`，解决投票区块与下方标签「挨在一起」的问题（之前投票没有下外边距）。
- `AboutView`：联系我卡片补上 Gitee 仓库入口，与 GitHub 并排。

### 验证

- `mvn -DskipTests compile`、`vite build`、ESLint 通过；`QuestionPollServiceImplTest` 19 例全绿（新增 3 例：标题去首尾空白、缺省空串、超 100 字拒绝）。
- V27 在测试库执行两次（第二次为 no-op），`question_polls.title` 列存在且默认空串。

## 2026-12-11 · 投票类型帖子

### 数据模型（Flyway V26）

- `question_polls`（一个问题一个投票，`questionId` 唯一）：投票方式、最多可选、截止时间（0 不限）、结果可见性、参与人数。
- `question_poll_options`：选项文案、顺序、被选次数。
- `question_poll_ballots`（`pollId + userId` 唯一）：**选票单独成表**，这样多选也能在并发下原子地保证「一人一票」——先插选票，唯一键冲突即判定已投过，多选的选项再挂到选票下。
- `question_poll_votes`（`ballotId + optionId` 唯一）：选票里的每个选项。
- `questions.pollId`：列表里用一个字段标出「投票帖」，避免每条帖子都去查投票表。
- 计数口径：选项 `voteCount` 是**被选次数**，poll `voterCount` 是**参与人数**（多选也只算一票），百分比以参与人数为分母——单选合计 100%，多选可超过 100%（业内通行口径）。

### 后端

- `QuestionPollService#saveForQuestion`：随问题保存投票设置。选项去空白 / 去重 / 2~20 个 / 每个 ≤100 字；单选强制 `maxChoices=1`，多选的 `maxChoices` 不会超过选项数；截止时间必须在未来。**已有人投票的投票不能修改**（返回 null，调用方保持原样），与主流社区「投票发布后不可改」一致。
- `QuestionPollService#getForQuestion`：`canVote / voted / closed / showResults` 全部在服务端算好；**「投票后可见」且未投票、未截止时，票数在服务端清零后再下发**——只在前端隐藏等于没藏。
- `QuestionPollService#vote`：必须登录；已截止 / 单选选了多项 / 超过 `maxChoices` / 选项不属于该投票 / 重复投票（唯一键兜底）都给出明确错误；成功后选项计数与参与人数在同一事务里更新。
- `POST /api/questions/{id}/poll/vote`（`{"optionIds":[...]}`）：未登录 401；问题未通过审核或访问受限同样拒绝。详情接口与编辑接口都会下发 `poll`（编辑接口额外给出 `hasVotes`，前端据此锁定投票设置）。
- 投票选项文案同样参与敏感词扫描（`questionText` 增加选项文本）；`@提及` 仍只扫标题与正文，不扫选项。

### 前端

- `components/question/QuestionPoll.vue`：投票卡片。投票前是可点的单选 / 多选行（多选实时提示「已选 n/max」），投票后或结果可见时展示结果条、票数与百分比，已投的选项高亮并标注「已投票 · 不可修改」；未登录给「登录后参与投票」，已截止显示「投票已结束」。
  - 卡片本身不再套 `surface`（边框 + 阴影）：投票嵌在问题卡片里，再加一层框会出现「框套框」；现在只有选项行保留描边，底部元信息也去掉分隔线，整体更干净。
  - 卡片本身不再套 `surface`（边框 + 阴影）：投票嵌在问题卡片里，再加一层框会出现「框套框」；现在只有选项行保留描边，底部元信息也去掉分隔线，整体更干净。
- `PublishView`：正文之后新增「投票」区块（开关）：单选 / 多选、最多可选、结果直接可见 / 投票后可见、截止时间（`datetime-local`）或不限、2~20 个选项的增删；右侧「发布设置」的检查清单同步加入投票项。编辑已有投票时回填；已有人投票则整体只读并提示不可修改。
- 列表项在「置顶 / 精华」旁显示「投票」标记（`pollId > 0`）。

### 验证

- `mvn -o test` **156 例全绿**（新增 `QuestionPollServiceImplTest` 16 例：选项校验、上限收敛、截止时间、结果隐藏、已投票锁定、重复选票等）；`vite build`、ESLint 通过。
- 接口：单选投两项 → 400「该投票为单选」；正常投票后 `voted=true / showResults=true / voterCount=1`；重复投票 → 400「你已经投过票了」；未登录 → 401；多选超选 → 400「最多只能选择 2 个选项」；不存在的选项 → 400；截止时间在过去 → 发布即 400；把截止时间改到过去后投票 → 400「投票已截止」且详情 `closed=true`、结果对所有人可见。
- Edge 实测：投票前不显示任何票数（「结果投票后可见」）；点选后提交 → 结果条 + 「1 人参与」+「已投票 · 不可修改」；匿名访问只显示选项并提示登录；发布页投票编辑器与检查清单渲染正常。
- 测试数据（3 个投票帖、选票、计数、临时关闭的审核开关）已全部还原。

## 2026-12-11 · 评论置顶

### 后端

- `Flyway V25`：`comments` 增加 `isTop tinyint not null default 0`（只加一列，置顶是评论自身属性，不需要关联表）。
- `CommentService#setTop`：置顶 / 取消置顶一级评论。权限只给两种人——**帖子作者本人**或拥有 `admin:comment` 权限的管理员；服务层只负责业务规则：只允许一级评论（`type=2` 的回复置顶没有展示意义）、状态未变化时不写库、每条内容最多置顶 `MAX_TOP_COMMENTS = 3` 条（超出提示「每条内容最多置顶 3 条评论」）。
- `PUT /api/comment/{id}/top`（请求体 `{"top": true|false}`）：放在用户侧路径下而不是 `/api/admin`，因为作者本人也要用；管理员身份在控制器里换算成 `moderator` 传给服务层。评论不存在返回 404，非作者非管理员返回 403。
- 列表排序：一级评论查询统一以 `isTop desc` 打头（最早 / 最新 / 最多点赞 / 最多讨论四种排序都一样），值相同时仍用时间与 ID 兜底保证翻页稳定；热门排序的候选集先从「置顶 + 最近 500 条」里取，再在内存里排序，保证一条很早的置顶评论不会被候选集裁掉。
- `CommentDto` 回传 `isTop`，前端据此展示置顶标记与「取消置顶」入口。

### 前端

- `QuestionComments`：一级评论作者名旁显示「置顶」徽章；操作区新增「置顶 / 取消置顶」按钮，仅 `admin:comment` 权限或帖子作者可见（新增 `authorId` prop，由 `QuestionView` 传入问题作者的主键 id）。切换后重新拉取当前页，顺序以后端为准，避免本地排序与分页错位。
- `commentApi.setTop`；`CHANGELOG` / `README` 同步。

### 验证

- `mvn -o test` 140 例全绿；`vite build`、ESLint 通过；`V25` 迁移已应用到测试库（`isTop` 默认 0）。
- 接口：帖子作者置顶返回 200 且列表首条即该评论（切到「最新回复」排序后仍在最前）；连置 3 条后第 4 条返回 400「每条内容最多置顶 3 条评论」；非作者操作返回 403；不存在的评论 404；置顶二级回复返回 400「只能置顶一级评论」。
- Edge 实测：作者视角每条一级评论都有「置顶」；点击后该评论跳到列表最前并出现「置顶」徽章，按钮变为「取消置顶」；连置 2 条时两条都在最前（按发布时间升序）。
- 测试期间临时改动（问题作者、置顶状态）已全部还原。

## 2026-12-11 · 评论置顶

### 后端

- `Flyway V25`：`comments` 增加 `isTop tinyint not null default 0`（只加一列，置顶是评论自身属性，不需要关联表）。
- `CommentService#setTop`：置顶 / 取消置顶一级评论。权限只给两种人——**帖子作者本人**或拥有 `admin:comment` 权限的管理员；服务层只负责业务规则：只允许一级评论（`type=2` 的回复置顶没有展示意义）、状态未变化时不写库、每条内容最多置顶 `MAX_TOP_COMMENTS = 3` 条（超出提示「每条内容最多置顶 3 条评论」）。
- `PUT /api/comment/{id}/top`（请求体 `{"top": true|false}`）：放在用户侧路径下而不是 `/api/admin`，因为作者本人也要用；管理员身份在控制器里换算成 `moderator` 传给服务层。评论不存在返回 404，非作者非管理员返回 403。
- 列表排序：一级评论查询统一以 `isTop desc` 打头（最早 / 最新 / 最多点赞 / 最多讨论四种排序都一样），值相同时仍用时间与 ID 兜底保证翻页稳定；热门排序的候选集先从「置顶 + 最近 500 条」里取，再在内存里排序，保证一条很早的置顶评论不会被候选集裁掉。
- `CommentDto` 回传 `isTop`，前端据此展示置顶标记与「取消置顶」入口。

### 前端

- `QuestionComments`：一级评论作者名旁显示「置顶」徽章；操作区新增「置顶 / 取消置顶」按钮，仅 `admin:comment` 权限或帖子作者可见（新增 `authorId` prop，由 `QuestionView` 传入问题作者的主键 id）。切换后重新拉取当前页，顺序以后端为准，避免本地排序与分页错位。
- `commentApi.setTop`；`CHANGELOG` / `README` 同步。

### 验证

- `mvn -o test` 140 例全绿；`vite build`、ESLint 通过；`V25` 迁移已应用到测试库（`isTop` 默认 0）。
- 接口：帖子作者置顶返回 200 且列表首条即该评论（切到「最新回复」排序后仍在最前）；连置 3 条后第 4 条返回 400「每条内容最多置顶 3 条评论」；非作者操作返回 403；不存在的评论 404；置顶二级回复返回 400「只能置顶一级评论」。
- Edge 实测：作者视角每条一级评论都有「置顶」；点击后该评论跳到列表最前并出现「置顶」徽章，按钮变为「取消置顶」；连置 2 条时两条都在最前（按发布时间升序）。
- 测试期间临时改动（问题作者、置顶状态）已全部还原。

## 2026-12-11 · 用户主页统一改为按主键 id 访问

### 背景

主页原来用账号字符串（`users.userId`，如 `ZHIWEIpu`）做路由参数。账号虽然也不能改，但它是可读字符串、也是登录凭据的一部分（写在 URL 里等于公开一半的登录名），并且和「昵称」这套展示名混在一起容易误读。@提及 还没上线，没有历史分享链接负担，这次一次性把站内所有用户标识切到不可变的主键 `users.id`（bigint），不做兼容层。

### 后端

- `GET /api/users/{id}`：个人主页改为主键查询（`selectUserById`），`GET /api/users/{id}/block`（拉黑状态 / 拉黑 / 取消）同步改为主键。
- `CommentServiceImpl`：回复对象的 `targetUrl` 改为 `/user/{目标用户 id}`。
- `NotificationDTO.notifierId` 由账号字符串改为 `Long`（发起人主键），消息中心直接拼 `/user/{id}`。
- 聊天室席位 key 改为主键字符串（`ChatHandshakeInterceptor`）：在线成员与消息里的 `id` 因此就是主键，前端头像链接与「我」标记不再依赖账号；同一账号单窗口的约束不变（key 只是换成了更稳定的标识）。
- `MentionUserDto`：`id` 用于拼 `/user/{id}`，`userId`（账号）只保留给候选列表展示，不再进入链接。

### 前端

- 路由 `/user/:id`；`UserView` 的参数、拉黑接口、tab 跳转全部改为主键，并新增「用户不存在或已被删除」空状态——旧账号型链接或不存在的 id 不再渲染半张空页，而是给出明确提示。
- 全站 20+ 处用户链接统一取各 DTO 的主键字段：`User.id`、`AdminCommentDto.authorId`、`ReviewItemDto.authorId`、`ContentReportDto.reporterId`、`TopicMemberDto.userId`、`TopicModeratorDto.userId`。
- 注册页账号输入框提示由「用于个人主页地址」改为「用于登录，注册后不可修改」。
- `@提及` 的解析结果直接用 `id` 拼链接（`/user/9`），昵称重名、改名都不影响链接有效性。

### 验证

- `mvn -o test` 140 例全绿；`vite build`、ESLint 通过。
- `/api/users/9` 返回正确用户，`/api/users/ZHIWEIpu` 直接 400（不做兼容）。
- Edge 实测：`/user/9` 正常渲染；`/user/ZHIWEIpu`、`/user/999999` 显示「用户不存在或已被删除」；页面内所有 `a[href^="/user/"]` 均为数字（`/user/12`、`/user/6`、`/user/1`…）；正文 `@蒲致威` 渲染为 `/user/9`；聊天室在线成员头像指向 `/user/12` 且「我」标记正确；通知接口 `notifierId` 返回数字 `9`（原为 `ZHIWEIpu`）。

## 2026-12-11 · 评论区与发帖支持 @提及用户

### 问题

1. 正文和评论里写 `@昵称` 只是一段普通文字：读者点不进对方主页，被提及的人也收不到任何提醒。
2. 想提及某人得自己把昵称一字不差地敲进去，遇到重名/相近昵称无从选择。

### 后端

- `util/MentionUtil`：把「@昵称」的解析规则收敛到一处（中英文 / 数字 / 下划线 / 连字符，2~20 字，与原 `NotificationServiceImpl` 内的正则一致），提供 `extractNames` 与 `isMentionable`。通知解析、候选搜索、前端渲染三处共用同一套规则。
- 新增 `GET /api/mentions/suggest?keyword=`：输入 @ 后的联想候选。按**昵称前缀**匹配（前端选中后只在光标处补写剩余部分，候选不是前缀就拼不出正确结果），排除自己与封禁用户，按粉丝数排序，最多 8 条；昵称含空格/标点的用户无法从正文中切分，直接过滤掉。需要登录。
- 新增 `GET /api/mentions/resolve?names=a,b,c`：把正文里的昵称批量解析成 `{userId, userName, headUrl}`。匿名读者也要能看到可点击的 @链接，所以该接口公开，单次上限 30 个昵称。
- `UserMapper#selectMentionCandidates`：`userName LIKE 'kw%'` 前缀查询，关键词按 LIKE 规则转义（昵称允许下划线，用户输入的 `_` 必须按字面量匹配）。
- `Flyway V24`：给 `users.userName` 补普通索引（之前只有 userId / email 唯一键，前缀联想每次都全表扫描）；用 `information_schema` 判断后动态建索引，兼容中断重跑。
- 通知分栏按语义归类：`NotificationTypeEnum` 新增 `Group`（REPLY / LIKE / SYSTEM）与 `codesOf`。@提及（type 28）虽然类型码大于系统消息起点，但属于「有人直接找我」，现在统一进「回复」栏——列表与未读计数都改走分栏集合，不再用 `type <= 2` / `type >= 5` 区间判断（之前提及的未读被算进了系统消息）。
- `NotificationServiceImpl#notifyMentions`：改用 `MentionUtil`，并加同一内容判重（`NotificationMapper#existsMention`）——评论限时编辑后重新保存不会给同一人重复发同一条提醒。

### 前端

- `utils/mentions.js`：与后端同规则的 `mentionQuery`（光标前是否为 `@前缀`）、`linkifyMentions`（把能解析到的 `@昵称` 包成 `/user/{id}` 链接）、`resolveMentionUsers`（按小写昵称缓存 + 微批合并，一屏多条评论只发一次请求，未注册昵称缓存为 `null` 不重复问）。
- `composables/useMentionSuggest.js` + `components/MentionSuggest.vue`：候选浮层（头像 + 昵称 + @账号 + 一句话介绍），fixed 定位跟随光标、空间不够自动翻到上方，`z-index: 1100` 盖住 daisyUI 弹窗；键盘上/下移动、Enter/Tab 选中、Esc 关闭，回车在浮层打开时只选中不换行。
- `VditorEditor`：新增 `mention` 开关（默认开），在 IR 编辑区监听 `input` / `compositionend` 读取光标前文本触发联想；选中候选时若前缀已输入则只用 `insertValue` 补剩余部分，大小写不一致时退化为「选中光标前 N 个字符 + `insertText`」整体替换。IR 编辑区根节点本身是 `<pre class="vditor-reset">`，判断「是否在代码块里」时要排除它，否则代码块判断永远成立。
- `CommentComposer`（二级回复、消息中心就地回复）：textarea 没有光标坐标 API，用同样式的隐藏镜像 + 零宽标记量出光标位置；选中候选时整段替换 `@前缀`。
- `MarkdownView`：渲染完成后补链。Vditor 的 Lute 是按需异步加载的，`preview` 的 `after` 回调触发时正文可能还是空的，所以额外用 MutationObserver 监听正文落地后再补一次；补链动作自身引起的 DOM 变化会被忽略，不会死循环。@链接点击走前端路由，不整页刷新。
- `main.css`：正文 `@昵称` 用品牌浅底小胶囊（`--brand-soft` / `--brand-strong`），与普通链接区分；浮层样式走设计令牌，浅色 / 暗色自动适配。

### 验证

- `mvn -o test`、`npm run build`、ESLint 通过。
- 接口：`/api/mentions/resolve` 对 `蒲致威, SmokeTest, nobody_here` 返回 2 个命中（大小写不敏感）、未知昵称不返回；`/api/mentions/suggest` 空关键词返回按粉丝排序的热门用户，`@` 前缀被清洗，`ma` 只匹配昵称不匹配登录 ID；未登录请求 suggest 返回 401。
- 端到端（Edge + 真实会话）：评论正文里的 `@蒲致威` 渲染成指向 `/user/ZHIWEIpu` 的链接且点击不刷新页面、`@nobody_xyz` 保持纯文本；发表一条含提及的评论后只为真实用户生成 1 条 type 28 通知；发帖页三个正文编辑器、评论区主输入框、二级回复 textarea 三处均能弹出候选并用 Enter 补全为 `@蒲致威 `；暗色模式下浮层与 @胶囊可读。
- 测试数据（两条测试评论、对应通知、临时改过的测试账号密码）已全部还原。

## 2026-12-11 · 用户管理支持筛选并统一后台列表样式；内容审核高亮敏感词命中

### 问题

1. 后台用户列表只有「全部用户」一张裸表格，没法按用户名 / 账号 / 邮箱、封禁状态、等级、角色查找；样式还停留在旧的单卡片 + 下拉菜单，和已经重构过的问题管理、评论管理不是一套观感。
2. 内容审核列表只按提交时间排序，机审转人审（命中敏感词）的条目和普通待审混在一起，审核员看不出哪条需要重点核查。

### 后端

- `SensitiveWordService#findAll(text)`：DFA 一次扫描返回文本命中的全部词条（按出现顺序去重），供审核标注使用；原有 `contains / firstHit` 不动。
- `ReviewService` / `ReviewServiceImpl`
  - 审核列表在读取时按**当前词库**复检：问题取「标题 + 全部正文段落」（本页正文一次批量取回，不逐条查库）、评论取原文、话题取名称 + 简介；
  - 命中词写入 `ReviewItemDto.sensitiveWords`（去重后最多 8 个），`ReviewDetailDto` 的问题详情再逐段写入 `QuestionContentDto.sensitiveWords`，前端据此定位到具体段落。
  - 读时检测而不是读入库时的判定结果：词库随时在维护，审核员看到的应当是最新命中情况，历史待审内容也会被重新标记。
- `QuestionContentService#listByQuestionIds`：后台列表批量读取正文段落。
- `UserService#getAdminUserList` + `GET /api/admin/users`：新增 `keyword`（用户名 / 账号 / 邮箱）、`status`（`normal` / `temporary` / `permanent` / `banned`）、`power`（`1` / `2`）、`role`（角色编码）、`sort`（`new` / `old` / `active`）参数。封禁 / 等级 / 角色都放在旁表，统一用 `EXISTS` 子查询过滤，既不产生重复行也不用 `DISTINCT`；临时封禁按 `banEndTime` 实时判定，与 `UserBanService.isBanned` 同口径。
- 单测：`ReviewServiceImplTest` 增加「详情逐段标注命中词」「无命中返回空列表」两例。

### 前端

- `views/admin/AdminUsersView.vue` 按后台统一范式重写：页头 `surface`（渐变图标 + 说明 + 刷新）、筛选 `surface`（状态胶囊 + `共 N 位用户` + 关键词 join 搜索 + 等级 / 角色 / 排序下拉 + 重置筛选）、表格 `surface`（空状态 / 加载行 / `Pagination`）。
  - 新增「用户详情」弹窗：头像、账号、角色、等级、封禁状态与原因、注册 / 最近登录、关注 / 粉丝，以及分配角色、登录历史、封禁 / 解封快捷入口。
  - 操作列改成「查看图标 + 管理下拉」，并给列固定宽度，避免窄屏时按钮被挤成竖排；
  - 筛选项默认值统一为空串，URL 只保留真正生效的条件（`?status=temporary&sort=active`），刷新与前进后退都能还原。
- `views/admin/AdminReviewsView.vue`
  - 命中敏感词的行加左侧琥珀强调条 + 浅底，标题前加警示图标，行内标「命中敏感词」徽章与前两个命中词（其余折叠为「等 N 个」）；
  - 筛选栏显示「本页命中敏感词 N 条」，提示优先处理；
  - 详情弹窗顶部固定提示条列出全部命中词，问题正文中标黄对应段落。
- 颜色一律用 daisyUI 主题色（`bg-warning/10`、`border-warning/50`、`text-warning`、`bg-error/10`）。本项目主题靠 `<html data-theme>` 切换，没有配置 `dark:` 变体（它按 `prefers-color-scheme` 生效），写 `dark:` 在手动切主题时会失效。

### 验证

- `mvn -o test` 全绿（`ReviewServiceImplTest` 12 例）；`npm run build`、ESLint 通过。
- 筛选 SQL 在测试库逐条验证：等级 VIP 3 条、正常 13 条、永久 / 临时封禁 0 条、按角色 13 条、关键词 7 条、组合条件 0 条。
- Edge 实测：等级 = VIP 命中 3 条、状态 = 临时封禁显示空状态、搜索 `mao` 命中 2 条、排序与 URL 同步正常；审核列表的命中行、详情提示条与逐段标注在浅色 / 暗色下均可读（临时插入敏感词与待审数据验证后已还原）。

### 追加：长文复检缓存 `SensitiveScanCache`

复检本身很便宜（实测 5 000 字符单条 0.043 ms、一页 20 条 0.86 ms；5 万字符极端单条 0.5 ms），但**审核动作后的 `reload()` 会把同一页 20 条里的 19 条重复扫一遍**。因此给列表路径加一层本地缓存，详情路径不加（单条、正文已加载，一次扫描可忽略）。

- 新增 `component/SensitiveScanCache`：`ConcurrentHashMap` + 到期时间，**不进 Redis**（一次往返 0.3~1 ms 正好抵消要省的扫描时间）。
- key 用**内容版本号**而不是内容哈希：`q:{questionId}:{alterTime}` / `c:{commentId}:{modifiedTime}`——编辑即换 key，**零主动失效**；对 5 万字正文算哈希本身要 0.1 ms，也不划算。
- 空列表是有效结果（「扫过且未命中」），不能被当成未命中，否则缓存等于失效。
- 只缓存超过阈值的长文：评论最长 5 000 字符，永远走直扫，避免「查缓存比扫描还贵」。
- 内存上界：`max-entries` 满了先清过期项，仍超限就整体清空（冷数据重建只要 0.5 ms，不值得做 LRU）。
- TTL 默认 **30 秒**，小于词库自身的重载周期（60 秒），保证标注不会比词库还旧；`ttl-seconds: 0` 可随时关闭缓存。
- 配置项：`app.review.sensitive-cache.ttl-seconds / min-length / max-entries`（`REVIEW_SENSITIVE_CACHE_*` 环境变量可覆盖）。
- 单测 `SensitiveScanCacheTest` 5 例：命中（含空列表语义）、到期失效并顺手清理、版本变化换 key 不读到旧结果、短文本不进缓存、关闭开关与容量上限。

### 验证（追加部分）

`mvn -o test` 135 个用例全绿（新增 `SensitiveScanCacheTest` 5 例），应用启动装配正常。

## 2026-11-30 · 正文超链接恢复蓝色，外链改为新标签页打开

### 问题

Vditor 渲染出来的正文超链接是黑的，和普通正文一个颜色，读者根本看不出哪里能点。原因是 Tailwind 4 的 preflight 里有 `a { color: inherit; text-decoration: inherit }`，而 Vditor 的内容主题（`content-theme/light|dark`）只定义了 `.vditor-linkcard a`，**没有**给正文 `a` 上色，于是链接直接继承了正文色。

顺带：点正文里的外链会直接把当前问答顶掉，回来还得重新翻。

### 前端

- `assets/main.css`
  - 新增 `.markdown-body a, .vditor-reset a`：**只用品牌色区分，不加下划线**（`text-decoration: none` 显式压掉 preflight 的 `inherit`，链接落在 `<u>` 里也不会被带下划线）；hover 用 `--brand-strong`（夜间为更亮的 `#a5b4fc`）。`.vditor-reset` 一并覆盖，编辑器预览页也一致。
  - `a.vditor-anchor`（Vditor 给标题注入的 `#` 锚点图标）保持 `color: inherit`，跟随标题色。
  - `.markdown-toc a` 保持目录自身的层级配色，不被正文链接样式染色。
  - 聊天气泡 `.chat-bubble-mine .markdown-body a` 补上 `:hover`：原规则与新增的 hover 规则同权重，不加会被 `--brand-strong` 覆盖成深色（品牌底色气泡里看不清）。
- `utils/vditorCsp.js`
  - 新增 `openVditorLinksInNewTab(root)`：渲染完成后给 `a[href]` 补 `target="_blank"` + `rel="noopener noreferrer nofollow"`；`#` 开头的页内锚点跳过（否则「跳到本页某节」会多开一页）。
  - 新增 `bindVditorPreviewLinks(root)`：编辑器预览面板是 Vditor 反复重绘的，改属性会和它抢 DOM，所以改用捕获阶段的点击委托，只拦 `.vditor-preview a[href]`，`window.open(href, '_blank', 'noopener,noreferrer')`；编辑区（IR / wysiwyg）的点击不拦，仍交给 Vditor 定位光标。
- `components/MarkdownView.vue`：`after` 回调里在 `hardenVditorInlineHandlers` 之后调用 `openVditorLinksInNewTab`，覆盖问题正文、评论、后台预览等所有走 MarkdownView 的地方。
- `components/VditorEditor.vue`：挂载时绑定 `bindVditorPreviewLinks`，卸载时解绑——写一半点预览里的链接不会丢草稿。
- `components/ChatMarkdown.vue` 未改动：它自己的 `harden()` 早就给聊天消息里的链接加了 `target`/`rel`。

### 验证（构建产物 CSS + Vditor 主题 CSS，Edge）

| 场景 | 计算样式 |
| --- | --- |
| 正文外链（日间） | `rgb(79, 70, 229)` = `#4f46e5`，`text-decoration: none` |
| 正文外链（夜间） | `rgb(129, 140, 248)` = `#818cf8`（切换有 0.15s 过渡） |
| 标题 `#` 锚点图标 | `inherit`（标题色），无下划线 |
| 本人气泡内链接 | `#fff`，无下划线，hover 仍为白 |
| 他人气泡内链接 | 品牌色，无下划线 |
| `<u>` 行内文字里的链接 | 文字 `rgb(31,41,55)` 带下划线，链接 `#4f46e5` 且无下划线 |

新标签页：`.vditor-preview` 外链 `window.open(url, '_blank', 'noopener,noreferrer')` 且页面不跳转；`#h-1` 与 `javascript:` 不拦截；`.vditor-ir` 编辑区链接不拦截。`openVditorLinksInNewTab` 实测给外链写入 `target=_blank` / `rel=noopener noreferrer nofollow`，页内锚点保持 `target=null`。

`npm run build` 通过、ESLint 无告警，已同步 `src/main/resources/static`。

## 2026-11-30 · 问题详情页：右栏滚完后目录浮动跟随

### 问题

问题详情页右侧栏依次是发起人、目录、相关问题、推广。正文比这一栏长得多，往下读时整栏都滚出视口、右边留一片空白，读者想跳到下一节只能滚回顶部。

### 方案

作者、目录、相关问题、推广**保持原有排版随页面滚动**（不整栏吸顶）；只有当右侧栏的内容整体滚出视口、右边真正变空白时，才把目录卡片浮到右列固定在页头下方，继续跟随阅读；滚回上方、右栏重新露出时立刻回到文档流原位。

### 前端

- `components/MarkdownToc.vue`
  - 新增浮动逻辑：`syncFloat()` 在滚动（`requestAnimationFrame` 节流）与 `resize` 时判断——右栏**内容底边**越过 `--app-header-offset + 12px` 就加 `toc-card--float` 并写入 `left / width / top`（对齐原栏位），`floatDocBottom` 记录进入浮动瞬间的右栏底部文档坐标，往回滚时据此复位，避免抖动。
  - 注意不能拿 `aside.getBoundingClientRect().bottom` 当右栏底边：右栏是栅格项、默认 `stretch`，高度会被拉到和正文一样高，永远「没滚完」；必须取 `lastElementChild` 的底边。
  - 到达正文末尾时 `top` 收到 `容器底边 - 卡片高度`，目录贴着正文底边滑走，不压页脚。
  - 目录项点击改为在**捕获阶段**接管：Vditor 的 `outlineRender` 自带跳转用 `idElement.offsetTop` 直接滚到视口顶端，标题会被吸顶导航挡住；现在按 `--app-header-offset` 预留偏移，并用 `scrollTo({behavior:'smooth'})`（尊重 `prefers-reduced-motion`），点击后立即点亮当前项。折叠箭头（`.vditor-outline__action`）不拦截，仍交给 Vditor。
  - 目录项与标题按文档顺序一一对应，高亮用**下标**定位，避免「正文分多段渲染时 Vditor 各自从 1 编号、id 重复」导致点亮错条目；滚动高亮改 rAF 节流；偏移量从 CSS 变量读取并缓存。
  - 标题去掉重复的 indigo 竖条（`.section-title` 自带 `::before` 品牌竖条）。
- `views/QuestionView.vue`：无改动（`<aside>` 保持原样，行高、栏位都不动）。
- `assets/main.css`
  - 新增 `--app-header-offset: 5.5rem`（吸顶导航占位），吸顶/锚点统一读它。
  - 新增 `.toc-card--float`：`position: fixed` + `z-index: 30`（低于 header 的 40）+ `max-height: calc(100dvh - 偏移 - 2rem)` + 淡入；长目录在卡片内部滚动，不撑出视口。
  - `.markdown-body` 标题加 `scroll-margin-top: var(--app-header-offset)`，正文内锚点也不会被导航挡住。

### 效果（1440×900，26 个标题的模拟长文）

| 滚动位置 | 右栏状态 | 目录 |
| --- | --- | --- |
| 0 ~ 约 1200px | 发起人 / 目录 / 相关问题 / 推广依次正常滚走 | 随页面滚走 |
| 约 1300px 起 | 右侧空白 | 固定 `top: 100px`，`left/width` 与原栏位一致（1020/290），内部可滚动 |
| 页面底部 | 正文结束 | 贴住正文底边，不盖页脚 |

整过程 `document.scrollHeight` 恒为 4297（浮动不改变页面高度，不会跳）；向上滚回右栏露出即恢复文档流；`<1024px` 完全不浮动。

### 验证

`npm run build` 通过、ESLint 无告警，已同步 `src/main/resources/static`。

## 2026-11-24 · 问题详情移动端：评论框工具栏不再挤占编辑区

### 问题

问题详情页「发表评论」用的是 Vditor。Vditor 在 `<=520px` 会给每个工具栏按钮加 `padding: 0 12px`（单个按钮约 49px 宽），完整工具栏（25 项）在手机上折成 **5 行、176px 高**，220px 的编辑器只剩 **60px** 可写（约 2 行），实际编辑区域被操作栏吃掉大半。

### 前端

- `components/VditorEditor.vue`：新增 `mobileHeight`（窄屏高度）与 `mobileToolbar`（窄屏工具栏子集）两个 props，初始化时按 `(max-width: 639px)` 选择高度与工具栏；Vditor 没有运行时替换工具栏的 API，所以在 `options()` 里一次定型。默认不传 `mobileToolbar`，其他页面（发布页、评论编辑）行为不变。
- `views/QuestionView.vue`：评论框改为 `:height="220"` + `:mobile-height="300"` + `:mobile-toolbar="['emoji','bold','italic','list','code','upload']"`，并加 `comment-editor` 类；验证码行与「发布评论」按钮在 `<sm` 改为整行排列（原来 224px 验证码 + 按钮会挤成两行）。
- `assets/main.css`：新增 `@media (max-width: 639px)` 的 `.comment-editor` 规则——工具栏按钮收紧到 37px、隐藏独占一行的字数统计（`vditor-counter` 窄屏会单独占 18px）、正文 `16px/1.7`（同时规避 iOS 聚焦缩放）。
  - 注意这些规则写在 `@layer` **之外**：`main.css` 的移动端段落在 `@layer utilities` 里，层内规则压不过 Vditor 自带的非分层样式。
- `components/CommentComposer.vue`（就地回复）：文本框窄屏最小高度提到 6.5rem，验证码行 `<sm` 整行、按钮 `<sm` 保持 xs 尺寸，桌面端不变。

### 效果（390px 宽实测）

| | 工具栏 | 编辑区 |
| --- | --- | --- |
| 改动前 | 5 行 / 176px | 60px（220px 编辑器） |
| 改动后 | 1 行 / 36px | 262px（300px 编辑器） |

320px 窄屏下仍为单行；工具栏保留表情、加粗、斜体、列表、代码、图片上传 6 项常用操作。

### 验证

- 用 Vditor 实测页（390 / 320 / 1280px）读取工具栏行数、`contentH`：390px → 1 行 / 262px；320px → 1 行 / 262px；桌面 1280px 仍为完整工具栏、220px 编辑器。
- `npm run build` 通过，ESLint 无告警，已同步 `src/main/resources/static`。

## 2026-11-24 · 个人主页：封禁用户增加「已封禁」标识

### 问题

被封禁用户的个人主页与正常用户完全一样：其他用户访问时看不出该账号处于封禁状态，也不知道封到什么时候、为什么被封，容易把「长期不更新」误解为「社区没人管」。

### 后端

- `UserBanStatus` / `UserMapper.selectBanStatus*` 补上 `banTime`（最近一次封禁时间），`banInfo()` 一并返回 `banned / banType / banTime / banEndTime / banReason / banMessage`。
- `DiscoverApiController#userHome`（`GET /api/users/{userId}`）注入 `UserBanService`，响应新增 `ban` 字段；临时封禁到期后 `banned` 自动变为 `false`（复用 `UserBanService` 的 30 秒本地缓存，不额外压库）。
- 只暴露封禁展示所需字段，操作人、流水等后台信息不下发。

### 前端（`UserView.vue`）

- 用户名右侧增加封禁徽章：临时封禁显示「已封禁」，永久封禁显示「永久封禁」（`badge-error`，`shrink-0 whitespace-nowrap`，移动端不折行）。
- 主页信息区下方新增提示条（琥珀色，`bg-amber-50 / border-amber-200 / text-amber-800`，夜间模式已有覆盖样式）：说明「已被封禁，暂时无法发布内容或参与互动」，并列出**封禁时间**（`banTime`）、**解封时间**（临时显示到期时间、永久显示「永久」）、**封禁原因**（缺失时显示「未填写」）。
- 本人访问自己的主页不显示该提示条（顶部已有全站封禁提醒，避免重复）。

### 验证

- 临时封禁 `smoketest` 后实测接口与页面：徽章、封禁时间、解封时间、原因均正确，夜间模式与 420px 移动端布局无溢出、不折行；验证后已解封还原。
- 重新构建前端并同步 `src/main/resources/static`（`dist` 产物），生产构建页面控制台 0 报错。

## 2026-11-24 · 消息通知：真实头像 + 就地回复

### 1. 用户头像

- `NotificationDTO` 新增 `notifierAvatar`（来自 `users.headUrl`），列表接口一并返回，前端用 `Avatar` 组件渲染真实头像（之前是昵称首字占位）。
- 头像包了一层 `RouterLink` → `/user/{notifierId}`，点一下进对方主页；`@click.stop` 不触发整行的「打开消息」。注销用户没有 `notifierId` 时退化为纯头像、不可点。
- 系统消息仍用场景图标，不显示头像。

### 2. 就地回复（普通文本框）

- 只有「别人回复了我的问题 / 我的评论」（type 1、2）才出现「回复」入口；点赞、系统消息不显示。问题已删除 / 内容审核中的消息也会隐藏（`isPlaceholder` 判断）。
- 点「回复」在消息下方展开 `CommentComposer`（沿用问题页同一个组件：textarea + 图形验证码 + Ctrl/⌘+Enter 提交），走同一个 `/api/comment` 接口，不做富文本。
- 评论落点：
  - 消息带 `commentId`（别人回复了我的评论）→ `type=2`，挂在那条评论下，对方会收到回复通知；
  - 没有 `commentId`（历史数据）→ 退化为 `type=1` 一级评论，挂在问题下。
- **配套后端改动**：`CommentServiceImpl` 给 `REPLY_QUESTION` 通知写入被回复评论的 id（原来固定 -1）；`NotificationServiceImpl` 列表接口补齐 `commentId` 回填（原来只有单条已读接口返回，前端一直拿不到）。
- 提交后：收起回复框、轻提示（开启审核时提示「已提交审核，通过后对方会收到通知」），并把这条消息标记已读——未读角标与当前标签页小红点同步递减（新增 `applyRead`）。
- `CommentComposer` 增强：新增 `topLevel` 开关、失败时内联展示后端错误文案（如「内容审核中」「验证码错误」）并自动换一张验证码；问题页原有调用行为不变。

### 验证

- 后端 `CommentServiceImplTest` 新增「一级评论通知带 commentId」用例，`NotificationServiceImplTest` 补 `notifierAvatar` / `notifierId` / `commentId` 断言；全量 120 个用例通过。
- 浏览器实测（真账号 + 真头像）：头像加载 200、点头像进 `/user/maojinming`；回复后落库 `parentId` 与目标评论一致（274 / 294）；错误验证码显示内联红字并换图；`回复2 → 回复1` 角标联动；390px 下回复框不溢出。测试数据已清理。

## 2026-11-24 · 消息通知：文案统一为「收件人视角」+ 列表展示重做

### 问题

消息中心把「发起人」和「动作」硬拼在一起，系统消息因此出现读不通的句子：

- 旧：`系统 提交了问题审核`（实际想说的是「你的问题已提交审核」）
- 旧：`系统 审核通过了你的问题`、`系统 删除了问题`（类型 7/9 的文案本身就是错的，把评论写成了问题）
- 详情又把标题重复一遍：标题「提交了问题审核」+ 详情「你的问题已提交审核，通过后将公开展示：「XXX」」

### 文案模型（后端）

`NotificationTypeEnum` 增加 `Actor` 维度，文案统一按收件人视角书写：

- `Actor.USER`（1~4 回复/点赞、24 加入申请、27 邀请）：写**动词短语**，前端渲染为「昵称 + 短语」。
- `Actor.SYSTEM`（5~23、25、26）：写**完整一句话**，前端渲染为「系统徽章 + 句子」，不再拼昵称。
- 修正 7/9 的文案错误（删除了评论 / 恢复了评论），其余类型全部改成「你的问题已通过审核」这类句子。
- `NotificationDTO` 新增 `actorType`（`user` / `system`），发起人身份不再靠 `type >= 5` 猜；`notifierName` 对系统消息仍返回「系统」保持兼容。

### 详情去重（新增 `NotificationTextUtil`）

系统生成的详情不再重复标题，历史数据在展示时也会被清洗一遍：

1. 去掉与 `outerTitle` 重复的「标题」引用；
2. 去掉与文案完全相同的开头；
3. 首个小句与文案结尾相同（≥3 字）时整句丢弃——但小句里带「」引用（例如标签名只出现在这里）则保留，避免丢信息；
4. 压缩空白、去掉首尾标点、超 160 字截断。

回复 / 点赞的详情是用户原文，只压缩空白，不做任何删改。

### 各发送点的文案同步收敛

`QuestionServiceImpl`、`CommentServiceImpl`、`ReviewServiceImpl`、`TopicServiceImpl`、`TopicMemberServiceImpl`、`TagAdminServiceImpl`、`ContentReportServiceImpl`、`AdminCommentServiceImpl` 里写死的详情改为只写「补充说明」（例如「通过审核后会自动公开展示，你可以在「我的审核」中查看进度」），不再复述标题，也不再重复拼话题名 / 用户名。

### 列表展示（`MessagesView.vue`）

- 系统消息不再显示「系统」昵称头像，改为按场景上色的图标（审核通过绿盾 / 驳回红盾 / 删除红桶 / 举报黄旗 / 标签、话题蓝），主文案前加一个小号「系统」徽章。
- 用户消息保留头像 + 昵称 + 动作短语；引用对象单独一行，作为可点击链接。
- 未读行：左侧品牌色竖条 + 浅底 + 文案加粗，替代原来的「未读」小徽章。
- 时间移到右上角（手机端自动移到最下方一行，避免标题被挤成两行）。
- 标签类消息（无详情页）不再跳到 `/question/0`，删除类消息不再跳进错误页，均改为轻提示。
- 补了首屏骨架屏、空状态说明；分页补充 `allCount`，修掉「共 0 条」。

### 验证

- 新增 `NotificationTextUtilTest`（8 个用例，覆盖历史文案去重、用户原文不被动、截断、标签名保留）与 `NotificationServiceImplTest` 两个 DTO 用例（系统/用户两种 actorType）。
- 相关 7 个测试类共 45 个用例全绿。
- 开发库造了 9 种类型通知实测接口输出与页面（含历史格式详情、夜间模式、390px 移动端）：文案、图标、跳转、已读联动均正常；验证数据已清理。

## 2026-11-24 · 数据修复：富文本里重复拼接的文件链接

历史数据（老版本上传逻辑留下）里存在一类坏链：外层已经有 `/api/file/{存储id}/{用户名}/` 前缀，内层又重复拼了一段 `api/file/{存储id}/`，导致访问 404。

- 坏：`/api/file/0/admin/api/file/0/79a16ae0-e59c-43a5-8bfe-9953d885620f.docx`
- 好：`/api/file/0/admin/file/79a16ae0-e59c-43a5-8bfe-9953d885620f.docx`

规则：保留最外层前缀，删掉内层多余的 `api/file/{存储id}/`，只留 `file/` + 文件名；修完的地址与 `file_records.url` 完全一致。

### 修复范围（开发库 192.168.0.100/community）

| 表 | 列 | 影响行数 | 重复链接数 |
| --- | --- | --- | --- |
| `question_contents` | `content` | 11 | 14 |
| `comments` | `content` | 2 | 2 |
| `questions` | `description` | 12 | 12 |

`notifications.commentContent`（评论内容快照）统计为 0 条，未处理。

### 新增脚本

- `SQL_Upgrade/004_fix_nested_file_urls.sql`：幂等修复脚本，含预览 → 原值留底（`file_url_fix_log`）→ 修复 → 校验；只更新仍命中正则的行，重复执行安全。
- `SQL_Upgrade/004_rollback.sql`：按留底表还原，每行保留「最早一次修复前」的原值，避免多次修复后回滚叠加出新问题。

### 验证

- 逐行与修复前备份做字节级比对：3 张表共 25 行，**不一致 0 条**（仅目标片段变化，其余内容原样）。
- 修复后重复链接残留 0；所有修复后的链接都能在本地存储 `file/{用户名}/{类型}/{文件名}` 找到对应文件。
- 脚本在开发库真实执行过「修复 → 回滚 → 再修复 → 再执行一次」，第二次执行 0 行受影响（幂等成立）。

### 两个踩坑记录

1. **不能用 `@变量` 传正则**：用户变量是 IMPLICIT 排序规则，和列上的 `utf8mb4_unicode_ci` 会报 `Illegal mix of collations ... for operation 'regexp_like'`；改为内联字面量（可被自动转换）。
2. **预览/校验不要写 `UNION ALL`**：`question_contents.content` 建表时是 `utf8mb4_0900_ai_ci`，另两张表的 `content` / `description` 是 `utf8mb4_unicode_ci`，放进同一个 `UNION` 列会报 `Illegal mix of collations for operation 'UNION'`；改为每张表一条 `SELECT`。

## 2026-11-23 · 聊天室改版：布局重构 + Markdown 富文本（Vditor）

引入 Vditor 的「Markdown 编辑 + Markdown 渲染」能力，**不使用其文件上传功能**（上传按钮不进工具栏，`upload.handler` 直接返回提示，不会向后端发起任何请求），聊天室整体布局同步重排。

### 前端

- **页面结构**（`web/src/views/ChatRoomView.vue`）：顶栏（返回 / 标题 / 连接状态胶囊 / 守则 / 主题 / 本人头像）+ 消息流 + 输入区；宽屏（`lg`）右侧新增在线成员、聊天室守则、Markdown 速记三张卡片，窄屏隐藏。
- **消息流**：按日期分隔（今天 / 昨天 / 日期），同一发送者 5 分钟内的连续消息合并（只保留首条头像与昵称），显示 `HH:mm` 时间；本人消息靠右、品牌色气泡，他人靠左、卡片气泡。消息不足一屏时贴着输入区显示（`.chat-stream-inner { margin-top: auto }`）。
- **回到底部**：离开底部时浮动显示「回到底部 / N 条新消息」，页面不再强制把用户拽回底部。
- **新增 `ChatComposer.vue`**：Vditor `ir` 模式作为输入区，工具栏只保留 Markdown 相关按钮；`Enter` 发送、`Shift + Enter` 换行（Vditor 未实现软换行，这里用 `execCommand('insertParagraph')` 补上），光标在列表 / 引用 / 代码块内或正在输入 ``` / `- ` / `> ` / `# ` 时回车交给编辑器续写；`Ctrl/⌘ + Enter` 也能发送；输入长度上限 4000，回车发送有 400ms 防抖。移动端默认收起工具栏，用「格式」按钮展开。
- **新增 `ChatMarkdown.vue`**：用 `Vditor.md2html` 渲染消息，纯文本消息不触发解析，结果按内容缓存（LRU 400 条）；解析完成前先按纯文本显示，避免 Lute 加载期间气泡空白；渲染结果再做一次兜底清洗（剥 `script` / 内联事件 / `javascript:` 链接，外链补 `target=_blank`）。不启用代码高亮，避免为短消息额外拉 highlight.js。
- **气泡内 Markdown 排版**（`main.css`）：标题、段落、列表、代码块、引用、表格在气泡内整体压缩；表格单元格不换行并在气泡内横向滚动，代码块内部换行显示；本人气泡内所有 Markdown 元素统一转浅色。

### 后端

- `ChatMessage` 新增 `time`（服务端毫秒时间戳）与 `members`（在线成员快照，仅 JOIN / LEAVE 下发，聊天消息不重复传输名单）；`ChatPresenceRegistry` 新增 `members()` 统一生成按昵称排序的名单，`WebSocketEventListener` 离开广播同步带上。
- `sendMessage` 增加服务端保护：内容为空或超过 4000 字符直接丢弃，避免超长 Markdown 占用广播带宽。
- 客户端 JOIN / CHAT 只上报 `type` / `content` / `clientToken`，身份继续由握手会话绑定（不信任 payload）。

### 聊天室输入区三处交互修复（同日补充）

1. **工具栏悬浮标签被裁掉**：`.chat-composer-card` 原本 `overflow: hidden`，而 Vditor 的按钮提示用 `bottom: 100%` 向上弹出，正好被卡片边界裁掉。改为 `overflow: visible`，工具栏补上顶部圆角与 `z-index: 5`，`.chat-dock` 设 `z-index: 1`，提示可正常盖在消息流之上；表情面板同样不再被裁。
2. **编辑区盖住发送栏**：Vditor 自带 `.vditor-content { min-height: 60px }`，加上约 42px 工具栏共 102px，超过编辑器 84px 的容器高度并溢出 18px。覆盖 `min-height: 0`，并把桌面端编辑器高度调到 108px（移动端工具栏收起时仍为 84px），编辑区与发送栏不再重叠。
3. **回车要按两次**：中文输入法组合态的 Enter（`isComposing=true` / `keyCode=229`）原先被直接丢弃，第一下只用于确认候选词。改为 `keydown` 只拦截 Vditor 默认行为，发送改由 `keyup` 触发，`compositionend` 兜底；同时把 `ready`（等 CDN 上的 Lute 加载完才置位）从发送条件里移除，避免初始化期间第一次回车静默失效。连接未建立时回车给出「聊天室连接中」提示。`Shift + Enter` 换行、`Ctrl/⌘ + Enter` 发送、列表内回车续写均保持原有行为。

## 2026-11-23 · 隐私优化

新增支持隐藏关注、隐藏问题、隐藏话题。

优化问题列表展示

## 2026-11-22 · 后台「问题管理」重构：筛选、详情与删除/恢复闭环

对齐「评论管理」页的交互与设计系统，替换原先只有一张全量表格、无筛选无详情的问题管理页。

### 前端（`web/src/views/admin/AdminQuestionsView.vue`）

- **页头卡片**：图标 + 标题 + 说明 + 刷新按钮，与评论 / 内容审核 / 举报管理统一；筛选栏、表格、分页、空状态（`Inbox` + 文案随筛选变化）也沿用同一套结构与语义类。
- **筛选**：状态标签「全部问题 / 正常 / 已删除」+ 关键字搜索（标题或标签），条件全部落在路由 query（`status` / `keyword` / `page`），刷新与分享链接可复现；右下角实时显示「共 N 条问题」。
- **列表**：列改为 ID / 问题标题（含话题与最多 3 个标签，超出折叠为 +N）/ 分类 / 发起人 / 浏览·回复 / 审核 / 状态 / 发布时间 / 操作；已删除行 `opacity-70`，操作列按状态切换「删除」「恢复」。
- **详情弹窗**：标题、作者、话题、标签、浏览/回复/点赞/关注统计 + 全部正文段落（含「密码可见」「回复可见」，管理员可见）+ 审核记录，底部提供「查看前台页面」与「删除/恢复问题」。
- 表格行高统一、长标签不再挤压标题列；激活标签底色由 `bg-white` 改为 `ui-bg`，夜间模式下不再出现刺眼白块（评论管理 / 举报管理 / 内容审核同步该改动）。

### 后端

- `GET /api/admin/questions` 新增 `status`（-1 全部 / 1 正常 / 0 已删除）与 `keyword`（标题或标签模糊匹配）参数，替换原 `getAllQuestionList`；计数与列表共用同一份条件，关键字模糊匹配用 `title LIKE ? OR tag LIKE ?` 并整体加括号，与状态条件 AND 组合。
- 新增 `QuestionService#getAdminQuestionList` 与 `QuestionService#getAdminQuestionDetail`；`paginationDto` 抽出 `toQuestionDto` 复用作者与话题标题装配。
- 新增 `GET /api/admin/questions/{id}`（`@RequirePermission(admin:question)`）返回 `AdminQuestionDetailDto`（问题 + 全部正文段落），正文复用 `QuestionContentService#visibleContents(..., isAdmin=true)`，管理员不受密码/回复可见限制。
- 前端 `adminApi.questionDetail(id)` 对接该接口。

## 2026-11-22 · 安全加固：按《后端安全审计与优化方案》落地

对应 `docs/后端安全审计与优化方案.md`。HTTPS 按部署约定由 Nginx 终止，应用层不配置 `server.ssl`。

### 高风险

- **H-1 安全响应头**：新增 `config/SecurityHeadersFilter`，统一注入 `X-Frame-Options: SAMEORIGIN`、`X-Content-Type-Options: nosniff`、`Referrer-Policy`、`Permissions-Policy`、`Cross-Origin-Opener-Policy`、CSP，HTTPS 请求（`X-Forwarded-Proto=https`）追加 HSTS。`/api/file/**` 不设 CSP，避免影响图片/PDF 预览。
  - 默认 CSP 放行同源 + `https://unpkg.com`（Vditor 运行时 CDN）、`data:`/`blob:`（裁剪、预览）；`app.security.csp` 可覆盖，`app.security.csp-enabled=false` 可关闭。
  - 为兼容 `script-src 'self'`，首屏主题脚本从 `index.html` 内联移出为 `web/public/theme-boot.js`。
  - Vditor 代码块的「复制」按钮原本用内联 `onclick` 实现，严格 CSP 下会被拦截；新增 `web/src/utils/vditorCsp.js` 剥掉内联属性并改用事件委托复制，`MarkdownView` / `VditorEditor` 均已接入（复制功能实测可用）。

### 中风险

- **M-1 后台默认拒绝**：`PermissionInterceptor` 对 `/api/admin/**` 下未标注 `@RequirePermission` 的接口兜底要求 `admin:access`，白名单仅 `login` / `logout` / `session`。
  - `POST /api/admin/delete/question` 补 `@RequirePermission(admin:question)`，只允许管理员；
  - 作者删自己的帖子改走新增的 `DELETE /api/questions/{questionId}`（服务层校验所有权），前端 `questionApi.remove` 同步切换，后台列表改用 `questionApi.adminRemove`。
- **M-2 登录 IP 维度限流**：`RateLimitService.isLocked(key, max)` 支持按维度设置阈值；登录（前台 / 后台）同时校验邮箱维度（5 次/15 分钟）与 IP 维度（30 次/15 分钟）。登录成功只清邮箱维度，避免用正常账号清空 IP 计数。
- **M-3 登录防枚举**：新增 `SIGN_IN_CREDENTIALS_ERROR`（「邮箱或密码错误！」），账号不存在与密码错误返回同一响应；旧 `SIGN_IN_EMAIL_ERROR` / `SIGN_IN_PASSWORD_ERROR` 标记 `@Deprecated`。
- **M-4 JWT 瘦身**：`JwtUtil.createJWT(id, ttl)` 只写 `jti`（用户 ID）与签发/过期时间，移除 `email` / `userName` / `roles` claim（恢复会话时按 ID 查库）。
- **M-5 文件魔数校验**：`FileUtil.detectMagicType` / `isMagicConsistent` 覆盖 PDF、ZIP/OOXML/APK、OLE2、RAR、7Z、JPEG/PNG/GIF/BMP/WEBP、MP4、MP3、WAV；`FileRepository.validate` 对所有允许类型校验文件头，只读前 16 字节。
- **M-6 封禁绕过**：`BanInterceptor` 移除 `/api/register` 放行，被封禁账号无法注册新号；匿名注册不受影响。
- **M-7 Swagger 开关**：`springdoc.api-docs/swagger-ui.enabled` 改由 `SPRINGDOC_ENABLED` 控制（默认 true），新增 `application-prod.yml` 默认关闭。

### 配置与生产

- 新增 `src/main/resources/application-prod.yml`：关闭接口文档、`COOKIE_SECURE` 默认 true、日志级别可由 `LOG_LEVEL_ROOT` 覆盖；并通过 `spring.config.import: optional:classpath:application-local.yml` 复用本地凭据文件（环境变量优先级更高，可覆盖）。
- **L-1 cookie Secure 真正生效**：`@EnableRedisHttpSession` 是手工开启的，Spring Boot 的 `server.servlet.session.cookie.*` 不会自动生效，原先 `SESSION` cookie 不带 Secure。现在 `HttpSessionConfig` 显式声明 `CookieSerializer`（HttpOnly + SameSite=Lax + 由 `COOKIE_SECURE` 控制 Secure），与「记住我」token cookie 保持同一开关。
- `server.forward-headers-strategy: native`：Nginx 反代下正确识别 `X-Forwarded-For` / `X-Forwarded-Proto`（限流 IP、HSTS 判定都依赖它）。
- `app.cors.allowed-origins` 改由 `APP_CORS_ALLOWED_ORIGINS` 注入；`app.trusted-proxies` 改由 `TRUSTED_PROXIES` 注入并写入 `application.yml`。
- `application-example.yml` 补充生产变量清单（CORS、可信代理、Cookie Secure、前端域名、Swagger 开关）。

### 功能与健壮性

- **F-1 评论删除**：新增 `DELETE /api/comment/{commentId}`，服务层校验作者身份后软删除并回退问题/根评论计数；问题详情页对本人评论提供「删除」入口。
- **F-2 限流降级告警**：`RateLimitService` 在 Redis 异常时累计失败次数，并按 60 秒节流输出 error 日志（`degradedCount()` 可供监控采集）。
- **F-3 日志脱敏**：新增 `StringUtil.maskEmail`，登录失败日志只记录 `p******@domain` 与 IP。
- **L-6 密码强度**：`PASSWORD_REGEX` 改为 8~30 位且必须同时含字母与数字，提示语统一为 `StringUtil.PASSWORD_MESSAGE`；前端新增 `web/src/utils/validate.js`，注册 / 改密 / 重置密码三处共用。

### 未实施

- **L-4 HTTPS**：按约定由 Nginx 终止 TLS，应用不配置 `server.ssl`。
- **L-5 重置密码加验证码**：方案标注为可选加固，本次未改（重置 token 已是一次性因子）。

## 2026-11-19 · 修复：后端直接托管 Vue 打包产物

- **根因**：`RootApiController` 以 `@RestController` 显式映射 `/`，优先级高于 Spring Boot 的静态欢迎页，导致 `static/index.html` 永远不会返回。
- **修复**：
  - `RootApiController` 改为普通 `@Controller`，`/` 转发到 `/index.html`；原 API 自描述信息迁到 `GET /api/info`。
  - 新增 `SpaStaticResourceConfig`：注册 `classpath:/static/` 资源处理器，并在自定义 `PathResourceResolver` 中对无扩展名且非 `/api`、`/ws`、`/assets`、`/image`、`/captche` 等前缀的 404 路径回退到 `index.html`，解决 Vue history 模式深链接刷新 404。
- 前端构建产物放在 `src/main/resources/static/` 即可，`http://localhost:8080/` 直接打开页面，API 仍走 `/api/**`。

## 2026-11-18

重构权限管理

完成话题分类结构重构

## 2026-11-15 · 修复：日间模式代码块外圈黑框

- **根因**：`main.css` 里 `.markdown-body pre` 的 `background` 被写死为 `#0f172a`（深色），而日间模式下 `code.hljs` 由 `github.min.css` 提供 `#fff` 白底；`pre` 的 16px 内边距加圆角就形成一圈深色「黑框」包住白色代码区。夜间两者都是深色，所以此前没暴露。
- **修复**：
  - 抽出 `--code-block-bg` / `--code-block-color` 两个 CSS 变量：白天 `#ffffff` / `#24292e`（与 github 亮色主题一致），夜间 `#0b1120` / `#c9d1d9`（与 github-dark 一致）。
  - `.markdown-body pre` 改用变量并加 `1px` 浅色边框（白天 `#e2e8f0`、夜间 `#334155`）区分代码块与正文。
  - 新增 `.markdown-body pre > code, .markdown-body pre > code.hljs` 规则（`background: transparent`、`color: inherit`、`padding: 0`），消除 Vditor 给 `code.hljs` 单独设置的背景与二次内边距；底色与留白统一由 `pre` 提供。
  - 清理夜间兜底块里与上述规则冲突的 `padding: 1em` / `padding: 3px 5px` 覆盖，并改用变量。
- **验证**：日间 `pre=rgb(255,255,255)`、`code=transparent`、边框 `rgb(226,232,240)`、关键字 `rgb(215,58,73)`，截图确认黑框消失；夜间 `pre` 与 `code` 均为 `rgb(11,17,32)`、文字 `rgb(201,209,217)`，暗色高亮保持正常。build / oxlint / eslint 通过，控制台 0 错误。
- 备注：截图中代码块右下角的白色小胶囊是 Vite 的 `vue-devtools__panel` 悬浮按钮（仅开发环境），不是代码块样式。

---

## 2026-11-15 · 修复：Vditor 代码块夜间模式

### 根因

`Vditor.preview` / 编辑器的 `preview.mode` 只影响渲染模式（mermaid 等），**不会切换代码高亮主题**。代码高亮样式是运行时由 `highlightRender` 以 `<link id="vditorHljsStyle">` 从 CDN 注入的，默认固定为 `github.min.css`（亮色），内容主题同理固定 `light.css`。因此夜间模式下 `code.hljs` 仍是 `background:#fff; color:#24292e`，白底深字，和深色页面割裂。

### 修复

- 新增 `web/src/utils/vditorTheme.js`：从 `vditor/package.json` 读取版本号生成 CDN 路径，集中定义白天 / 夜间三套主题（编辑器 `classic|dark`、内容 `light|dark`、代码高亮 `github|github-dark`、预览 `light|dark`），导出 `vditorPreviewTheme(isDark)`。
- `MarkdownView.vue`：渲染时展开 `vditorPreviewTheme()`，并显式传 `mode`；主题变化仍会重新渲染。
- `VditorEditor.vue`：初始化 `preview` 时带上 `hljs.style` / `theme.current` / `theme.path`；主题切换的 watcher 改为 `editor.setTheme(editorTheme, contentTheme, codeTheme)`，一次同步编辑器外观、内容主题与代码高亮。
- `main.css`：加入 `[data-theme='dark']` 作用域下的 GitHub Dark token 配色兜底（`.hljs`、`.hljs-keyword`、`.hljs-string` 等），选择器优先级高于 Vditor 动态注入的 CDN 样式；即使 CDN 样式加载失败，代码块仍是暗色。

### 验证（浏览器实测）

- 夜间：`<link>` 指向 `github-dark.min.css` 与 `content-theme/dark.css`，`pre/code` 背景 `rgb(11,17,32)`、文字 `rgb(201,209,217)`、关键字 `rgb(255,123,114)`。
- 白天：自动切回 `github.min.css` / `light.css`，代码块恢复白底深字。
- 编辑器在页面上实时切换主题也能同步更新 `.vditor--dark` 与高亮样式；手动移除 Vditor 注入的两个 `<link>` 后，本地兜底规则仍保持暗色代码块。
- `npm run build`、oxlint、eslint 通过，浏览器控制台 0 错误。

---

## 2026-11-15 · 交互细节、投放批处理、搜索历史与缓存/数据库优化（第四轮）

### 缺陷修复

- **聊天室消息不可见**：气泡同时写了 `bg-white text-slate-700` 与条件类 `bg-indigo-600 text-white`，Tailwind 工具类顺序导致「白底白字」。改为互斥类名 `chat-bubble-mine / chat-bubble-other`，并在 `main.css` 用变量定义两套气泡（兼容夜间模式）。实测发送后 `bg=rgb(79,70,229)` / `color=rgb(255,255,255)`，文字正常显示。

### 前端体验

- **登录 / 注册页**按主流认证页重做：新增 `AuthShell.vue` 左侧品牌展示区（渐变、价值点、社区数据）+ 右侧表单卡；登录页增加邮箱/密码即时校验、密码显隐、页内错误横幅、记住我、忘记密码入口；注册页分「账号信息 / 安全设置 / 补充资料」三段、密码强度条、账号与邮箱占用校验、错误横幅。两页均支持响应式与主题切换。
- **搜索历史**：新增 `utils/searchHistory.js`（localStorage `community-search-history`，最多 10 条、大小写去重、最近优先、可单条删除/清空）。导航搜索框聚焦时弹出历史下拉，搜索页在搜索框下方展示历史 chips，直接访问搜索 URL 也会记录。
- **广告投放页**：列表新增多选、全选、批量投放 / 批量结束、位置与状态筛选、各位置容量进度条、逐条结果回执弹窗；勾选后显示批量操作条。

### 后端：广告投放逻辑

- 新增 `AdvertisementBatchDTO` / `AdvertisementOperationResult`；`AdvertisementServiceImpl` 重写投放核心：位置白名单、天数 1~365、只统计有效期内广告的容量、续期不重复占名额、改位置时先从旧位置缓存移除、`synchronized` 保证批量容量判断不被并发绕过、每条独立回执。
- 新接口 `GET /api/admin/advertisement/positions`（容量/已用/剩余）、`POST /api/admin/advertisement/batch-setting`、`POST /api/admin/advertisement/batch-close`；旧的单条 setting/close 复用批量逻辑并回传具体原因。编辑广告时同步刷新正在投放的缓存对象。
- 实测：非法位置 / 空列表被拒绝；3 个 ID（含重复）批量投放返回 2 条成功并正确累加容量；批量结束 2 条成功。测试数据已还原。

### 后端：缓存模式

- 新增 `SiteCacheService`：基于 `ConcurrentHashMap` 的本地 TTL 缓存，提供 `get(key, ttl, loader)`、按前缀失效、命中/未命中统计、每分钟过期清理。
- `/api/meta` 的热门标签、热门问题、活跃用户、标签字典、话题字典、动态分类、在线人数全部走缓存；`/api/home` 按查询条件缓存公共列表 20 秒（`followTag` 与用户相关，仍逐请求计算）；`/api/topics` 按分类缓存 60 秒。
- 发布/编辑问题、发表评论、后台改话题/分类、手动重算榜单都会主动失效对应前缀。新增 `/api/admin/cache`（命中率/条目）、`/refresh`、`/invalidate`；后台「控制面板 → 缓存与统计」展示命中率并可一键清空。实测稳定在 75%~80% 命中率。

### 数据库优化与升级脚本

- `databases.sql` 末尾补「全新安装性能优化」段落：统一 InnoDB + `utf8mb4_unicode_ci`，新增 20 个复合/覆盖索引（问题、评论、通知、点赞、关注、话题、广告、在线用户、管理数据），并 `ANALYZE TABLE`。
- 新增 `SQL_Upgrade/001_performance_and_consistency.sql`（幂等）：字符集/引擎统一、通过 `information_schema` 判断的幂等建索引存储过程、动态分类表、废弃显示宽度与超大 URL 字段收敛、统计信息更新；附带验证用 `EXPLAIN` 说明。
- 新增 `SQL_Upgrade/001_rollback.sql`：幂等移除本轮新增的全部索引（不删除业务表）。
- 用 MySQL JDBC 驱动在测试库实际执行验证：**升级 47 条语句 0 失败 → 重复执行 0 失败 → 回滚 24 条 0 失败 → 再次升级 0 失败**。过程中修正两处索引长度问题（`topic.title` 不能用 191 前缀，因为列只有 100；`Questions.tag` 必须用 191 前缀，否则 utf8mb4 下整列 1024 字节超过 767 上限）。

### 验证

- `mvn -q -DskipTests package spring-boot:run` 启动成功；`npm run build`、oxlint、eslint 通过。
- 浏览器实测：聊天消息可见、登录/注册新布局（品牌分栏 + 3 段表单）、广告页 21 个复选框 / 9 个容量条、缓存面板（9 条目 / 78.5% 命中率）、搜索历史写入与展示，控制台 0 错误。

---

## 2026-11-15 · 品牌视觉、主题、算法与分类动态化（第三轮）

### 品牌与视觉

- `static/favicon.png`（748×979 / 524KB）用 Java ImageIO 等比压缩为 `web/public/logo.png`（160×160 透明 PNG / 26KB，约减少 95%），新增 `SiteLogo.vue`，替换导航、登录、注册、后台登录与后台侧栏的「不」文字占位符；`index.html` 的 favicon 与标题同步更新。
- **后台广告编辑页**重做：面包屑标题栏 + 左侧「基础信息 / 展示素材」两张分区卡（拖拽上传、实时大图预览、URL 兜底）+ 右侧粘性「前台效果预览 / 保存前检查 / 操作 / 小贴士」。
- **页面切换动画**：`App.vue` 三种布局分支统一使用 `<Transition name="page" mode="out-in" appear>`，按 `route.path` 做 key（查询串变化如翻页不触发整页动画）；CSS 用淡入 + 10px 上移、离开 0.16s / 进入 0.28s，并尊重 `prefers-reduced-motion`。

### 夜间模式

- 新增 `stores/theme.js`：`mode = system | light | dark`，默认跟随 `prefers-color-scheme` 并监听系统变化；手动切换写入 `localStorage('community-theme-mode')`，`index.html` 内联脚本在首屏渲染前设定 `data-theme` 避免闪屏。
- `main.css` 抽出 `--page-bg / --surface-bg / --surface-border / --text-*` 等变量，并补齐夜间模式对 `text-slate-* / bg-white / bg-slate-* / border-slate-*` 等显式工具类的覆盖；Vditor 编辑器与 Markdown 预览跟随主题切换（编辑器 `setTheme`、预览 `mode: light|dark`）。
- `ThemeToggle.vue` 提供「跟随系统 / 白天 / 夜间」三选一下拉，前台导航与后台顶栏均可切换。

### 热门算法（后端）

- 新增 `util/HotRankingUtil.java`：多信号加权（评论 10 > 点赞 6 > 关注 4 > 浏览 1）、`1 + log1p` 对数抑制、按「最后活跃时间」指数衰减 + 衰减下限、按「发布时间」gravity 分母，分数放大 100 万倍存 long。候选池 100 → 300，剔除已删除问题。
- `HotQuestionTasks` / `HotTagTasks` 改用新打分；标签额外做 trim、大小写归一去重、空标签过滤、单篇内重复只计一次、汇总分数二次对数压缩。
- `HotQuestionCache` / `HotTagCache` 去掉不稳定的 PriorityQueue，改为确定性排序 + 去重 + TopN 截取。实测旧数据下热门问题分数从全 0 变为 24258 / 24099 … 的清晰梯度。

### 聊天室单窗口限制

- 新增 `ChatPresenceRegistry`（`ConcurrentHashMap<userId, Presence>`），`ChatController.addUser` JOIN 时占用席位；同一账号第二个窗口返回带 `clientToken` 的 `DUPLICATE` 消息并拒绝 JOIN，`sendMessage` 校验令牌防止绕前端发消息。
- `ChatMessage` 增加 `clientToken` 与 `MessageType.DUPLICATE`；`WebSocketEventListener` 断开时按令牌精确释放席位并广播 LEAVE，去掉不可靠的静态 `onlineCount++`。
- 前端每个聊天窗口生成一次性 `clientToken`，只处理属于自己的拒绝提示、显示醒目错误横幅并主动断开；开启 10s STOMP 心跳。实测第二个窗口被拒绝、关闭第一个窗口后可重新加入。

### 分类动态化（前后端）

- 新增 `classification` 表（`kind=question|topic`、`code`、`name`、`sortOrder`、`status`）与 `ClassificationSchemaInitializer`：老库自动 `CREATE TABLE IF NOT EXISTS` 并用原枚举值播种（6 个问题分类 + 7 个话题分类），新库可直接用 `databases.sql` 的 DDL。
- 新增 `Classification` / `ClassificationMapper` / `ClassificationCache` / `ClassificationAdminApiController`（`/api/admin/classifications` 的 list / save / delete / refresh）。`/api/meta` 的 `classifications` 与 `topicTypes` 改读动态分类（缓存为空时回退枚举）。
- `QuestionServiceImpl` 把 `class` 编号 → 分类名的映射从写死枚举改为读动态缓存；`TagClassServiceImpl` 不再限制类型 ≤ 7；`TopicAdminApiController` 校验分类编号必须存在于启用列表。
- 重命名问题分类时同步 `Questions.classification`；修改话题分类编号时同步 `topic.type`；删除分类前校验关联问题数（问题分类按名称、话题分类按该分类下话题的标签用 `FIND_IN_SET` 统计），有问题则 409 拒绝并提示数量，话题分类还会校验是否残留话题。
- 前端新增 `/admin/classifications` 分类管理页（双 Tab、占用数展示、增删改、删除错误页内提示、保存后刷新前台 meta）；`AdminTopicsView` 改为**按所属分类分组展示**（可折叠、显示话题数与讨论数、组内新增、下拉直接改分类）+ 平铺视图切换。

### 验证与稳定性

- `main.js` 增加 `app.config.errorHandler`，统一兜底异步 watcher 中的请求异常（后端短暂不可达时不再出现 Vue 未处理拒绝警告）。
- `mvn -q -DskipTests package spring-boot:run` 启动成功，分类表自动建表并播种；`/api/meta` 返回 7 个问题分类 + 7 个话题分类；分类新增 / 重命名 / 重名 409 / 删除 409（「提问」1 条、「开发语言」22 条）/ 无占用删除成功均验证通过。
- `npm run build`、oxlint、eslint 通过；浏览器实测主题切换（light → dark、surface `#fff` → `#1e293b`、刷新后仍为 dark）、Logo、广告编辑页、分类管理页（6 行）、话题分组页（7 组 / 57 卡片）、聊天室双窗口互踢，控制台 0 错误。

---

## 2026-11-15 · 前端体验优化与缺陷修复（第二轮）

### 新增：后台话题分类编辑

- `TagClassMapper` 补齐 `selectTagClassById`、`insertTagClass`（回填自增 id）、`updateTagClass`、`deleteTagClassById`。
- 新增 `TopicAdminApiController`：`GET /api/admin/topics`（按分类/关键字过滤）、`POST /api/admin/topics/save`（新增或编辑，标题去重、分类 1~7 校验、统计值保持、保存后立即调用 `TagClassTasks.TagClassCache()` 刷新缓存）、`POST /api/admin/topics/delete`、`POST /api/admin/topics/refresh`。全部要求管理员会话。
- `FileApiController` 图片上传同时接受 `session.user` 与 `session.admin`，后台编辑话题图标时可直接上传；`type=top` 只在真实前台用户会话下回写封面字段。
- `TagClassServiceImpl.getTagClassByTypeNotUserPage` 增加缓存未初始化时的数据库兜底，避免首屏 NPE。
- 前端新增 `views/admin/AdminTopicsView.vue`（卡片列表、分类/关键字筛选、编辑弹窗、启停、删除、图标上传、同步缓存）、路由 `/admin/topics` 与侧栏菜单；新增 `static/image/topicicon/default.svg` 默认图标。

### 缺陷修复

- **个人主页问题列表**：`QuestionServiceImpl.getQuestionByUserId` 之前没有给 `QuestionDto` 设置作者 `user`，导致头像不显示、链接拼成 `/user/undefined`；现补齐作者（含 power 与脱敏）与 `allCount`。`QuestionList.vue` 同时增加无作者数据的兜底渲染。
- **聊天室打不开**：`sockjs-client` 是 webpack 时代 CommonJS 包，内部直接引用 webpack 注入的 `global`，Vite 下抛 `ReferenceError: global is not defined` 并触发 `[VUE_ROUTER_R0010]`。在 `vite.config.js` 用 `define: { global: 'globalThis' }` + `optimizeDeps.include` 解决；`main.js` 补 `router.onError` 让导航失败有可见提示。实测 `/chat/room` 成功连上 WebSocket 并显示在线人数。
- `PublishView` 编辑态的正文回填改为依赖 Vditor 的 `value` 选项与 `modelValue` 监听，避免 `init()` 被重复调用。

### UI 优化

- **问题详情页**：新增 `MarkdownToc.vue`，用 `Vditor.outlineRender` 复刻原 `#catalogView` 目录，支持点击跳转、滚动高亮与自定义浅色样式（`markdown-toc`）。
- **发布页**：按主流编辑器实践重做 —— 大标题输入 + 分类胶囊 + 独立编辑器卡片 + 右侧粘性「发布设置」（5 项发布前检查、标签 chips 与常用标签折叠面板、验证码、发布按钮）、写作建议卡与广告位；新增正文预览弹窗（`MarkdownView`）。
- **个人设置页**：顶部渐变资料卡（头像/昵称/成就数据）+ 左侧分组导航 + 右侧表单卡；新增 `ImageCropper.vue`（纯 Canvas 实现，无第三方依赖）：拖动定位、滚轮/滑块缩放、三分线、按 1:1 / 3:1 裁剪，输出 JPEG dataURL 后再调用头像/封面上传接口。

### 验证

- `mvn -q -DskipTests compile` 通过；重启后端后用真实管理员会话验证 `/api/admin/topics` 列表（57 条）、编辑保存、标题重复拦截（409）、删除与缓存刷新均正常；`/api/users/{userId}?tab=posts` 的每条问题都带正确作者。
- `npm run build`、oxlint、eslint 全部通过；浏览器实测首页、问题详情目录（49 个目录项）、发布页、设置页裁剪上传、后台话题页（57 张卡片 + 编辑弹窗）、聊天室，控制台均 0 错误；个人主页无 `/user/undefined`，头像正常。

---

## 2026-11-15 · 前后端分离重构（移除 Thymeleaf，后端改为纯 REST API）

本轮把项目从「Spring MVC + Thymeleaf 服务端渲染」重构为「Spring Boot REST API + Vue 3 SPA」。后端只提供 JSON，页面全部由 `web/` 下的 Vue 应用渲染。

### 后端（Java 25 / Spring Boot 4.1.2）

- 移除 `spring-boot-starter-thymeleaf` 依赖与 `src/main/resources/templates/` 下全部 28 个模板；`static/` 仅保留图片、文件等静态资源，继续由后端提供 `/image/**`、`/file/**`。
- 删除 16 个返回视图名的页面控制器（`IndexController`、`QuestionController`、`PublishController`、`SearchController`、`UserController`、`AdminController`、`SignInController` 等），聊天控制器只保留 STOMP `@MessageMapping`。
- 新增 REST 控制器（统一返回 `{ code, message, data }`）：
  - `AuthApiController` — `GET/POST /api/auth/session|login|logout`
  - `MetaApiController` — `GET /api/meta`（热门标签、热门问题、活跃用户、广告位、枚举选项）、`GET /api/meta/ad`
  - `HomeApiController` — `GET /api/home`
  - `QuestionApiController` — `GET /api/questions/{id}`、`GET .../edit`、`POST /api/questions`
  - `DiscoverApiController` — `GET /api/topics`、`/api/topics/{title}`、`/api/search`、`/api/users`、`/api/users/{userId}`
  - `MessageApiController` — `GET /api/messages`、`POST /api/messages/{id}/read`、`POST /api/messages/read-all`
  - `AdminPageApiController` — `GET /api/admin/session|dashboard|users|questions|search|controller|advertisements` 及广告增删改投接口
- 统一鉴权：新增 `AuthUtil`（`requireUser` / `requireAdmin` / `safeUser`），全部基于 Spring Session；`AdminInterceptor` 删除，未登录/非管理员返回 HTTP 401 + JSON 错误码。
- `CustomizeExceptionHandler` 改为 `@RestControllerAdvice`，异常不再跳转错误页；`CustomizeErrorCode` 补充 `NO_ADMIN`、`NOT_FOUND`、`TAG_LIMIT` 等错误码。
- `ResultDTO` 静态方法补全泛型；新增 `CorsConfig`（`allowCredentials=true`，来源由 `app.cors.allowed-origins` 配置）、`WebSocketConfig` 放开 SockJS 来源。
- 点赞/关注接口不再要求前端在 body 里传 JWT：`ClickLikeApiController`、`FollowApiController` 改用会话用户；`FollowTopicService` / `FollowQuestionService` / `FollowUserService` 的 `Claims` 参数替换为 `long userId`，新增 `/api/like`、`/api/follow/{topic,question,user}` 路径（旧路径保留为别名）。
- 新增 `GET /api/captcha`（与 `/captche/images` 共用实现）；`/api/file/upload` 上传成功时返回 Vditor 约定的 `code: 0` 与 `data.errFiles`；修复 `SignUpApiController` 生日为空时的空指针、上传接口空文件空指针。
- `SessionInterceptor` 精简为只做「记住我」token → 会话恢复，不再每次请求查未读消息数。

### 前端（`web/`，Vue 3 + Vite 8）

- 基于已有脚手架补齐依赖：**daisyUI 5 + Tailwind CSS 4**（`@tailwindcss/vite`）、**Vditor ^4.0.0**、**ECharts 6**、`@stomp/stompjs` + `sockjs-client`、Pinia、Vue Router。
- **统一 fetch 组件** `src/api/request.js`：`/api` baseURL、`credentials: 'include'`、JSON/表单/multipart 三种请求体、两类历史响应体归一化、HTTP/业务错误统一 `ApiError`、全局 loading / 错误提示 / 401 回调；`src/api/index.js` 集中管理所有接口 URL。
- 路由 20+ 页面对齐原模板：首页、问题详情、发布/编辑、登录注册、搜索、话题分类、用户列表、个人主页、消息通知、个人设置、关于、聊天规则 + 聊天室、后台登录/仪表盘/用户/问题/搜索/控制面板/广告管理。
- 可复用组件：`AppHeader`、`AppFooter`、`SidePanel`、`AdCarousel`、`Pagination`、`Captcha`、`QuestionList`、`VditorEditor`、`MarkdownView`、`Avatar`、`EChart`、`AdminShell`、`ToastHost`。
- 后台仪表盘使用 ECharts 绘制用户/问题增长曲线；编辑器使用 Vditor 并接入 `/api/file/upload`。
- `vite.config.js` 配置 `/api`、`/file`、`/image`、`/captche`、`/adUrl`、`/ws` 开发代理，保持同源以便 SESSION cookie 自动携带。

### 验证

- `mvn -q -DskipTests compile` 通过；`spring-boot:run` 成功启动（Tomcat 11 / 8080），`/`、`/api/meta`、`/api/home`、`/api/questions/{id}`、`/api/topics`、`/api/users`、`/api/search`、`/api/captcha` 均返回预期结果，未授权接口返回 401 JSON。
- `npm run build` 通过；Vite dev server + 后端代理联调通过。

---

## 2026-11-15 · 后端全量升级：Spring Boot 4.1.2 / Java 25

本轮只升级后端，前端模板与静态资源保持不变。项目由 Spring Boot 2.4.1 / Java 11 升级到 Spring Boot 4.1.2 / Java 25，底层随之切换到 Spring Framework 7、Jakarta EE 11、Tomcat 11、Thymeleaf 3.1。

### 运行时与构建

- `spring-boot-starter-parent` 2.4.1 → **4.1.2**，`java.version` 11 → **25**（本机 JDK 25.0.2 / Maven 3.9.12 验证通过）。
- 依赖升级：`mybatis-spring-boot-starter` 2.1.0 → **4.1.0**（4.x 才是适配 Boot 4 的分支）；`mysql:mysql-connector-java` → `com.mysql:mysql-connector-j` **9.7.0**；`jjwt` 0.9.1 → **0.13.0**；Lombok 1.18.8 → **1.18.48**、commons-lang3 3.9 → **3.20.0**（均改由 parent 统一管理版本）。
- 新增 `software.amazon.awssdk:s3` 与 `url-connection-client` **2.59.1**；显式引入 `com.fasterxml.jackson.core:jackson-databind` 供 jjwt-jackson 使用。
- 移除：`spring-boot-starter-hateoas`、`spring-boot-starter-reactor-netty`（项目未使用）、`javax.xml.bind:jaxb-api`、`maven-javadoc-plugin`、spring-boot-maven-plugin 的 `includeSystemScope`。
- **构建适配**：JDK 23+ 起 javac 不再自动扫描 classpath 发现注解处理器，需在 `maven-compiler-plugin` 中通过 `annotationProcessorPaths` 显式声明 Lombok，否则所有 Lombok 生成的 getter/setter 都会编译报「找不到符号」。

### Jakarta 命名空间迁移

- 32 个 Java 文件的 `javax.servlet.*` → `jakarta.servlet.*`（共 42 处导入）。
- 清理 `FollowQuestionMapper` 中未使用的 `javax.annotation.Priority` 与 `PostMapping` 导入。

### 数据库连接池

- 移除 `com.alibaba:druid` 及 `spring.datasource.type: com.alibaba.druid.pool.DruidDataSource` 配置，改由 Spring Boot 4 默认的 **HikariCP** 接管，并补充连接池参数。
- 测试环境实测 `192.168.0.100:3306` 使用 `root/123456`、库 `community`（13 张表齐备）；配置文件同步更新。

### 验证码

- 删除 `libs/EasyCaptcha-1.5.0-RELEASE.jar` 及 pom 中的 `system` scope 依赖。
- 改为项目内自研模块 `captcha/ImageCaptcha.java` + `captcha/CaptchaUtil.java`：基于 `SecureRandom` 与 Java2D 生成 130×48 PNG，验证码文本以小写形式存入 HttpSession、忽略大小写校验、5 分钟过期；随机数不再使用不安全的 `Random`（规避 CVE-2018-18531）。
- 保持原有 `out()/ver()/clear()` 调用契约，8 处调用点仅修改 import，`/captche/images` 端点与全部前端页面无需改动。
- 选择自研而非引入主流 Maven 验证码库，是因为 easy-captcha 仍编译在 `javax.servlet` 上，与 Jakarta EE 11 不兼容。

### 对象存储

- `io.minio:minio` 3.0.10 → **AWS SDK v2 S3** 实现。
- `MinIOConfigProperties` / `MinIOStorageRepositoryImpl` 替换为 `S3ConfigProperties` / `S3StorageRepositoryImpl`；`MyConfig` 提供 `S3Client`（上传）与 `S3Presigner`（预签名 URL）两个 Bean，显式使用 JDK 自带的 `UrlConnectionHttpClient`，开启 path-style 访问以兼容 MinIO 等 S3 兼容服务。
- `FileStorageRepository` 接口契约不变；对象名自动去除前导 `/`，预签名有效期上限收敛为 SigV4 的 7 天。
- 配置项由 `minio.*` 改为 `s3.*`（endpoint / region / access-key / secret-key / bucket / out-time / path-style-access）。

### 安全与会话

- `JwtUtil` 迁移到 jjwt 0.13.0 新 API（builder / parser 全部改写）；HS256 现在强制要求 32 字节密钥，因此对原配置项 `jwt.key` 做 SHA-256 派生，无需修改配置值。
- `FileApiController` 中唯一的 fastjson `JSONObject` 改为 `Map`，移除 `com.alibaba:fastjson` 依赖。
- Spring Boot 4 默认使用 Jackson 3 (`tools.jackson.*`)，Spring Session 的序列化器由已标记为待删除的 `Jackson2JsonRedisSerializer` 改为 `GenericJacksonJsonRedisSerializer`（Jackson 3，开启默认类型信息以保证会话内自定义对象仍能反序列化为原类型）。
- 会话仍由 Spring Session + Redis 承载；实测测试环境 Redis 未设置密码，已移除配置中错误的 `pzw123456`。

### 配置项迁移

- `spring.redis.*` → `spring.data.redis.*`。
- `logging.file` / `logging.file.max-history` / `logging.file.max-size` → `logging.file.name` + `logging.logback.rollingpolicy.*`。
- 删除 Boot 4 中已不存在的 `spring.mvc.favicon.enabled`。
- 新增 `spring.application.name` 与 `s3.*` 配置段。

### 验证结果

- `mvn clean package -DskipTests` **BUILD SUCCESS**，产出 `target/community-0.0.1-SNAPSHOT.jar`。
- JDK 25 实际启动成功：Spring Boot 4.1.2 / Tomcat 11.0.27，约 8.8 秒；HikariCP 连库成功，热门话题、热门问题、活跃用户、管理数据等定时任务查询均正常，启动日志无 ERROR。
- 页面冒烟：首页、`/sign-in`、`/sign-up`、`/class`、`/about`、`/question/1`、`/admin`、`/chat` 均返回 200，Thymeleaf 3.1 未发现模板解析异常。
- 功能验证：验证码接口返回合法 PNG；验证码会话校验正确返回「验证码错误！」；`/api/checkEmail` 返回正常 JSON；S3 预签名 URL 生成正确；JJWT 签发与解析往返成功。

### 已知事项 / 待办

- `s3.endpoint` 暂沿用旧 MinIO 地址 `http://192.168.147.132:9000`，当前不可达，需改为实际可用的 S3 / MinIO 端点后再验证 `putObject` 上传。
- 前端（Thymeleaf 模板、Vditor、Bootstrap4 等）本轮未改动，留待后续单独升级。

---

## 历史更新（原 README.md「更新日志」章节）

以下条目完整迁移自 `README.md`，保留原始描述。

### 2020-03-29

使用Spring Session Redis

### 2020-03-08

添加对象存储MinIO，升级Spring版本

### 2019-11-10

增加一个在线聊天室

### 2019-11-07

增加远程查看日志功能，在管理员界面查看

### 2019-11-04

添加广告投放功能，进入admin页面即可进行投放广告

### 2019-11-01

优化消息通知显示，可以显示对方回复内容

### 2019-10-27

完成关注用户，话题以及问题

### 2019-10-26

优化发帖时间显示

### 2019-10-24

添加多级评论，点击评论可以 @ 用户

### 2019-10-20

替换 markdown 编辑器为更加好用的 Vditor

修改数据库字符集为 utf8mb4 以便用于更好的支持 emoji

### 2019-10-15

完成话题分类页

### 2019-09-27

完成评论点赞，删除评论

### 2019-09-25

添加问题点赞功能，待完成评论点赞

暂时移除 spring-session-jdbc 等待修复添加 spring-session-jdbc 后造成的登陆序列化异常 BUG

### 2019-09-22

添加 spring-session-jdbc，修改配置文件为 yml，删除不必要的包
