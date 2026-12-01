# D AccountState 到 C AccountSession 的桥接

日期：2026-11-30  
基线：C `a6dfade3297bf2b6b6c64970d8d42a7dc57c8892`  
D 状态来源：`9944c7f2bac47cce330fc0935547016940e78a0d`

## 实现

`AccountStateSessionBridge` 实现 C 的 `AccountSession`：

- 继续使用 C 的 `AccountContext` 作为 UI 和业务层唯一观察入口；
- 将 D `AccountSessionState.identityGeneration` 映射为 `AccountIdentity.sessionGeneration`；
- 将 D `AccountSessionState.permissionGeneration` 提供给 B 地图 adapter 检测权限变化；
- `sessionEpoch` 仅用于受保护请求冻结和迟到响应隔离；
- 只在 `ProtectedRequestAccess.ALLOWED` 时提供 `AccountAuth`；
- 离线、锁定和失效状态保留 identity，但 `currentAuth()` 返回 `null`；
- 登录开始时暴露 `SIGNING_IN`，不授予受保护请求权限；
- 旧账号或旧代次继续由 C `AccountCallbackGuard` 丢弃。

## 状态映射

| D `AccountLifecycle` | C `AccountState` |
|---|---|
| `SIGNED_OUT` | `SIGNED_OUT` |
| `SIGNING_IN` | `SIGNING_IN` |
| `VALID_ONLINE` | `SIGNED_IN` |
| `UNVALIDATED_OFFLINE` | `OFFLINE` |
| `TRANSIENT_UNAVAILABLE` | `OFFLINE` |
| `SESSION_INVALID` | `INVALIDATED` |
| `LOCKED_PENDING_REMOTE_LOGOUT` | `LOCKED` |
| `LOCKED_REMOTE_CONFIRMED` | `LOCKED` |

## 命名调整

C 已有枚举 `AccountState`。为避免同名冲突，D 的完整状态快照命名为 `AccountSessionState`；状态机实现仍为 `AccountStateStore`。

## 验证

```text
gradlew.bat :app:testDebugUnitTest
```

结果：21 个测试类、154 个测试，0 失败、0 错误、0 跳过。

```text
gradlew.bat :app:lintDebug --rerun-tasks
```

结果：通过。

## 未完成

- 真实登录、注册、登出和会话校验网络控制器尚未接入本桥接。
- token 的安全持久化、主动锁定跨重启和 DataStore 状态恢复仍需 D/C 共享层维护人实现。
- 本桥接当前以独立快照提交，等待 E 确认实际维护人后合入 C 分支。

## 代次边界

- `identityGeneration`：只在开始新身份、登录成功和完成退出时推进；同身份锁定、离线、失效不推进。
- `permissionGeneration`：任一被接受的权限变化都推进，包括在线/离线、校验恢复、失效、锁定和远端退出确认。
- `sessionEpoch`：每个受保护请求发起时冻结；用于旧响应丢弃。

B 的 `MapAccountAdapter` 应使用 `permissionGeneration` 推进地图内部 generation，不得把它作为登录身份。C 的 `AccountIdentity.sessionGeneration` 继续使用 `identityGeneration`。
