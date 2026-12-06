# API 契约

Android 客户端与云端共同遵守的 HTTP 契约。

- 负责人：张博淳（D）
- 契约版本：`1.3.0-poc`
- 正式契约：[openapi.yaml](./openapi.yaml)
- 服务端实现：`cloudbase/functions/api/`
- 客户端调用方：B 的地图与主流程、C 的相机与上传流程
- 团队接入与凭据共享规则：[CloudBase 协作接入包](../sprint-01/cloudbase-collaboration-handoff.md)

坐标统一为 `GCJ02`，时间统一为 UTC ISO 8601，距离字段统一以 `Meters` 结尾，JSON 字段统一使用 `camelCase`。

## 校园目录模型

地标、拼图和碎片与 B/C 的 Android 领域模型保持一致：

- 拼图 ID：`puzzle_liangxiang_campus`
- 校区区块：`section_north`、`section_east`、`section_south`
- 每个区块固定 `2x2`，共 12 个地标和 12 个碎片
- 地标 ID：`lmk_<zone>_<name>`
- 碎片 ID：`fragment_<zone>_<name>`
- 任务 ID：`task_<zone>_<name>`
- 地标响应包含 `campusZone`、`fragmentId`、`pieceIndex`、`coordinateVerified` 和 `checkInArea`
- `checkInArea` 使用 `circle` 或 `polygon` 判别联合，多边形顶点使用相对地标的米制偏移

当前开发坐标均为 `coordinateVerified=false`。正式开放打卡前必须完成实地核验。

修改契约前先提交 `[S1][Contract]` Issue，并通知 B、C、D、E；涉及 UI 时同时通知 A。

## P1 账号与在线进度

P1 新增以下契约：

- `POST /auth/register`
- `POST /auth/login`
- `GET /auth/session`
- `POST /auth/logout`
- `GET /progress`

账号契约使用 OpenAPI 3.1，`AuthResponse.data.token` 是登录和注册成功响应中的必填值；`Password` 仍为 `writeOnly`。`/progress` 只返回探索中心分页、已完成地标和固定结构的拼图摘要，完整拼图继续使用 `GET /puzzles/{puzzleId}`。

响应失败不得被解释为零进度。只有成功 `200` 才能建立空页或空集合；拼图详情失败可重试，且不得由客户端自行发奖。

服务端实现分支为 `feat/account-p1-implementation`，包含：

- 真实账号注册、登录、会话校验和幂等登出；
- 单账号单有效会话及会话替换原因；
- 账号级探索中心分页和拼图摘要；
- `DEMO`、`HYBRID`、`ACCOUNT` 三种认证模式。

部署必须显式配置 `AUTH_MODE` 和 `SESSION_TOKEN_PEPPER`。灰度阶段使用 `HYBRID`；切换 `ACCOUNT` 前必须先完成旧 APK、双账号和回退验证。当前实现通过本地测试和云函数构建，不代表公共环境已经部署。

C↔D1 客户端状态映射见 [account-session-d1-mapping.md](./account-session-d1-mapping.md)。
