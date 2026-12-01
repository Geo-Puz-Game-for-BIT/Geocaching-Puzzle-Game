# 账号 P1 本地回归记录

日期：2026-11-30  
工作区：`D:\BIT\软件工程\.tmp\account-p1-implementation`  
分支：`feat/account-p1-implementation`
实现提交：`cc3a3e24f770a0a0c5879ac61e325cf40f21abf9`

## 已验证

```text
npm test
```

结果：21 个测试文件通过、2 个真实数据库测试文件跳过；118 个测试通过、12 个跳过。

```text
npm run typecheck
```

结果：通过。

```text
npm run api:contract
```

结果：`OpenAPI contract and canonical campus fixture are valid.`

```text
npm run build:cloud --workspace @geotreasure/cloudbase
```

结果：`deploy/dist/main.cjs` 与 `deploy/photo-cleanup/index.js` 构建成功。

```text
git diff --check
```

结果：通过。

## 覆盖内容

- scrypt 密码哈希和恒定时间校验。
- 会话 token 随机生成、pepper SHA-256 存储和重复生成区分。
- 用户名归一化、用户名和密码规则、重复用户名映射。
- 登录不泄露用户名是否存在。
- 登录原子替换旧会话。
- 注销有效、已注销、被替换和无效 token 的四种结果。
- Demo、HYBRID、ACCOUNT 配置校验。
- Demo token、真实账号 token、失效原因和账号专用接口门禁。
- 注册、会话查询、登出和 `/progress` HTTP 路由。
- `/progress` 稳定分页、匿名游标、账号过滤和拼图摘要。
- 账号迁移结构、单有效会话索引、探索中心表和三个 RPC。
- 现有地标、打卡、照片清理和恢复测试全部回归通过。

## 尚未验证

- 真实 PostgreSQL 执行账号迁移和账号数据库集成测试。
- 公共 CloudBase 环境和函数部署。
- 双设备并发登录、旧 token 替换和真实网络丢响应。
- 旧 APK 在 HYBRID 下的实机回归。
- ACCOUNT 模式切换与回退。
- Android 账号页面、持久化和 C `AccountSession` 接线。

独立客户端桥接分支 `feat/account-session-bridge@1c14696a4907030a2fd808cde6e85372cba13fba`
已完成 `AccountStateSessionBridge` 并通过：

- Android 21 个测试类、151 个测试，0 失败、0 错误、0 跳过；
- `lintDebug --rerun-tasks` 通过。

本机未配置可用 PostgreSQL/Docker，且没有已授权公共环境部署凭据。以下命令需要在具备测试数据库的环境中执行：

```text
npm run api:test:database
```

当前 Node 为 `v24.19.0`，仓库声明 `24.20.0`。正式合并或发布前应在锁定版本重跑全套检查。
