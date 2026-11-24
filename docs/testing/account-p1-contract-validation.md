# P1 账号契约校验记录

日期：2026-11-24

分支：`feat/account-p1-contract`

基线：`feat/cloudbase-api-poc@346d6fc`

## 工具

- Node.js：`v24.19.0`
- npm：`11.17.0`
- OpenAPI：`3.1.0`
- `@apidevtools/swagger-parser`：`10.1.0`
- Vitest：`5.0.5`

仓库的 `engines.node` 为 `24.20.0`。本次隔离工作区使用 `npm ci --engine-strict=false` 安装依赖，实际校验运行在 Node `v24.19.0`。正式合并前应在锁定的 Node `24.20.0` 再跑一次，避免工具链偏差。

## 命令与结果

```text
npm run typecheck
```

结果：通过。

```text
npm test
```

结果：12 个测试文件通过、1 个跳过；75 个测试通过、10 个跳过。

```text
npm test --workspace @geotreasure/cloudbase -- tests/account-contract.test.ts
```

结果：5 个 P1 账号契约测试通过。

```text
npm run api:contract
```

结果：`OpenAPI contract and canonical campus fixture are valid.`

```text
git diff --check
```

结果：无空白错误。

## 已关闭的契约项

- F01：`AuthResponse.data.token` 是成功响应必填值，`Password.writeOnly` 仍为 `true`。
- F03：失败页和拼图详情不得渲染为零进度；只有成功 `200` 才建立空集合。
- F04：用户名规则已标记为 `confirmed`；OpenAPI 3.1 校验命令与结果已登记。

F02 的模式和启动校验行为已写入 ADR，仍需 E 在正式回执中登记关闭。

## 尚未进入实现

服务端账号表、`user_sessions`、认证处理程序、`/progress` 实现和 A 的 `20261121103000` 迁移尚未合并。当前分支只完成契约和设计基线，不包含可部署的账号功能。

## Android AccountState

分支：`feat/account-state-p1`

提交：`9944c7f`

基线：`integration/e2e-658a46b@c6ad301`

```text
gradlew.bat :app:testDebugUnitTest
```

结果：通过，包含 5 个 `AccountStateStoreTest` 场景以及现有 Android 单元测试。

```text
gradlew.bat :app:lintDebug --rerun-tasks
```

结果：通过。

已覆盖：

- 网络失败不撤销会话。
- 明确失效只触发一次状态转换和一次世代递增。
- 账号切换后旧请求上下文失效。
- 退出待确认期间锁定并禁止新账号登录。
- 未验证离线会话只能读取本人缓存，不能发送受保护请求。
