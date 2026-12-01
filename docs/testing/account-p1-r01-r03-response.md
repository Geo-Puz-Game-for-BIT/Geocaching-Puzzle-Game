# R01-R03 修复与验证回应

日期：2026-12-01

## R01：Unicode 密码长度一致

位置：

- `cloudbase/functions/api/handlers/accounts.ts`

修改：

- 注册和登录统一使用 `Array.from(value).length` 按 Unicode 码点计数。
- 登录用户名和密码边界同步使用相同口径。

验证：

- `account-login-logout.test.ts`
- 40 个 emoji（码点数 40、UTF-16 长度 80）可注册。
- 同一用户名和密码随后可登录。
- 普通密码错误规则保持不变。

结果：通过。

## R02：DEMO 模式关闭账号路由

位置：

- `cloudbase/functions/api/app.ts`

修改：

- `/auth/register` 和 `/auth/login` 在读取请求体、计算密码哈希和调用 RPC 前检查 `AUTH_MODE`。
- `DEMO` 返回 `401 AUTH_REQUIRED`，消息明确说明账号认证未启用。
- 未新增 OpenAPI 错误码，沿用既有错误码。

验证：

- `account-routes.test.ts`
- `DEMO` 下注册和登录均返回 401，且数据库 fetch 调用次数为 0。
- `HYBRID` 注册成功路径保持有效。
- `ACCOUNT` 且未配置 Demo Token 时注册成功路径保持有效。

结果：通过。

## R03：明确失效后拒绝迟到校验恢复

位置：

- `core/account/AccountStateStore.kt`

修改：

- `onSessionValidated(sessionId)` 在 `SESSION_INVALID` 终态直接返回 `false`。
- 明确失效原因和拒绝权限保持不变。
- 正常离线后的合法会话校验仍可恢复为在线。

验证：

- `AccountStateStoreTest`
- 替换失效先到、旧 session 校验后到时，状态保持 `SESSION_INVALID`。
- `beginRequest()` 继续返回 `null`。
- 正常 `UNVALIDATED_OFFLINE → VALID_ONLINE` 恢复通过。
- `AccountStateSessionBridgeTest` 验证桥接不会重新暴露旧 Token。

结果：通过。

## 回归结果

服务端：

- `npm test`：118 通过、12 个真实数据库测试跳过。
- `npm run typecheck`：通过。
- `npm run api:contract`：通过。
- CloudBase 构建：通过。

Android 桥接：

- 21 个测试类、151 个测试通过，0 失败、0 错误、0 跳过。
- `lintDebug --rerun-tasks`：通过。

真实 PostgreSQL、部署、HYBRID、旧 APK 和手机联调仍未执行。
