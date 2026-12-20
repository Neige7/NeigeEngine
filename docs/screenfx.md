# 屏幕叠色、暗角、模糊和转场

在 `plugins/NeigeEngine/screen-effects/` 下新建 `screen.yml`，执行 `/neigeengine reload`。客户端和服务端 Action 都能用 `play-effect: danger` 触发下例。每次触发选择其中一端即可。服务端只向声明了 `SCREEN_EFFECTS` 能力的客户端发送屏幕效果。

```yaml
# 在原版 HUD 之前绘制红色受伤提示，中央较亮，边角较暗。
danger:
  # 总时长，包含进场和退场，共两秒。
  duration-ticks: 40
  # 淡入淡出。
  transition: fade
  # 用四个游戏刻淡入。
  fade-in-ticks: 4
  # 用八个游戏刻淡出。
  fade-out-ticks: 8
  # 半透明红色。
  tint: "#70ED1B22"
  # 半透明黑色暗角。
  vignette: "#88000000"
  # 使用玩家设置中的原版背景模糊。
  blur: true
# 从中间向上下展开的幕布。
curtain:
  # 整体持续一秒。
  duration-ticks: 20
  # 从中间展开再收拢。
  transition: curtain
  # 展开时间。
  fade-in-ticks: 8
  # 收拢时间。
  fade-out-ticks: 8
  # 资源包内的 PNG，拉伸到屏幕大小。
  texture: minecraft:textures/block/white_concrete.png
```

使用 [内置后处理](sky-render.md#后处理) 可对实际世界画面应用灰度、复古色、反色、冰霜、像素化或波纹。用 `condition` 指定[玩家条件](server-configuration.md#玩家条件)。例如 `"perm('story.memory')"`。可读取 `effectId`。

## 时间和图层

- 同一个客户端同时显示一个屏幕效果。再次播放会替换当前效果，`stop-effect: danger` 只停止匹配名称的效果，`stop-effect: *` 也会清理其他场景特效和镜头。
- 总时长默认 40 刻，限制为 1 至 1200 刻。进场默认 4 刻，最长占一半时间。退场默认 8 刻，最长占剩余时间。进场或退场写 0 表示即时切换。
- `fade` 平滑改变透明度，`wipe` 从左向右擦入，`curtain` 从中央向上下展开。退场反向播放。转场依次绘制叠色、图片和暗角。颜色支持带引号的 `#AARRGGBB`、`#RRGGBB` 或 ARGB 整数，省略时透明。
- 原版模糊作用于整个背景，强度取决于玩家设置，不随遮罩范围或透明度渐变。菜单打开、加载中、玩家禁用模糊或着色器不可用时跳过模糊。引擎不会修改画质设置，原版 HUD 仍可辨认。

## 资源与验收

PNG 从客户端已装载的资源包中读取，最大 4 MiB，宽高各不超过 2048 像素。暗角由客户端生成一张 64 × 64 纹理。缺图、解码失败或尺寸超限时保留可用图层，缺少叠色和图片时再补一层浅暗色。刷新资源包会重建图层并延续原来的时间。超时、停止、替换、服务端配置重载和断线都释放专用纹理。

临时加载独立预设与按键，检查红色暗角、蓝色缺图回退、白色幕布和停止后的画面。对照 `neige-effects.screen` 核验 `id`、`active`、`progress`、`frames`、`vignette-frames`、`texture-frames`、`blur-frames`。资源刷新后 `refreshes` 增加，停止后 `mask-ready` 和 `texture-ready` 均为假。`fallback` 与 `blur-fallback` 分别说明图层和模糊的降级原因。

## 着色器边界

屏幕特效使用 Minecraft 的背景模糊，不加载任意第三方着色器程序。自定义天空和内置后处理见[六面天空和屏幕后处理](sky-render.md)。
