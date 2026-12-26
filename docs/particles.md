# 基岩粒子

点亮一圈粒子需要两份数据。服务端的 `particles/` 定义 ID 和播放方式，客户端资源包中的 JSON 描述发射、运动和外观。支持的基岩数据字段见下表。部分字段可用下方列出的数值表达式。客户端不执行脚本。

![Forge 1.20.1 的环形发射器](./images/forge-particles.png)

## 直接使用

将示例另存为 `plugins/NeigeEngine/particles/particles.yml`。Mod 已包含这两个 JSON，使用原版贴图。在服务端执行 `neigeengine reload`，然后从 [按键或 GUI 动作](effects.md#预设与播放) 调用。

```yaml
# 在玩家前方循环显示火环。
fire-ring:
  # 火环的曲线和序列帧。
  particle: neigeengine:particles/embers.particle.json
  # 播放时的视线距离，单位为格。
  distance: 2.2
  # 最长显示十秒。
  duration-ticks: 200
# 雨滴由跟随实体的盒形区域发射。
rain:
  # 雨滴离开发射器后保留世界位置。
  particle: neigeengine:particles/drizzle.particle.json
  # 发射器距实体脚底的高度。
  offset-y: 2.1
  # 最长显示十五秒。
  duration-ticks: 300
```

| 双端动作 | 结果 |
| --- | --- |
| `play-effect: fire-ring` | 在当前视线前方生成火环，重新播放同 ID 会从头开始 |
| `play-effect-at: fire-ring 1 64 3` | 在指定世界位置播放 |
| `attach-effect: rain` | 挂到当前玩家，预设 ID 后可再加目标实体的 UUID |
| `stop-effect: rain` | 立即移除发射器及存活粒子 |

也可通过模型动画的 `particle_effects` 事件指定 `effect` 和 `locator`。资源文件放在 `plugins/NeigeEngine/resources/assets/neigeengine/particles/`，在预设引用 `neigeengine:particles/文件名.particle.json`。改资源后执行 `neigeengine resources reload`。动态选择预设、权限和计时逻辑仍写在 NeigeItems 或客户端 Action 中，可用本项目的 Nashorn。粒子资源不执行外来脚本。

## 支持的粒子数据

在 `particle_effect.components` 中使用带 `minecraft:` 前缀的原字段名。时间单位为秒，空间单位为格，转角单位为度。例子见 [火环](../client-mod/src/main/resources/assets/neigeengine/particles/embers.particle.json) 和 [雨滴](../client-mod/src/main/resources/assets/neigeengine/particles/drizzle.particle.json)。

| 功能 | 读取的字段和限制 |
| --- | --- |
| 发射 | `emitter_rate_instant.num_particles` 与 `emitter_rate_steady` 二选一。后者读取 `spawn_rate`、`max_particles`，每秒最多 512 个，首个粒子在一个发射间隔后出现 |
| 周期 | `emitter_lifetime_once.active_time` 或 `emitter_lifetime_looping` 的 `active_time` 和 `sleep_time`，各不超过 3600 秒。默认一次、激活 1 秒。周期至少 0.05 秒，每轮稳态发射数量向下取整且至少一个。休眠期间已有粒子继续运动 |
| 形状 | `emitter_shape_point`、`sphere`、`disc`、`box`，均使用 `emitter_shape_` 前缀。可设 `offset`、`direction`（向量、`inwards` 或 `outwards`）、`surface_only`。球和盘支持 `radius`，盘的 `plane_normal` 可为 x、y、z 或三维向量，盒形用 `half_dimensions`。半径与偏移、半尺寸的向量长度最多 128 |
| 空间 | `emitter_local_space.position` 决定是否跟随平移。`rotation` 决定是否跟随实体偏航或骨骼旋转。`velocity` 在已有前次采样时继承发射器速度。省略整个组件时，普通粒子沿用局部空间，碰撞粒子沿用世界空间。碰撞粒子只在发射时取初始方向，此后可跟随平移 |
| 运动 | `particle_initial_speed` 支持标量或速度向量。`particle_initial_spin` 支持 `rotation` 和 `rotation_rate`。`particle_motion_dynamic` 支持 `linear_acceleration` 和 `linear_drag_coefficient`。初速上限 80，加速度长度上限 160，阻力范围 0 到 100。`particle_lifetime_expression.max_lifetime` 在 0 到 120 秒之间且大于 0 |
| 碰撞 | [反弹](../client-mod/src/main/resources/assets/neigeengine/particles/bounce.particle.json) 与 [触地消失](../client-mod/src/main/resources/assets/neigeengine/particles/expire.particle.json) 使用 `particle_motion_collision`。只处理已加载方块的碰撞形状，不查询未知区块或实体碰撞。见[碰撞字段](effects.md#地形碰撞) |
| 外观 | `particle_appearance_billboard.size` 两个值是面片半宽和半高，分别限制在 0 到 16。朝向由 `facing_camera_mode` 指定，默认 `rotate_xyz`。`particle_appearance_tinting.color` 支持 0 到 1 的 RGBA 四通道、十六进制颜色和渐变。尺寸和各通道均可填数值、曲线名或受限表达式 |
| 贴图 | 默认读取 `description.basic_render_parameters.texture`，可用预设 `texture` 覆盖。省略命名空间时用 `neigeengine`，缺少 `.png` 后缀时自动补上。贴图整张使用，或在 billboard 的 `uv` 指定 `texture_width`、`texture_height` 与像素坐标 `uv`、`uv_size` |
| 序列帧 | `uv.flipbook` 指定 `base_UV`、`size_UV`、`step_UV` 两维像素向量、`max_frame` 帧数（1 到 256）、`frames_per_second`（大于 0，至多 120）和 `loop`。`stretch_to_lifetime` 为真时按粒子寿命完整播放一次。越界帧会拒绝加载 |

在 `particle_effect.curves` 中定义 `variable.名称`，名称用 1 到 64 个英文字母、数字或下划线。最多 16 条。`nodes` 使用绝对值不超过 1024 的数字，`linear` 需要 2 到 64 点，`catmull_rom` 需要 4 到 64 点且首尾两个控制点用于切线，`bezier` 需要 4 点。`input` 只接受 `variable.particle_age`、`variable.emitter_age` 或年龄除以相应 `variable.particle_lifetime`、`variable.emitter_lifetime` 的固定写法。`horizontal_range` 可指定正数或相应寿命，默认为 1。输入按区间归一化后夹在 0 到 1。任意算式、脚本事件、其他材质与朝向、手动发射、粒子间碰撞都不在此范围。

![NeoForge 26.3 的粒子实机效果](./images/particles.png)

## 性能和释放

每份 JSON 最多 128 KiB，1.7.0 起单张 PNG 最多 1 MiB，长边最多 2048 像素，面积最多 1,048,576 像素。每个客户端的动态粒子贴图最多 48 个标识、合计 2,097,152 像素。不同预设使用相同路径时只计一次。路径错误、文件丢失或超预算时使用原版 `glow` 整张贴图。缺失或解析失败的 JSON 无法创建实例，错误保存在 `neige-effects.error`。资源刷新会重新读取粒子，保留挂载与预设到期时间，从第一帧重新发射。包含解析失败粒子的活跃组会停止。

每个发射器保留最近 256 个粒子，开启碰撞后上限 64。局部空间普通粒子可直接按年龄推算位置。碰撞按每秒 20 步计算，在两步之间插值，每帧所有发射器合计最多 512 步，单粒子最多补四步，超出或穿过未加载区块时丢弃。距相机超过 128 格的发射器跳过绘制和碰撞。手动停止、实例到期、所属实体消失、隐形或断线时释放引用，最后一个引用结束时释放动态贴图。允许实体生成包最多迟到 20 刻。

## 数值表达式和轨迹

例如在 `components` 中加入下列轨迹，粒子相对发射器每秒转一圈。参数运动与动态运动、碰撞互斥。

```json
{
  "minecraft:particle_motion_parametric": {
    "relative_position": ["math.cos(360*v.particle_age)", 0, "math.sin(360*v.particle_age)"],
    "rotation": "90*v.particle_age"
  }
}
```

- `relative_position` 每轴限制在 ±128。可选 `direction` 是方向向量，`rotation` 使用角度。预设加 `locator-block-units: true` 时，定位器上的位移与速度按方块计算，保留模型倍率。默认沿用模型像素单位。
- 标量支持四则运算、括号、`math.sin`、`cos`、`abs`、`floor`、`min`、`max`、`pow`、`mod`、`clamp`、`lerp` 和 `random`，函数均带 `math.` 前缀。三角函数用度。可用 `v.particle_age`、`v.particle_lifetime`、`v.emitter_age` 和 `v.particle_random_1` 至 `v.particle_random_4`，也可将 `v.` 写成 `variable.`。
- 寿命、初速度、初始旋转、角速度、发射方向和加速度按粒子槽预计算。随机量随槽复用。尺寸、颜色、轨迹和 UV 原点按帧采样。每条表达式最多 512 个字符、96 个项、16 层嵌套。只接受列出的数值语法，不支持赋值、语句或任意函数。除零和最终非有限值返回零。
- 颜色可用 RGBA 数组、`#RRGGBB`、`#AARRGGBB` 或带 `interpolant` 和 `gradient` 的对象。最多 64 个渐变色标，按 0 到 1 排列。相同路径的活动纹理共享显存，重载后读取新资源。
- 朝向支持 `rotate_xyz`、`rotate_y`、`lookat_xyz`、`lookat_y` 和 `lookat_direction`。最后一种沿速度或自定义方向在相机平面的投影对齐贴图横轴。

## 验证入口

检查 `neige-effects.world.<预设>` 的 `vertices`、`particle-frame`、`particle-width`、`particle-color`、`emitter-cycle`、`particle-dx`、`collisions`、`motion-steps` 和 `particle-fallback`。坐标偏移及帧号取已绘制的第一个粒子。释放后 `particle-textures` 和 `particle-pixels` 同时归零。分别检查点源、球面、骨骼定位器与碰撞。

实际验证时分别观察火环顶点、发射周期、雨滴相对移动实体的位置、地形反弹和接触消失。资源撤回和离开世界后核对粒子数量和纹理占用是否归零。参见[实机画面](gallery.md)。
