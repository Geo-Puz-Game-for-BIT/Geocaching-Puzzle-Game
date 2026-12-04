# P1 Account, Session and Online Progress Design

## Goal

在现有地标、打卡和拼图服务之上增加真实用户名密码账户、单一有效会话、旧包灰度模式和账号级在线进度恢复，并为 Android 共用层定义唯一 `AccountState` 协议。

## Architecture

服务端继续使用 Node.js、TypeScript 和 PostgreSQL。`users` 扩展真实账户字段，新 `user_sessions` 表保存 Token 哈希，登录事务通过用户行锁和部分唯一索引保证单一有效会话。`GET /progress` 只负责账号级恢复摘要和探索中心分页，完整拼图继续使用既有 `GET /puzzles/{puzzleId}`。

客户端共用层维护唯一的 `AccountState`、`sessionEpoch` 和请求冻结上下文。A 只消费状态，B 负责页面与账号切换接线，C 负责相机草稿和封存结果。P2 探索写入、P3 离线打卡和 P4 管理员页面不在本设计内。

## Requirements

- 用户可注册、登录和退出。
- 同一账户任何时刻最多一条有效会话。
- 新登录替换旧会话，旧设备停止受保护请求并保留本地未同步数据。
- 网络失败、超时、5xx 和未知异常不能注销账号。
- 服务端明确失效、替换或退出才进入 `SESSION_INVALID`。
- 已登录但未完成服务端校验时，只允许读取归属和版本可确认的本人缓存。
- 主动锁定跨重启保持锁定。
- 登录成功只表示账号就绪；地图、照片、草稿和拼图独立恢复。
- 旧演示数据不自动迁移到真实账户。
- `DEMO`、`HYBRID`、`ACCOUNT` 的行为必须由配置控制和启动校验。
- 旧包在 ACCOUNT 切换前必须继续在 HYBRID 下运行。

## Account State

共享状态由 D 定义，Android 集成分支实现：

```text
AccountState
  accountId: string?
  sessionId: string?
  sessionEpoch: long
  verification: UNVERIFIED | VERIFIED | FAILED_TRANSIENT | FAILED_TERMINAL
  lockState: UNLOCKED | LOCKED_PENDING_REMOTE_LOGOUT | LOCKED_REMOTE_CONFIRMED
  cacheAccess: NONE | READ_OWN | READ_OWN_RESULT
  protectedRequestAccess: DENIED | ALLOWED | RETRYABLE
  invalidationReason: NONE | INVALID | REPLACED | LOGGED_OUT | DEMO_DISABLED
  logoutPhase: NOT_LOGGING_OUT | LOCAL_LOCKED_REMOTE_PENDING | REMOTE_CONFIRMED
```

状态转换：

| 当前状态 | 事件 | 下一状态 |
|---|---|---|
| `SIGNED_OUT` | 登录或注册成功 | `VALID_ONLINE` |
| `VALID_ONLINE` | 网络失败、超时或 5xx | `TRANSIENT_UNAVAILABLE` |
| `VALID_ONLINE` | 明确 `AUTH_SESSION_*` | `SESSION_INVALID` |
| `TRANSIENT_UNAVAILABLE` | 请求恢复成功 | `VALID_ONLINE` |
| `UNVALIDATED_OFFLINE` | 请求恢复成功 | `VALID_ONLINE` |
| `UNVALIDATED_OFFLINE` | 明确会话失效 | `SESSION_INVALID` |
| 任一非退出状态 | 用户确认退出 | `LOCKED_PENDING_REMOTE_LOGOUT` |
| `LOCKED_PENDING_REMOTE_LOGOUT` | 远端返回 204 或已退出 | `LOCKED_REMOTE_CONFIRMED` |
| `LOCKED_PENDING_REMOTE_LOGOUT` | 网络失败 | 保持当前状态并允许重试 |

`sessionEpoch` 在登录、注册、替换、退出和账户切换时递增。每个请求在发起时冻结 `accountId + sessionEpoch`；响应返回时如果当前上下文已变化，直接丢弃。

## Request Context

受保护请求只使用当前 Token 主体，客户端不得发送任意 `userId` 作为授权依据。响应处理顺序：

1. 比较响应关联的 `accountId` 与当前账号。
2. 比较发起时 `sessionEpoch` 与当前世代。
3. 任一不匹配则丢弃结果。
4. 匹配时才应用成功数据或错误映射。
5. 同一世代的多个明确会话失效只触发一次状态转换和提示。

## Progress Recovery

恢复顺序：

1. `GET /auth/session` 验证会话。
2. 账号就绪后并行启动 B、C 各自的模块恢复。
3. 地图调用 `GET /progress?limit=100`。
4. 地图合并探索中心和已完成地标。
5. 对每个 `puzzleSummary.puzzleId` 调用 `GET /puzzles/{puzzleId}`。
6. 当 `nextCursor != null` 时继续拉取探索中心。

完成条件：

- 探索中心：所有页面成功，且最后一次成功响应 `nextCursor == null`。
- 已完成地标：所属 `/progress` 响应成功。
- 拼图：所有摘要对应详情请求成功。

失败规则：

- 请求失败、超时或 5xx 保持“加载失败/可重试”，不能显示为零。
- 空数组只有成功 `200` 才能解释为空。
- 摘要与详情不一致时使用详情。
- 详情失败不撤销其他已加载模块，但该拼图不得标记为完成。
- 会话明确失效后停止旧 `sessionEpoch` 的全部恢复。

## Logout and Sealing

退出流程：

1. 用户确认退出。
2. 立即设置 `LOCAL_LOCKED_REMOTE_PENDING`，锁定界面并禁止新业务。
3. 完成 D/C 约定的本地封存。
4. 不删除 Token 和封存证据，调用 `POST /auth/logout`。
5. 收到 204 或明确已退出后设置 `REMOTE_CONFIRMED`。
6. 网络失败保持待确认，支持手动和联网自动重试。

待确认期间禁止登录新账号。允许的旧账号查询必须绑定原 `ownerUserId` 和旧 Token，结果只能用于封存或恢复证据，不得进入新账号页面。

本地封存成功不等于远端注销成功。退出响应丢失时使用同一 Token 重试。`AUTH_SESSION_REPLACED` 或 `AUTH_SESSION_INVALID` 表示 Token 已不能执行远端退出，但完成本地封存后才可收口。

## Server Model

### Users

- `username`
- `username_normalized`
- `password_hash`
- `role`
- `last_login_at`

### User Sessions

- `id`
- `user_id`
- `token_hash`
- `created_at`
- `revoked_at`
- `revocation_reason`

### Index and Constraints

```sql
CREATE UNIQUE INDEX uq_user_sessions_active
ON user_sessions (user_id)
WHERE revoked_at IS NULL;
```

### Login Transaction

1. 按归一化用户名查询用户并锁定该行。
2. 使用恒定时间比较验证 scrypt 密码。
3. 撤销其他有效会话，原因 `REPLACED`。
4. 生成随机 Token，计算带 pepper 的哈希。
5. 插入新会话。
6. 返回原始 Token、`SessionInfo` 和 `AccountUser`。

## Authentication Modes

| 模式 | 旧 Demo Token | 真实账户 | 行为 |
|---|---:|---:|---|
| `DEMO` | 允许 | 拒绝 | 旧包回归 |
| `HYBRID` | 允许 | 允许 | 灰度 |
| `ACCOUNT` | 拒绝 | 允许 | 正式 |

`ACCOUNT` 模式检测到启用的 Demo Token 配置时启动失败。`HYBRID` 输出不含敏感值的警告。未知模式启动失败。

## Testing

契约：

- OpenAPI 3.1 校验通过。
- 注册和登录响应包含 `token`，`Password.writeOnly == true`。
- 用户名规则与决策状态已冻结。
- `/progress` 使用嵌套 `point`、固定摘要和可空 `nextCursor`。
- 新错误码映射到约定的 HTTP 状态。

服务端：

- 真实 PostgreSQL 并发登录最终只有一条有效会话。
- 注册、登录、退出和会话查询。
- 响应丢失后的重试与幂等。
- Demo、HYBRID、ACCOUNT 权限矩阵。
- 双账户不能读取对方探索中心、打卡或照片。

客户端：

- 网络失败不注销。
- 多个 401 只触发一次转换。
- 旧世代成功和失败均不污染新账号。
- 主动锁定跨重启。
- 单个业务模块失败不退出账号。
- 旧演示缓存不进入真实账户。

发布：

- HYBRID 下旧包可用。
- ACCOUNT 切换与回退。
- 迁移、备份、恢复、目录读回和部署证据。
- 双设备会话替换和旧账号恢复。

## Security and Privacy

- 密码只保存 scrypt 哈希。
- 原始 Token 不落库、不写日志。
- 日志不记录密码、Token、完整坐标或照片内容。
- 旧演示账号不能调用 `/progress` 或账户接口。
- 管理接口不属于 P1。

## Migration and Rollout

当前服务端能力基线是 `feat/cloudbase-api-poc@346d6fc`。工作包引用的 A 后端重建记录与 `20261121103000` 迁移尚未进入本地可见 refs，因此实现必须等待该基线并先做差异核对。

不得在当前分支直接删除演示认证。迁移顺序：

1. 基于 A 的重建记录创建实现分支。
2. 核对用户、challenge、checkin、photo、attempt 触发器和迁移历史。
3. 部署新表与接口，保持 `AUTH_MODE=HYBRID`。
4. 新 APK 在测试账户完成双账户、替换、恢复和锁定验收。
5. 记录最低构建版本。
6. 切换 `AUTH_MODE=ACCOUNT`。
7. 失败时回退 `HYBRID`，保留账户、会话和进度表。

## Out of Scope

- P2 探索中心写入与 outbox。
- P3 离线打卡补偿。
- P4 管理员接口和页面。
- 密码修改或找回。
- 新地图资源远程下发。
