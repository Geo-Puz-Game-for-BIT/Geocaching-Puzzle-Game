# ADR-0004：P1 账号、单一会话与在线进度恢复

状态：Accepted

日期：2026-11-24

负责人：D（张博淳）

## 1. 背景

现有服务端使用固定 `DEMO_AUTH_TOKEN` 和固定 `DEMO_USER_ID`。业务表已经按 `user_id` 隔离，但还没有真实账户、会话表、账号接口和账号级在线进度恢复接口。

E 批准的 P1 范围只包含：

- 用户名密码注册与登录。
- 单一有效会话。
- `DEMO`、`HYBRID`、`ACCOUNT` 三种认证模式。
- 探索中心只读分页、已完成地标和拼图摘要恢复。

P2 探索中心写入与 outbox、P3 离线打卡、P4 管理员页面不进入 P1。

## 2. 决策

### 2.1 账户与会话

`users` 增加：

- `username`
- `username_normalized`
- `password_hash`
- `role`
- `last_login_at`

`user_sessions` 保存：

- `id`
- `user_id`
- `token_hash`
- `created_at`
- `revoked_at`
- `revocation_reason`

数据库使用部分唯一索引保证每个用户最多一条 `revoked_at IS NULL` 的会话：

```sql
CREATE UNIQUE INDEX uq_user_sessions_active
ON user_sessions (user_id)
WHERE revoked_at IS NULL;
```

登录事务先锁定用户行，再撤销其他有效会话并插入新会话。并发登录按提交顺序执行，最后提交成功的会话有效。并发登录不要求只有一个 HTTP 请求返回成功。

原始 Token 只返回一次。数据库只保存带 `SESSION_TOKEN_PEPPER` 的 SHA-256 哈希。

### 2.2 用户名与密码

用户名固定为：

- 3 至 20 个 ASCII 字符。
- 首字符为 ASCII 字母。
- 其余字符允许 ASCII 字母、数字和下划线。
- 正则：`^[A-Za-z][A-Za-z0-9_]{2,19}$`。
- 按小写归一化后唯一。

密码长度为 8 至 64 个 Unicode 字符，使用 scrypt 加随机盐保存。登录失败不得区分用户名不存在与密码错误。

### 2.3 认证模式

| 模式 | Demo Token | 账户会话 | 用途 |
|---|---:|---:|---|
| `DEMO` | 允许 | 拒绝 | 旧包回归 |
| `HYBRID` | 允许 | 允许 | 灰度与联合验证 |
| `ACCOUNT` | 拒绝 | 允许 | 正式账户模式 |

`ACCOUNT` 模式下仍存在 `DEMO_AUTH_TOKEN` 配置时启动失败。`HYBRID` 启动时输出不含 Token 的兼容模式警告。未知模式启动失败。

### 2.4 客户端 AccountState

D 提供统一状态协议和参考状态机。B 消费状态并接线页面，C 消费权限和封存结果。A 不在页面内维护第二份登录判断。

状态对象至少包含：

- `accountId`
- `sessionId`
- `sessionEpoch`
- `verification`
- `lockState`
- `cacheAccess`
- `protectedRequestAccess`
- `invalidationReason`
- `logoutPhase`

`cacheAccess` 的取值为 `NONE`、`READ_OWN` 或 `READ_OWN_RESULT`。`READ_OWN_RESULT` 只允许退出待确认期间读取原账号的受控封存或结果证据。

`sessionId` 是服务端签发的会话版本。`sessionEpoch` 是客户端单调值，在登录、会话替换、退出和账户切换时递增。

允许的公开状态：

| 状态 | 缓存读取 | 受保护请求 | 说明 |
|---|---:|---:|---|
| `SIGNED_OUT` | 否 | 否 | 没有当前账号 |
| `VALID_ONLINE` | 是 | 是 | 会话已验证 |
| `UNVALIDATED_OFFLINE` | 是 | 否 | 启动时联网校验失败，但归属和版本可确认 |
| `TRANSIENT_UNAVAILABLE` | 是 | 按恢复条件重试 | 网络、超时、5xx 或未知异常 |
| `SESSION_INVALID` | 否 | 否 | 服务端明确失效、替换或退出 |
| `LOCKED_PENDING_REMOTE_LOGOUT` | 仅受控旧账号结果 | 否 | 本机已锁定，远端待确认 |
| `LOCKED_REMOTE_CONFIRMED` | 否 | 否 | 远端退出已结束 |

网络失败、超时、5xx 和未知异常不得转换为 `SESSION_INVALID`。主动锁定跨重启保持锁定。

### 2.5 请求冻结与迟到结果

每个受保护请求在发起时冻结：

- `accountId`
- `sessionEpoch`

服务端始终按 Bearer Token 主体授权。响应返回时，如果当前账号或 `sessionEpoch` 已变化，成功和失败结果都必须丢弃，不得更新新账号界面。

同一会话的多个 `401` 只允许触发一次全局状态转换和一次用户提示。

### 2.6 在线进度恢复

`GET /progress` 返回：

- 一页按服务端 `syncSeq` 升序排列的探索中心。
- 不透明 `nextCursor`。
- 已完成地标 ID。
- 固定结构的 `puzzleSummaries`。

完整拼图继续使用 `GET /puzzles/{puzzleId}`，不在 `/progress` 定义第二套拼图模型。

页面或详情失败不得渲染成零进度。只有成功 `200` 才能建立空页或空集合。拼图摘要与详情暂时不一致时以详情为准，客户端不得自行发奖。

拼图恢复完成条件是所有 `puzzleId` 的详情请求成功；探索恢复完成条件是 `nextCursor` 为空且所有页面成功。任一模块失败只影响该模块，不退出账号。

### 2.7 退出三阶段

退出状态：

1. `NOT_LOGGING_OUT`
2. `LOCAL_LOCKED_REMOTE_PENDING`
3. `REMOTE_CONFIRMED`

用户确认退出后立即锁定界面并禁止新业务。网络失败时保留 Token 和封存证据，提供重试及联网后自动重试，不保存密码，不开放新账号登录。

`204`、`AUTH_SESSION_LOGGED_OUT` 和协议明确的已结束状态可以确认远端退出。`AUTH_SESSION_INVALID`、`AUTH_SESSION_REPLACED` 和 `AUTH_SESSION_LOGGED_OUT` 都表示旧 Token 不再有效，但本地封存仍必须先完成。缺少认证头、网络失败、超时、5xx 和普通错误不得作为终态。

旧账号退出响应丢失时，使用同一 Token 幂等重试。旧账号请求在远端已落库的结果，通过重新登录后的账号级恢复流程取得。

### 2.8 本地隔离

本地数据命名空间必须包含 `ownerUserId`：

```text
account:<ownerUserId>:checkin_draft
account:<ownerUserId>:completed_landmarks
account:<ownerUserId>:exploration_centers
account:<ownerUserId>:outbox
legacy-demo:checkin_draft
legacy-demo:exploration_progress
```

旧演示数据和设备全局缓存不自动迁移到首个真实账户。切换账户先取消旧任务并清理界面，再恢复新账户。

### 2.9 基线与发布

当前 `feat/cloudbase-api-poc@346d6fc` 是现有服务端能力基线，但工作包引用的 A 后端重建记录和 `20261121103000` 迁移不在本地可见 refs 中。

服务端实现必须基于 A 的重建记录另开分支。接入前核对：

- 现有 challenge 外键。
- `checkin_attempts` 触发器。
- 照片和用户复合外键。
- 已有 `captured_at`。
- 旧演示数据命名空间。
- 真实 PostgreSQL 迁移与回退。

不直接删除演示认证。先在 `HYBRID` 完成旧包兼容、双账户隔离、并发登录、会话替换和在线恢复，再切换 `ACCOUNT`。

## 3. 影响

正面影响：

- P1 可以独立冻结、实现和验收。
- 单一主动会话有数据库级约束。
- 旧包与真实账户可在灰度期并存。
- 账号失效、网络失败和主动锁定不再混淆。
- 迟到响应不能污染新账号。

代价：

- HYBRID 期间保留两套认证。
- 旧演示数据永久隔离，不自动迁移。
- 断网不能真正注销远端会话，只能本地锁定并等待联网确认。
- 服务端实现依赖 A 的重建基线和迁移核对。

## 4. 不包含

- 探索中心写入与 outbox。
- 离线打卡补偿。
- 管理员账户、接口和页面。
- 密码找回或修改。
- 多账号快捷切换。
- 新地图资源远程下发。
