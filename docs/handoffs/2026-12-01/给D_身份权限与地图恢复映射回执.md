# 给 D：身份权限与地图恢复映射回执

日期：2026-12-01。回应 E 给 B 审核中的两项接入问题。B 已交 `MapAccountAdapter.kt` 和 `MapSnapshotMapping.kt`，43项核心测试通过。具体修改、字段矩阵及接线示例见同目录《B_审核整改与恢复字段映射.md》，固定版本见《提交信息.md》。

## 代次的最小接入决定

外部继续按身份边界推进 identityGeneration，允许0；同身份锁定不必仅为 B 改成新登录身份。宿主一个共用 adapter 将其映射为地图内部 generation：任一被接受的权限变化均推进内部代次。相机和 progress 使用同一结果。

请 D/统一宿主串行发布 accountId、identityGeneration、canReadMap；这是真源，不由 B/C 页面各维护副本。真实换号需推进身份代次；低代次/同代次改用户被 adapter 拒收。锁定/解锁必须来自权威状态流，不能由迟到网络回调重新发布旧权限。异步任务捕获当时 mapped 值与 request token，返回时不重映射。

请确认接入维护人和代码位置。此确认是联调分工，不新增文档冻结或审批门槛。

## 恢复字段的待确认能力

| 字段 | D 需要明确 | 若当前不提供 |
|---|---|---|
| exploredCenters | 实际接口/本地来源、账号归属、恢复成功含义 | 保持 null/未恢复，不取 completed 推导 |
| discoveredLandmarkIds | 实际历史发现集合；新定位发现只是本次增量 | 保持 null，不拿完成集合冒充完整历史 |
| snapshotId | 服务端版本，或账号隔离本地快照的持久化 revision | 保持未恢复，不用请求时间伪造版本 |
| completedLandmarkIds | C 从完成接口与目录关联取得 | C 自己提供模块状态，B不覆盖 |

本地 B 基线的 puzzle progress 给出了 owned 碎片与 landmarkId，不包含前三项地图历史字段；旧 ExplorationProgressStore 只存全局完成集合。D 若新版本已有不同能力，请给实际字段映射，不能把本地基线说明当作对 D 最新服务的结论。

本轮不要求补 P2 探索写入/outbox。若 P1 仅支持完成进度，明确回复能力范围即可，地图历史保持未知、其他已就绪功能继续用。存在本人已确认且版本完整的本地快照时，可经 `ACCOUNT_LOCAL_CONFIRMED` 映射；没有时不默认创建真零。

## 需要回复

统一会话入口与提交 SHA、Demo 身份的稳定 accountId、身份边界推进规则、权限事件发布顺序、上述字段的实际来源/缺失范围、完成目录的确认映射。E 负责对实际 B/C/D 产物联合复测，B 保留接口修复支持。
