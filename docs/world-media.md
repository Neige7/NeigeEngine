# 空间声音与世界贴图

在玩家视线前方放一个短暂发光的标记，同时播放一次提示音。首次安装已包含 [`chime`](../server-plugin/src/main/resources/sounds/example.yml) 和 [`marker`](../server-plugin/src/main/resources/sprites/example.yml)。它们和模型、镜头共用预设 ID。组件内的普通图片请用[贴图组件](gui-schema.md)，多帧文件和固定朝向面片见[世界动图](trails.md)。

## 把两种预设绑到一个键

新建 `keys/mark.yml`。先确认没有其他绑定使用同一个键。进入游戏后重载，关掉菜单，按住 V 可看到贴图，松开提前停止。没有服务端业务时使用本地动作即可。若由服务端决定谁能听见，将动作放在服务端，向相应的观察者播放。

```yaml
# 独立的示例按键。
preview-beacon:
  # 激活此绑定。
  enabled: true
  # 主键 V。
  key: key.keyboard.v
  # 两个预设在本地同时开始。
  actions:
    # 仅影响当前观察者。
    client:
      # 按下后显示贴图并播放紫水晶声音。
      press: ["play-effect: marker", "play-effect: chime"]
      # 松开时只清理本次用到的两个 ID。
      release: ["stop-effect: marker", "stop-effect: chime"]
```

![26.3 场景实测中的晶体和世界面片](./images/scene.png)

图中是组合场景，包含额外的模型。上面的按键仅触发贴图和声音。要让标记随一把武器移动，可以把它接到[模型定位器与动画时间点](effects.md)上。

## 声音

在 `sounds/` 中定义。`sound` 填已注册的**声音事件 ID**，例如 `minecraft:block.amethyst_block.chime`。游戏按玩家声音分类处理。自定义声音要能在当前资源包中按该 ID 找到，单独上传一份音频文件还不够。

| 参数 | 默认 | 用法 |
| --- | --- | --- |
| `volume` | 1 | 音量范围 0 到 4。先在 1 以内核对空间位置和声音分类 |
| `pitch` | 1 | 音高范围 0.5 到 2 |
| `loop` | false | 单次播放，开启后循环到停止或到期 |
| `duration-ticks` | 60 | 实例寿命 1 到 72000 刻。到期会中断仍在播放的声音，较短的单次音频不会自动补齐 |

声音跟随锚点更新，目标不存在时无法开始播放。示例 `chime` 的音量是 0.6，最长 36 刻。需要一个模型上的多个音效时，在模型动画的 `sound_effects` 用秒数安排事件，`effect` 引用声音预设 ID，`locator` 填骨骼上的定位器名。区分音效生命周期和[实时语音](voice.md)的设备授权。

## 世界贴图

在 `sprites/` 中定义。单张用 `texture`，多张用 `frames`，二选一。逐帧核对命名空间、路径、大小写和扩展名。内置 `marker` 在两张贴图间切换，每张保持 5 刻，20 刻每秒时一个循环约半秒。

| 参数 | 默认 | 用法 |
| --- | --- | --- |
| `frames` | 无 | 1 到 256 个有序贴图 ID，列表存在时按列表取图 |
| `frame-ticks` | 2 | 每帧停留 1 到 72000 刻 |
| `loop` | true | 关掉后停在最后一帧，直到实例结束 |
| `width`、`height` | 1 | 世界中的格数，客户端各限制在 0.001 到 64 之间 |
| `roll` | 0 | 绕面片中心旋转的角度，面片仍朝向镜头 |
| `distance`、`offset-x/y/z` | 3、0 | 初始视线距离和各轴世界偏移。示例用 `offset-y: 0.95` 抬高标记 |

## 看不到或听不到

先单独播放一个预设，检查重载是否成功、预设是否下发，再检查声音事件和**每一张**贴图是否可用。同 ID 重播会重计时间。换世界或停止时旧实例应撤销。空音频输出只能确认播放和停止流程。
