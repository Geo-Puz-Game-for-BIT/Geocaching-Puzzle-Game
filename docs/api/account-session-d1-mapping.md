# C AccountSession 与 D AccountState 映射

日期：2026-11-30  
相关提交：C `a6dfade3297bf2b6b6c64970d8d42a7dc57c8892`，D `9944c7f2bac47cce330fc0935547016940e78a0d`

## 结论

C 的 `AccountSession` 继续作为客户端唯一账号接口。D 的 `AccountStateStore` 作为状态机实现，不另建第二套全局登录态。

`sessionEpoch` 与 C 的 `sessionGeneration` 表示同一个客户端会话代次，必须直接映射：

```text
AccountIdentity.accountId = AccountState.accountId
AccountIdentity.sessionGeneration = AccountState.sessionEpoch
```

每个受保护请求在发起时冻结 `AccountIdentity`；响应返回时由 `AccountCallbackGuard` 比较当前身份。账号或代次不一致时丢弃响应。

## 状态映射

| D `AccountLifecycle` | C `AccountState` | `currentAuth()` | `currentIdentity()` |
|---|---|---|---|
| `SIGNED_OUT` | `SIGNED_OUT` | `null` | `null` |
| `VALID_ONLINE` | `SIGNED_IN` | 当前账号 token | 当前 identity |
| `UNVALIDATED_OFFLINE` | `OFFLINE` | `null` | 当前 identity |
| `TRANSIENT_UNAVAILABLE` | `OFFLINE` | `null` | 当前 identity |
| `SESSION_INVALID` | `INVALIDATED` | `null` | 当前 identity |
| `LOCKED_PENDING_REMOTE_LOGOUT` | `LOCKED` | `null` | 当前 identity |
| `LOCKED_REMOTE_CONFIRMED` | `LOCKED` | `null` | 当前 identity |

登录请求进行中时，由 D 的登录控制器向 C 暴露 `SIGNING_IN`。该状态不得作为可受保护请求状态，`currentAuth()` 仍返回 `null`。

## token 持有边界

`AccountState` 不直接公开原始 token。D 的账号会话控制器在登录或恢复成功后同时持有：

- `AccountStateStore` 中的账号和代次状态；
- token 的内存安全持有；
- `AccountSession.context` 所需的组合快照。

只有 `ProtectedRequestAccess.ALLOWED` 时，`currentAuth()` 才返回 `AccountAuth(token, identity)`。离线、锁定和失效状态必须返回 `null`。

## 请求冻结

网络层继续使用 C 的 `AuthTokenProvider`：

```kotlin
AccountSession.asTokenProvider()
```

业务层在发起上传、提交或恢复查询前额外冻结 `currentIdentity()`。D 的 `beginRequest()` 可作为内部二次校验，但不得要求 C 的 store、ViewModel 或网络层维护第二组代次。

## 账号切换与退出

| 事件 | D 状态动作 | C 侧结果 |
|---|---|---|
| 登录成功 | `onAuthenticated(accountId, sessionId)` | 新 identity，代次递增 |
| 网络暂时失败 | `onTransientFailure()` | `OFFLINE`，本人缓存只读 |
| 明确 INVALID/REPLACED | `onExplicitInvalidation(reason)` | `INVALIDATED`，受保护请求关闭 |
| 用户确认退出 | `beginLogout()` | `LOCKED`，禁止新业务 |
| 远端退出已确认 | `confirmRemoteLogout()` | `LOCKED`，token 清除 |
| 完成本地收口 | `clearCompletedLogout()` | `SIGNED_OUT`，代次递增 |
| 账号切换 | 先完成旧账号退出，再登录新账号 | store 重新分区，旧回调全部 stale |

不得以动画结束、页面跳转或本地封存成功代替 D 的状态转换。

## 维护人待确认

接口映射已在 D 侧确定，但 G08 要求继续由 D/C 向 E 确认 Android 共用层实际维护人。确认前，本文件作为交接依据，不在 C 分支之外复制第二套 `AccountSession` 实现。
