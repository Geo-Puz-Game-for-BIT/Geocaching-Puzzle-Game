# B 审核整改与恢复字段映射

日期：2026-12-01。输入：《给B_路网与地图核心审核回执_2026-11-30》，审核基线 `e2da34a`。E 引用的《BCD账号与路网联合更新审核_2026-11-30.md》未在当前主目录找到，本轮依据已收到回执中明确列出的复现处理，不推断缺失报告内容。

## 已处理的 B 项

1. 增加 `MapAccountAdapter.kt`，采用 E 允许的最小适配路线，保留 B 内部严格失效代次。C/D 的身份代次从 0 开始可接收；同身份、同身份代次的可读→锁定→解锁也可接收，每次权限变化推进地图内部 epoch，使旧位置、相机、计时与恢复失效。适配器不是登录判断，不保存 token，不替代 D 会话源。
2. 增加 `MapSnapshotMapping.kt`，明确确认快照必须包含本人归属、数据来源、探索点、发现集合和版本。缺任一项返回 null，不以空集合填缺失。未知状态继续保留在 `MapProgressSession`，C 的完成地标独立输入。
3. 新增 4 项回归，连同原有测试共 43 项通过；覆盖 Demo 身份代次0、同代次锁定/解锁、旧恢复成功/失败、旧位置、旧计时、旧动效及旧完成结果拒收，另覆盖未知快照与真实空快照的区别。

未修改 E 已认可的路网、校界、候选参数和资源路线。无需重交旧几何方案。核心接入兼容问题已修复；宿主接线与联合验证尚未完成。

## 代次协议：两种含义，明确映射

| 字段 | 谁提供 | 推进条件 |
|---|---|---|
| `MapIdentityContext.identityGeneration` | D 的统一身份源，C 复用 | 登录、换号、退出等身份边界；允许初值0 |
| `MapAccountContext.generation` | 单个共用 `MapAccountAdapter` | 任一被接受的身份或地图可读权限变化，初次映射为1 |

同一地图宿主只创建一个 adapter，并把同一次映射结果分发给相机控制器和 `MapProgressSession`。不能两处各自实例化后假定代次一致；不能每次渲染重新创建 adapter。宿主串行消费 D 权威状态，adapter 返回 null 表示过期身份或同身份代次却换了 accountId，宿主丢弃并记录；真实换号应由 D 推进身份代次。重复的完整上下文原样返回，避免无故清空地图。

接线示例：

```kotlin
val adapter = MapAccountAdapter() // 宿主生命周期内唯一实例
// 在 D 的权威状态流中执行；不要从网络返回回调调用 adapter。
val mapped = adapter.accept(MapIdentityContext(userId, identityGeneration, canReadMap))
if (mapped != null) {
    mapState = controller.reduce(mapState, MapExperienceAction.Account(mapped), now)
    progress.useAccount(mapped)
    // 先取消旧账号恢复/定位/计时 Job；重订阅时捕获这次 mapped。
}
```

每个异步任务启动时捕获 mapped 和恢复 token；返回时携带原捕获值。**不能把迟到的旧回调用当前 adapter 重新映射再提交**，否则旧结果会伪装成新结果。同身份解锁也必须以新的映射重新订阅。旧底层 B 接口仍要求严格递增的是地图 epoch，因此外部身份代次不能绕过 adapter 直传。

环境/资源更新不属于身份变化，继续走原控制器动作。D 必须从单一串行权威源发布权限，不能将旧网络错误重新发布成新身份状态；B 不能从同一个身份代次里猜测一条迟到权限事件的新旧顺序。

## 快照字段来源

本轮核对本地 B 分支的 `MapViewModel`、`ExplorationProgressStore`、后端 `handlers/puzzles.ts`。这不证明 D 其他分支没有新增接口，D 应按实际整合版本确认能力。

| B 字段 | 本地已确认基础 | 本轮接入规则 |
|---|---|---|
| `exploredCenters` | MapViewModel 的会话内探索点；没有已确认的服务端恢复字段；旧 DataStore 不存这项 | 只读 D 已确认的服务端字段，或明确按 accountId 隔离且成功读回的本地快照；均不存在时为 null/未恢复。不能从 completed/拼图持有推导 |
| `discoveredLandmarkIds` | MapViewModel 的位置发现规则生成会话内集合；未确认跨重启恢复接口 | 同上，来源为已确认历史集合；缺失时为 null。新定位发现可作为本次会话增量，不能冒充全历史恢复。B 本轮不默认由完成集合拼成完整发现历史 |
| `snapshotId` | 本地基线无服务端地图快照版本 | D 若提供服务端版本直接使用；本地必须使用与账号快照一起持久化的 revision。不能把本次请求时间当历史快照版本。无版本保持未恢复 |
| `completedLandmarkIds` | `getPuzzleProgress` 有碎片 owned 与 landmarkId；旧 DataStore 为无账号 completed_landmark_ids | C 用确认接口与目录映射生成，并通过 `completion(mapped,status,ids)` 单独提供；B 不直接导入无账号旧演示缓存，也不覆盖 C 字段 |
| `temporarySight` | 当前可靠位置与原探索规则 | 实时计算，失联/锁定/换号移除；不当作历史恢复 |

`MapSnapshotMapping.confirmed(mapped, input)` 的 `source` 只接受 SERVER_CONFIRMED 或 ACCOUNT_LOCAL_CONFIRMED 标签；调用方必须先确认来源和字段完整性。标签本身不能证明服务器响应可信。返回快照后，仍通过带 request token 的 `progress.restored` 完成防迟到检查。

明确返回两个空集合且有本人归属与持久化版本，可表示真零；缺字段则不行。部分接口只给完成集合时，C 完成模块可 READY，B 探索仍未恢复，不阻止所有已可用内容展示。D 如本期不支持历史探索，明确回报“本期不支持”，保留未恢复提示即可，不扩展 P2 写入、outbox 或离线打卡。

## 验证与边界

`powershell -NoProfile -ExecutionPolicy Bypass -File tools/test-map-core.ps1`：43/43，实际 Kotlin/JUnit。新测试直接将同一 adapter 的输出传入 B 两个模块，不仅测试数据类相等。尚未运行实际 D/C 最新编译产物的三方联合测试；由 E 在集成基线复测，不能将本轮说成 BCD 全链路完成。

完整 APK、正式资源、现场步行仍待验收。本轮可独立完成的 B 最小整改已完成；B 后续保留接线问题修复责任，不能据此宣称以后所有问题都只属于其他成员。按角色拆分的回执位于本目录，尚未代发。
