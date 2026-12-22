# 场景与渲染

从[预设与播放](../../../../docs/effects.md)选目录。查 `server-plugin:config.ConfigFolder#loadPresets`、`server-plugin:effect.EffectManager#prepareReload`、`server-plugin:effect.EffectManager#sync`、`client-mod:client.effect.ClientEffects#receive` 和 `client-mod:client.effect.ClientEffects#control`。内置类型从目录推断，ID 全局唯一。世界坐标、跟随 UUID 和定位器的语义不同，先读 `common:common.network.EffectAnchor#parse`。改一处公共渲染逻辑时，先检查两个平台的同路径覆盖。

## 选择子系统

两端的 [Blockbench 自由模型](../../../../docs/effects.md#blockbench) 由 `client-mod:client.effect.world.BedrockModel` 按 `geometry` 的 `.bbmodel` 后缀分派。先核对 `meta.model_format=free` 和 4.x/5.x 版本，再查 `client-mod:client.effect.world.blockbench.BlockbenchProject` 的层级、`client-mod:client.effect.world.blockbench.Geometry` 的网格与 UV、`client-mod:client.effect.world.blockbench.TextureSheet` 的贴图资源、`client-mod:client.effect.world.blockbench.Animations` 的 UUID 与关键帧。4.x 的动画位移 X、旋转 X/Y 需换向，5.x 的组定义与层级分离。禁止执行工程脚本或读取作者电脑路径。

对照 [1.2 动画与材质](../../../../docs/effects.md#model-animation) 和同目录的 `aurora.bbmodel`。四元数采样查 `client-mod:client.effect.AnimationClip`，全局旋转、分层与定位器查 `client-mod:client.effect.world.ModelTransforms`。检查静态绑定及每顶点最高四权重归一化时读 `client-mod:client.effect.world.blockbench.Skin`。用静态原姿态、不同父旋转、跨 180°、重复顶点和无权重顶点作对照。

模型关键帧的 MoLang 白名单以 `client-mod:client.effect.Molang` 为准，核对播放实例的实体快照和变量作用域。自由模型和基岩动画分别构造一个损坏通道与一个正常动作，核对日志的资源路径、动作、骨骼和字段，保留几何和预算校验。动画贴图的时长与循环查 `client-mod:client.effect.world.blockbench.TextureTimeline`，插值和 MER 绿通道查 `client-mod:client.effect.world.BlockbenchAtlas`。用空场像素、三种贴图颜色、实际发光顶点和重载前后图集数核实双端渲染。完整 PBR 仅有[可行性研究](../../../../docs/effects.md#pbr-study)。

用同一时刻的多次绘制和局部定位器取样复查变量持久性，跨帧验证 128 个名称的总量限制。可选发光遮罩另测保留 PNG 头但截断像素数据的情况。解码失败时看 `client-mod:client.effect.world.blockbench.TextureSheet#skipMask`，确认基础层仍绘制、坏遮罩未显示、告警指向对应材质。

样本见 `client-mod/src/main/resources/assets/neigeengine/models/prism.bbmodel`。使用内嵌 PNG 时省略 `texture`，外部 `animations` 覆盖同名动作。追踪 `client-mod:client.effect.world.BlockbenchAtlas` 和 `client-mod:client.effect.world.WorldEffects#resolve`，用多实体、隐藏组、物品图标、方块、切服、坏资源和连续换包验证。核对 `model-format`、实际像素和动画进度，移除缓存与在播实例后检查 `blockbench-atlases`、`blockbench-pixels` 归还。

排查基岩模型加载时，先在客户端日志查 `Bedrock geometry` 和资源路径。两版共用 `client-mod:client.effect.world.BedrockModelLimits#read` 和 `client-mod:client.effect.world.BedrockModelLimits#validate`。默认每个模型 256 根骨骼、所有骨骼合计 2048 个立方体。按需设置客户端 JVM 的 `-Dneigeengine.bedrock.maxBones`（1–1024）和 `-Dneigeengine.bedrock.maxCubes`（1–8192），重启验证。单项无效只回退该项。重名、零立方体、循环或深度超过 64 层、定位器超过 512 个需修正资源。检查时用边界值和多一项的样本核对实际绘制及拒绝原因。

- [相机](../../../../docs/camera.md)与[镜头草稿](../../../../docs/camera-drafts.md)。查 `cameras/`、`common:common.network.CameraCommand`、`client-mod:client.effect.camera.CameraDirector#command`、`client-mod:client.effect.camera.CameraPath` 和 `client-mod:client.effect.camera.CameraTrack`。位置、朝向、视场和时间分别验证。导出与载入查 `client-mod:client.effect.camera.CameraDraftFiles#export`、`client-mod:client.effect.camera.CameraDraftFiles#load`、`client-mod:client.effect.camera.CameraDirector#confirm`。覆盖测试不要碰玩家正式草稿。
- [骨骼和动作](../../../../docs/living-models.md)。`models/` 只定义模型预设。查 `client-mod:client.effect.world.BedrockModel`、`client-mod:client.effect.AnimationClip`、`client-mod:client.effect.world.ModelPose#at` 和 `client-mod:client.effect.world.AnimationLayer`。检查动作名、坐标系、骨骼父链、混合过渡、定位器、手持物与乘客。状态选择看 `client-mod:client.effect.world.ActorStates`，局部层看 `client-mod:client.effect.world.LivingModel#setLayer`。乘客看 `client-mod:client.effect.world.LivingModel#seat`。
- [粒子](../../../../docs/particles.md)。查 `particles/`、`client-mod:client.effect.particle.BedrockParticles#read`、`client-mod:client.effect.particle.ParticleEmitter`、`client-mod:client.effect.particle.ParticleAppearance`、`client-mod:client.effect.particle.ParticleCollision` 和 `client-mod:client.effect.particle.ParticleTexture`。按解析器核实实际支持的基岩数值子集，别承诺任意 MoLang。内置文件从 `client-mod/src/main/resources/assets/neigeengine/` 读取。对照粒子发射、纹理、碰撞和撤销。
- [声音和面片](../../../../docs/world-media.md)。查 `sounds/`、`sprites/`、`client-mod:client.effect.world.SceneSound#follow`、`client-1201:client.effect.world.SceneSound#follow` 和 `client-mod:client.effect.world.WorldSprite`。声音事件与贴图 ID 分开核对。定位器子效果从 `client-mod:client.effect.world.WorldEffects#attach` 检查。
- [轨迹、震波和世界动图](../../../../docs/trails.md)。`trails/`、`shockwaves/`、`gifs/` 分开。查 `client-mod:client.effect.world.WorldMotion`、`client-mod:client.effect.world.TrailPath#sampleLocator`、`client-mod:client.effect.world.BlockWave`、`client-mod:client.effect.world.WorldGif` 和 `common:common.network.GifFacing`。核对瞬移断带、已加载地形、固定与朝相机两类方向、世界切换。
- [环境](../../../../docs/environment.md)、[屏幕效果](../../../../docs/screenfx.md)与[天空和后处理](../../../../docs/sky-render.md)。`environments/` 和 `screen-effects/` 的资格判断查 `server-plugin:effect.catalog.EnvironmentAccess`。协议看 `common:common.network.EnvironmentPreset` 和 `common:common.network.ScreenShader`。对照 `client-mod:client.effect.screen` 与 `client-1201:client.effect.screen` 中 ClientEnvironment、ClientSkybox、ScreenEffects、ScreenPost 和 WorldShader。检查时间、天气、雾、纹理有效性、色缓冲格式和上限。用原始帧、绘制中、停止后的像素和调用记录核对。

## 扩展与释放

- [自定义世界特效](../../../../docs/extension-guide.md)。第三方预设使用 `effect-extensions/`。入口 `client-mod:client.NeigeEngineMod#registerEffectType`、`client-mod:client.effect.EffectAsset`。派发与注销看 `client-mod:client.effect.world.EffectFactories#isCurrent`、`client-mod:client.effect.world.EffectAssets#retire` 和 `client-mod:client.effect.world.EffectAssets#afterFrame`。区分缓存、在播和已提交帧。旧句柄不能注销同名新注册，释放回调不能替代 GPU 同步。
- [渲染实测](../../../../docs/render-load.md)。对比 `client-mod:client.effect.SceneHooks` 与 `client-1201:client.effect.SceneHooks`、两个端的 Vertices 和快照类型。既看实际顶点和位置，也看停止后的原版恢复、资源换包、两名观察者、F1 和换世界。多个实体共用资源时验证身份与释放，避免在帧循环重读文件。
