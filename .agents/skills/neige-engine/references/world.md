# 地图、路线、区域、时钟、语音与接入

## 地图和导航

- [地形与标记](../../../../docs/map.md)。从 `maps/` 的世界、条件和文件顺序入手。查 `server-plugin:effect.map.MapPolicy#allows`、`client-mod:client.map.MapHud#sample`、`client-mod:client.map.SurfaceGrid`、`client-mod:client.map.SurfaceHistory` 和 `client-mod:client.map.MapArchive`。区分已加载地形、历史颜色与允许跨会话保存的缓存，检查世界、玩家、服务器和版本隔离。缩小地图不能增加采样预算。
- [图片校准](../../../../docs/image-map.md)。查 `common:common.network.MapImage`、`server-plugin:effect.EffectManager#align`、`client-mod:client.map.MapAlignmentScreen#mouseDragged`、`server-plugin:effect.EffectManager#alignReply` 和 `server-plugin:effect.map.MapImageFile#save`。先校准北向和每像素格数，再用两个地标验证偏移。权限、世界、草稿过期、原文件变化必须分别验证。取消不写，保存只改对应数字。
- [步行导航](../../../../docs/navigation.md)。查 `navigations/`、`server-plugin:effect.navigation.NavigationCatalog`、`server-plugin:effect.navigation.NavigationPackets`、`common:common.network.NavigationCommand`、`common:common.network.NavigationStyle`。客户端查 `client-mod:client.effect.navigation.Navigation#updatePath`、`client-mod:client.effect.navigation.NavigationRoute#find`、`client-mod:client.effect.navigation.NavigationRoute#standable`、`client-mod:client.effect.navigation.NavigationArrow` 和 `client-mod:client.effect.navigation.NavigationLine`。区分方向指引和真正可行走的路线。测试未发送区块、危险地面、偏离、停止、F1、不同视角和移动目标。算法成本与实机帧间隔分开量，不以方向条出现证明路径正确。

寻路回归查 `client-mod:client.effect.navigation.NavigationRoute#expand`、`client-mod:client.effect.navigation.NavigationRoute#path`、`client-mod:client.effect.navigation.NavigationRoute#simpler` 与 `client-mod:client.effect.navigation.Navigation#inspect`。在相同地形上对照最短步数、节点数、地形读取和转弯，确认重复落脚点不挤占 384 个节点的预算。回溯只可复用已核实的同高相邻格，不能为了少转弯而增加爬升。最近区块只在一次更新内复用，另测区块撤回与恢复。对照两种客户端的实际亮线与箭头，等长路线允许经过不同格子。

远距离导航查 `client-mod:client.effect.navigation.NavigationCorridor#corridor`、`client-mod:client.effect.navigation.NavigationCorridor#plan` 与 `client-mod:client.effect.navigation.NavigationRoute#endpoint`。用 `navigate-style: guide ~1024 ~ ~ 1` 核对 16 格采样的区域搜索与逐格细查。两版均限制每轮 48 个区域、384 个细查节点。对照 `regions`、`visits`、`path` 和 `drawn-path`。撤回和恢复前方区块时，`partial` 只绘制已核实路段，指令次数和真实目标保持不变。另验宽墙改道、未加载边界续接、走过 160 格分界和真正到达。纯终点箭头不启用分段。

## 多人规则

- [区域和定时器](../../../../docs/regions.md)。`regions/`、`schedulers/` 分开。看 `server-plugin:region.RegionShape#parse`、`server-plugin:region.RegionIndex`、`server-plugin:region.RegionManager#current`。对照五类形状、边界点、重叠优先级和同一玩家的进入离开顺序。时间计算看 `server-plugin:schedule.Schedule#next`，调度和订阅看 `server-plugin:schedule.ScheduleManager#subscribe` 和 `server-plugin:schedule.ScheduleManager#tick`。进出事件的原因与世界名由 `server-plugin:event.RegionEvent` 定义。事件从 `server-plugin:event.RegionEnterEvent`、`server-plugin:event.RegionLeaveEvent`、`server-plugin:event.RegionTaskEvent`、`server-plugin:event.ScheduleRefreshEvent` 追到触发点。
- [频道](../../../../docs/voice.md)和[动态授权](../../../../docs/dynamic-access.md)。核对 `config.yml` 中语音总开关与 `voice-groups/` 各组条件。查 `server-plugin:effect.voice.VoiceChannel#reachable`、`server-plugin:effect.voice.VoiceChannel#mix`、`common:common.network.VoicePacket`、`client-mod:client.effect.voice.LocalVoice` 和两端 VoiceConsent。附近语音和自选组的可达范围不同。用静止时撤权、世界切换、静音和离组检查旧授权。自动测试仅使用模拟设备和合成音频，不代玩家授权。
- [插件接入](../../../../docs/integrations.md)。查 `server-plugin:effect.IntegrationManager#registerNpc`、`server-plugin:effect.IntegrationManager#registerSkill`、`server-plugin:effect.IntegrationManager#close` 和 `server-plugin:effect.OptionalHooks`。分别验证依赖不存在、注册和注销、非法目标、权限拒绝、回调返回失败和抛错。独立提供者测试不能证明某版 Citizens 或 MythicMobs 原插件可运行。
