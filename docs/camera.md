# 镜头聚焦与关键帧

在客户端或服务端 Action 列表中使用 `camera`。每个观察者有一个正在播放的镜头和一份临时草稿。聚焦和回放只改变游戏绘制的镜头，玩家坐标、朝向、交互判定和选项保持原样。主动停止或到期后，下一帧由原版重新计算视角。

## 聚焦世界坐标或移动实体

在 `plugins/NeigeEngine/cameras/camera.yml` 新增预设，ID 在所有场景预设中唯一。

```yaml
# 地标和生物共用这套镜头设置。
look-at:
  # 最长播放十秒。
  duration-ticks: 200
  # 开头和结尾各用四刻过渡。
  fade-ticks: 4
  # 进入稳定阶段后完整朝向目标，0.5 表示只转过一半夹角。
  focus-strength: 1
  # 在实体眼睛或指定世界坐标的高度上再偏移，单位为方块。
  focus-offset-y: 0
```

在 `plugins/NeigeEngine/keys/camera.yml` 添加按键。把示例坐标改成本服地点，确认按键组合未被其他配置占用，再执行 `neigeengine reload`。

```yaml
# 按住 G 看向地标。
view-landmark:
  # 主键可换成未占用的键。
  key: key.keyboard.g
  # 设置镜头动作。
  actions:
    # 本地触发，不等待往返网络。
    client:
      # 使用世界坐标。
      press: "camera: focus look-at 10.5 72 -31.5"
      # 松开时只停止此预设。
      release: "stop-effect: look-at"
```

服务端可通过 `NeigeEnginePlugin#getEffects()` 取得管理器，在观察者所属线程调用。按键的服务端 Nashorn 动作也提供 `effects`。例如 `effects.camera(player, "focus look-at " + targetUuid)` 使用已知目标 UUID。客户端每帧查找当前世界内的目标，按插值后的眼睛位置跟随。目标不在本机追踪范围时拒绝启动，播放期间目标死亡或卸载则结束。调用返回 true 只表示服务端接受并发送了指令。

聚焦可叠加在[已有路径](effects.md#路径相机)上。先算路径位置与碰撞回缩，再从实际镜头位置向目标偏转。偏航走短弧，目标在正上方或正下方时保留当前偏航，重合时保留当前方向。视场和翻滚沿用预设。`focus-strength` 范围 0 到 1，`focus-offset-y` 范围 -128 到 128。聚焦不会移动镜头绕过遮挡物，墙后的目标仍被遮挡。

## 录一段两秒运镜

下面两组按键也放在 `keys/camera.yml`。第一组按下时记下当前位置，在移动或转动视角后松开，第二个点固定为第 40 刻。第二组将末帧翻滚改为 12 度并回放。用于制作内容时，可将这些动作放在 `actions.server` 下，按原有 `condition` 控制可使用的玩家。

```yaml
# 按下和松开分别录制一帧。
record-shot:
  # 使用 P 键。
  key: key.keyboard.p
  # 配置录制。
  actions:
    # 草稿留在当前客户端。
    client:
      # 开始新草稿并记下第 0 刻的实际镜头。
      press: "camera: record"
      # 记下末帧并结束录制。
      release: ["camera: mark 40", "camera: finish"]
# 预览刚才录制的路径。
play-shot:
  # 使用 O 键。
  key: key.keyboard.o
  # 配置编辑和回放。
  actions:
    # 使用同一份客户端草稿。
    client:
      # 改完翻滚后立即回放。
      press: ["camera: edit 40 roll 12", "camera: play"]
```

| 双端 Action | 行为 |
| --- | --- |
| `camera: focus look-at <UUID>` | 聚焦活动实体的眼睛，沿用指定的 camera 预设 |
| `camera: focus look-at <x> <y> <z>` | 聚焦绝对世界坐标 |
| `camera: record` | 替换原草稿，自动记录第 0 刻，回放中须先停止 |
| `camera: mark` 或 `camera: mark 40` | 使用从开始录制到现在的客户端刻数，或显式指定刻数。允许插入未占用的时间 |
| `camera: finish` | 结束录制并保留所有点 |
| `camera: edit 40 yaw 90` | 修改指定刻的字段。可选 x、y、z、yaw、pitch、roll、fov-scale 或 tick |
| `camera: edit 40 tick 60` | 将第 40 刻的点移到第 60 刻，若有点占用则原样保留 |
| `camera: remove 60` | 删除第 60 刻的点 |
| `camera: play` | 按关键帧时间线性插值，偏航和翻滚走短弧，最后一刻保留末帧 |
| `camera: stop` | 立即结束镜头及录制，保留草稿，可以再次回放 |
| `camera: clear` | 停止镜头并清空草稿 |

草稿最多 512 点，时间为 0 至 71999 的整数刻。结束录制后才能回放，至少要有两个点。录制或回放时不能编辑和删除。删除起点后，在新的首帧之前保持该帧。坐标绝对值上限为 30000000。角度按度填写，pitch 取 -90 到 90，yaw 和 roll 取 -3600 到 3600。录制时将实际视场除以玩家设置的视场，限制在 0.1 到 2，再写入 fov-scale。回放按当前游戏视场乘此系数，疾跑等动态视场仍会生效。

切换世界、切服、断线或服务端重新下发配置会清空内存中的草稿。需保留时先执行本地命令 `/neigeengine camera export intro_1`，下次用 `/neigeengine camera load intro_1` [重新载入](camera-drafts.md)。草稿不会回传服务器。固定剧情可用现有 `space: world` 和 `path` 预设。控制消息沿用当前会话版本校验，仅向协商了 CAMERA 能力的客户端发送。

## 路径计时与命中反馈 {#camera-timing}

默认 `timing: ticks` 按 [path 节点](effects.md)的 `tick` 播放。1.7.0 起，`timing: distance` 按各段长度和两端的相对速度分配总时长。相邻坐标必须不同，节点省略 `tick`，可设 `speed` 为 0.15 至 6，默认 1。两种模式都可在节点用 `fov-offset` 叠加角度，范围为 -175 至 175 度。

```yaml
# cameras/travel.yml 中的一段运镜。
travel:
  # 播放四秒。
  duration-ticks: 80
  # 按距离分配时间。
  timing: distance
  # 路径节点。
  path:
    # 起点的横向偏移。
    - x: 0
      # 起步慢一些。
      speed: 0.5
    # 终点的横向偏移。
    - x: 4
      # 收窄视场。
      fov-offset: -10
```

在 `effect-extensions/` 可定义 `type: camera-impact`，以 `match-clip` 指定本地玩家的动作，`window-ms` 为 50 至 5000，`duration-ms` 为 16 至 1000，`pitch` 和 `roll` 分别限制在正负 8 度。每次动作只接受一次窗口内反馈。另用 `type: animation-hold` 挂载到非玩家目标，使姿态短暂停留 1 至 200 毫秒。

1.9.0 起，两个客户端均可定格原版生物与替换模型。原版生物在释放后用 250 毫秒平滑恢复到当前姿态。定格只影响显示，实体移动、AI 和游戏刻照常运行。

## 联调

读取测试客户端 `neige-effects.camera-editor`。检查 `recording`、`points`、`last-tick`、`playing` 和 `elapsed`。回放期间 `neige-effects.camera` 为 `@recording`。聚焦时 `focus` 为 entity 或 world，`focus-samples` 在渲染回调中递增，`target-x`、`target-y`、`target-z` 为本帧目标位置。用游戏相机位置、偏航和俯仰独立核对实际朝向。停止后核对原版视角及角色位置。

`last-result` 为 ok 时动作已在客户端执行，rejected 表示当前状态、目标或预设不允许，invalid 表示参数无效，target-lost 表示目标丢失，finished 表示镜头自然结束。客户端动作失败会停止当前动作链，服务端动作无法同步得知客户端结果。
