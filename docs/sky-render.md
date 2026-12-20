# 六面天空和屏幕后处理

六面天空替换远景，后处理修改已绘制的世界颜色。若只需叠色、暗角或转场，使用[屏幕特效](screenfx.md)。先在没有第三方着色器的客户端验证。

![26.3 的冰霜世界滤镜](./images/sky-frost.png)

## 可直接试用的配置

将 `compass-sky` 保存到 `plugins/NeigeEngine/environments/sky.yml`，将 `memory` 保存到 `plugins/NeigeEngine/screen-effects/memory.yml`，然后执行 `neigeengine reload`。这份示例用原版混凝土贴图标记六个方向。要显示自己的天空，将六张图放到 `plugins/NeigeEngine/resources/assets/neigeengine/sky/`，把下列贴图路径替换为 `neigeengine:sky/文件名.png` 并执行 `neigeengine resources reload`。

```yaml
# 在 environments/sky.yml 中按方向设置天空颜色。
compass-sky:
  # 隐藏云层便于核对方向。
  hide-clouds: true
  # 六个方向须同时填写。
  skybox:
    # 东面，X 正方向。
    east: minecraft:textures/block/yellow_concrete.png
    # 西面，X 负方向。
    west: minecraft:textures/block/magenta_concrete.png
    # 顶部，Y 正方向。
    up: minecraft:textures/block/red_concrete.png
    # 底部，Y 负方向。
    down: minecraft:textures/block/cyan_concrete.png
    # 南面，Z 正方向。
    south: minecraft:textures/block/lime_concrete.png
    # 北面，Z 负方向。
    north: minecraft:textures/block/blue_concrete.png
  # 20 秒后恢复。
  duration-ticks: 400
```

```yaml
# 在 screen-effects/memory.yml 中定义可与天空同时播放的灰度画面。
memory:
  # 使用内置灰度程序。
  shader: grayscale
  # 原色与处理后颜色的混合比例。
  intensity: 0.85
  # 平滑淡入淡出。
  transition: fade
  # 半秒淡入。
  fade-in-ticks: 10
  # 一秒淡出。
  fade-out-ticks: 20
  # 总共 5 秒。
  duration-ticks: 100
```

在[按键或 GUI 动作](effects.md#预设与播放)中执行 `play-effect: compass-sky`、`play-effect: memory`。提前结束时用 `stop-effect: memory`、`stop-effect: compass-sky`，或一次 `stop-effect: *`。服务端和客户端均支持。每位玩家同时拥有一份环境和一份屏幕效果，同类型新预设会替换旧预设。

## 服务端校验和兼容

两类预设均可使用 `condition` 指定[玩家条件](server-configuration.md#玩家条件)，省略则不额外检查。服务端过滤不允许的预设、移除脚本与旧权限名并在每次发起播放时复核。条件调整后用 `neigeengine reload` 更新本地可用预设。客户端视觉效果不用于业务授权。

六面天空需要 `ENVIRONMENT` 与 `SKY_RENDER` 能力，着色需要 `SCREEN_EFFECTS` 与 `SKY_RENDER`，后者的新增能力位为 32768。旧客户端仍可接收不含新字段的原有环境与屏幕预设。非法路径、不完整的方向、未知程序或强度越界会阻止目录更新，保留上次成功加载的配置。

## 天空

六张图须为相同大小的正方形 PNG，每张不超过 4 MiB，边长不超过 1024 像素。按 RGBA8 计算，六面合计最多 24 MiB。四个侧面按站在中心向外看时的左右方向排图，顶部图片的上缘朝北，底部上缘朝南。使用 RGB 颜色，忽略图片透明度。云层和天气仍由[现有环境字段](environment.md)决定。

天空在主世界的天空绘制阶段随镜头方向采样，地形、实体和界面随后正常绘制。缺图、大小不一致、解码错误或着色不可用时丢弃整组六面资源并保留原版天空，其他已配置的环境效果继续有效。非主世界天空、水下、岩浆和细雪中保留原版表现。

## 后处理

`shader` 从下表选择，程序代码由客户端内置。`intensity` 范围大于 0 且不超过 1，默认 1。`fade` 改变混合比例，`wipe` 和 `curtain` 控制处理区域。可叠加[原有的叠色、暗角和模糊](screenfx.md)。

| 名称 | 画面效果 |
| --- | --- |
| `grayscale` | 按亮度转换为灰度 |
| `sepia` | 按亮度映射成复古暖色 |
| `invert` | RGB 反色 |
| `frost` | 邻域柔化和边缘冰蓝着色 |
| `pixelate` | 以 9 像素为一格取样 |
| `ripple` | 以屏幕中央为圆心的动态波纹 |

程序复制一次世界颜色缓冲，随后在 HUD 前执行一次全屏绘制，不写深度。只处理 RGBA8 目标，临时贴图最多 4096 × 2160 个像素，约 34 MiB。超出预算或程序不可用时跳过后处理，保留原有屏幕图层。替换、停止、到期、切服和退出会释放专用贴图。资源刷新会重建贴图并保留原来的到期时间。内置程序不接受自定义 GLSL、任意资源程序或外部脚本。未覆盖第三方渲染器。

## 复测

![26.3 像素化处理后的标靶](./images/sky-pixelate.png)

![Forge 1.20.1 波纹处理中的标靶](./images/forge-ripple.png)

分别对照原始画面、启用、停止和重播。相同机位观察标靶的边缘，像素化会合并相邻色块，波纹会随时间移动，单独一次绘制计数无法证明画面变化。还要检查自有贴图、缺图、资源刷新和清单撤回。分别对环境和屏幕效果确认停止后恢复，切服时旧缓冲不再使用。
