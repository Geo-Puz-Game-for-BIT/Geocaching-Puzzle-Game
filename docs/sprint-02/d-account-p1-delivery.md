# D 账号 P1 实现交付

日期：2026-11-30  
分支：`feat/account-p1-implementation`  
实现提交：`cc3a3e24f770a0a0c5879ac61e325cf40f21abf9`  
基线：`feat/account-p1-contract@2c2705b`

客户端桥接分支：`feat/account-session-bridge`  
客户端桥接提交：`1c14696a4907030a2fd808cde6e85372cba13fba`

## 本次完成

### 账号迁移

新增 `cloudbase/migrations/20261130120000_account_session_and_progress.sql`：

- 扩展 `users`：用户名、归一化用户名、密码哈希、角色和最后登录时间。
- 新增 `user_sessions`：token 哈希、撤销时间、撤销原因和单有效会话唯一索引。
- 新增 `exploration_centers`：账号隔离、稳定自增 `sync_seq` 和账号内客户端 ID 唯一约束。
- 新增 `register_account`、`replace_account_session`、`logout_account_session` 原子函数。
- 保留旧 Demo 用户和既有打卡数据，不自动迁移演示数据。

同时按 A 的固定 SHA 纳入三个既有迁移：

- `20261109193000_hide_incomplete_active_landmarks.sql`
- `20261109200500_allow_integration_fixture_landmarks.sql`
- `20261121103000_calibrate_landmark_coordinates.sql`

### 认证与授权

- 实现 `DEMO`、`HYBRID`、`ACCOUNT` 配置和启动校验。
- Demo token 在 HYBRID 下继续可用；账号专用接口拒绝 Demo principal。
- 真实 token 通过 pepper SHA-256 后查询会话。
- 明确映射 `AUTH_SESSION_INVALID`、`AUTH_SESSION_REPLACED`、`AUTH_SESSION_LOGGED_OUT`。
- 所有受保护业务路由统一使用 Token 主体作为 `userId`，不接受请求体指定用户。

### 账号接口

- `POST /auth/register`
- `POST /auth/login`
- `GET /auth/session`
- `POST /auth/logout`
- `GET /progress`

登录使用用户行锁和单有效会话索引完成替换。登出对同一 token 幂等，替换会话返回明确错误。

### 在线恢复

`GET /progress` 返回：

- 账号级探索中心稳定分页；
- 已完成地标 ID；
- 固定校区拼图的摘要。

分页游标封装最后 `sync_seq`，非法游标返回 `INVALID_REQUEST`。完整拼图详情继续使用既有 `GET /puzzles/{puzzleId}`，P1 不新增探索写入。

### 测试与工具

- 新增密码、token、注册、登录、登出、认证模式、路由、进度和迁移测试。
- 新增账号真实 PostgreSQL 集成测试，默认在无 `RUN_DATABASE_INTEGRATION=1` 时跳过。
- 新增 Bruno 注册、登录、会话、进度和登出请求模板。
- 新增 C↔D1 状态映射文档。
- 独立客户端桥接分支通过 Android 151 个单元测试和 `lintDebug`。
- R01–R03 的逐项修复与验证见 `docs/testing/account-p1-r01-r03-response.md`。

## 当前验证结果

- 单测：118 通过，12 跳过。
- typecheck：通过。
- OpenAPI 3.1 和 canonical fixture：通过。
- CloudBase 函数构建：通过。
- 真实 PostgreSQL：未执行。
- 公共环境部署：未执行。
- 实机联调：未执行。

详见 `docs/testing/account-p1-regression.md`。

## F01-F04 位置

- F01：`docs/api/openapi.yaml`、`cloudbase/tests/account-contract.test.ts`。
- F02：`cloudbase/functions/api/config.ts`、`cloudbase/tests/auth-mode.test.ts`。
- F03：`cloudbase/functions/api/handlers/progress.ts`、`cloudbase/tests/progress-recovery.test.ts`。
- F04：`docs/api/openapi.yaml`、`cloudbase/tests/account-contract.test.ts`。

## 发布前置条件

1. 在可用 PostgreSQL 环境执行全部迁移和 `npm run api:test:database`。
2. 配置 `AUTH_MODE=HYBRID`、`DEMO_AUTH_TOKEN`、`SESSION_TOKEN_PEPPER` 和既有 CloudBase 配置。
3. 部署新函数产物，验证 `/health`、旧 Demo 地标接口和真实账号注册登录。
4. 完成双账号隔离、并发登录、旧 token 替换、登出重试和断网恢复。
5. 完成旧 APK 兼容验证后，再决定是否切换 `AUTH_MODE=ACCOUNT`。
6. 记录部署 SHA、迁移历史、目录读回、备份和回退结果。

## 仍需 E 确认

- D/C Android 共用层实际维护人。
- 公共测试数据库和部署环境责任人。
- HYBRID 灰度窗口及最低支持 APK。
- 旧 Demo 数据是否清理、保留或标记 legacy 的产品口径。
