# 场景与渲染

从[预设与播放](../../../../docs/effects.md)选目录。查 `server-plugin:config.ConfigFolder#loadPresets`、`server-plugin:effect.EffectManager#prepareReload`、`server-plugin:effect.EffectManager#sync`、`client-mod:client.effect.ClientEffects#receive` 和 `client-mod:client.effect.ClientEffects#control`。内置类型从目录推断，ID 全局唯一。世界坐标、跟随 UUID 和定位器的语义不同，先读 `common:common.network.EffectAnchor#parse`。改一处公共渲染逻辑时，先检查两个平台的同路径覆盖。

## 选择子系统

1.10.0 的[玩家模型](../../../../docs/living-models.md)查 `client-mod:client.effect.world.PlayerMotion#advance`、`client-mod:client.effect.world.PlayerControllers#advance` 和 `client-mod:client.effect.world.PlayerDynamics#tick`。明文工程与左右手校准查 `client-mod:client.effect.world.YsmPlayerPack#load`、`client-mod:client.effect.world.YsmBowPose#prepare`。第一人称分别查 `client-mod:client.effect.world.FirstPersonRenderer#register` 和 `client-1201:client.effect.world.FirstPersonRenderer#register`，实测空手与双手地图。

[武器阶段](../../../../docs/weapon-animations.md)查 `server-plugin:effect.weapon.WeaponAnimationCatalog#load`、`server-plugin:effect.EffectManager#confirmWeaponShot` 和 `client-mod:client.effect.world.LivingModel#weaponAction`。先核对观察者扩展位 64 与 128，再测换手、取消和投射物 UUID。飞行状态由附属在观察者所属线程调用 `server-plugin:api.EnginePlayer#setModelFlight`。

1.9.0 双端[模型泛光](../../../../docs/effects.md#model-bloom)查 `client-mod:client.effect.screen.BloomSettings#read`、`client-mod:client.effect.world.BedrockModel#drawWorld` 和 `client-mod:client.effect.screen.EntityGlow#captureModel`。核对独立遮罩尺寸、发光层回退、动态 UV 和全局停止。普通辉光与模型泛光共用 `client-mod:client.effect.screen.GlowBatch` 和 `client-mod:client.effect.screen.GlowSources`。分别检查 `client-mod:client.effect.screen.GlowRenderer` 与 `client-1201:client.effect.screen.GlowRenderer` 的深度、手持投影和资源释放。用 `engine-model-animation` 对比开关截图和采集数，独占运行 `--performance-scene bloom` 对比同一批实体的帧间隔与刻耗时。两端均用 `engine-appearance` 复核手持辉光。

手持隐藏和可见模型按同一视角的配置顺序匹配，先查左右手专用视角，再查共用视角。用 `engine-model-rules` 验证后置隐藏规则不会覆盖已命中的模型。

独立实例查[单次播放](../../../../docs/effects.md#scene-placement)、`common:common.network.ScenePlacement`、`server-plugin:effect.EffectManager#playScene`、`server-plugin:effect.EffectManager#stopScene` 和 `client-mod:client.effect.world.SceneBinding`。按预设、目标或实例区分键。用 `engine-motion` 验证单独停止和位移，用 1.6.0 原 Mod 核对旧端未接收新指令。

镜头查 `client-mod:client.effect.camera.CameraPath`、`client-mod:client.effect.camera.CameraImpact` 和 `client-mod:client.effect.camera.CameraMovement`。检查距离计时与逐刻计时互斥、动作匹配和关闭释放。生物替换查 `client-mod:client.effect.world.PendingEntityModels`、`client-mod:client.effect.world.ActorGait`、`client-mod:client.effect.world.ClipLibrary#playback`，核对变速后采样时间连续增长。左右手查 `client-mod:client.effect.world.ItemModels` 与 `client-mod:client.effect.world.ViewData`。双端头颅模型和辉光看 `client-mod:client.effect.block.SkullModels#replace`、`client-mod:client.effect.screen.EntityGlow`。用 `engine-entity` 复核旋转选区、注销回退和原版动作定格恢复，查 `client-1201:client.effect.world.HeldPose`、`client-1201:client.mixin.LivingRendererMixin` 和 `client-mod:client.effect.world.PoseHold`。用 `engine-model-animation` 检查实绘和辉光，注意[平台差异](../../../../docs/compatibility-1201.md#extensions-170)。

基岩动作的[分段关键帧](../../../../docs/effects.md#bedrock-keyframes)查 `client-mod:client.effect.AnimationClip#track` 和 `client-mod:client.effect.AnimationClip#visible`。逐个验证到点前的 `pre`、到点的 `post`、出段插值和仅出现在入帧的查询。隐藏骨骼及子树时定位器仍要更新。对照 `client-mod:client.effect.world.BedrockEventLimits#accepts`、`client-mod:client.effect.world.WorldEffects#attach` 与 `client-mod:client.effect.world.ParticleAnchor#capture`，检查同一刻两次触发的独立位置、跟随、父实例销毁和声音共享额度。动画事件总数超过解析上限时容错加载应保留骨骼、跳过整组事件。

粒子表达式和轨迹查 `client-mod:client.effect.particle.ParticleMath`、`client-mod:client.effect.particle.ParticlePath#sample`、`client-mod:client.effect.particle.ParticleGradient` 与 `client-mod:client.effect.particle.ParticleFacing`。通过 `client-mod:client.effect.particle.BedrockParticles#locator` 对照模型单位和 `locator-block-units`。两版分别核对单粒寿命、渐变与朝向。对同路径的两个预设，检查换包、单停和全停后 `client-mod:client.effect.particle.ParticleTexture` 的引用及像素计数。

两端的 [Blockbench 自由模型](../../../../docs/effects.md#blockbench) 由 `client-mod:client.effect.world.BedrockModel` 按 `geometry` 的 `.bbmodel` 后缀分派。先核对 `meta.model_format=free` 和 4.x/5.x 版本，再查 `client-mod:client.effect.world.blockbench.BlockbenchProject` 的层级、`client-mod:client.effect.world.blockbench.Geometry` 的网格与 UV、`client-mod:client.effect.world.blockbench.TextureSheet` 的贴图资源、`client-mod:client.effect.world.blockbench.Animations` 的 UUID 与关键帧。4.x 的动画位移 X、旋转 X/Y 需换向，5.x 的组定义与层级分离。禁止执行工程脚本或读取作者电脑路径。

对照 [1.2 动画与材质](../../../../docs/effects.md#model-animation) 和同目录的 `aurora.bbmodel`。四元数采样查 `client-mod:client.effect.AnimationClip`，全局旋转、分层与定位器查 `client-mod:client.effect.world.ModelTransforms`。检查静态绑定及每顶点最高四权重归一化时读 `client-mod:client.effect.world.blockbench.Skin`。用静态原姿态、不同父旋转、跨 180°、重复顶点和无权重顶点作对照。

核对[模型表达式](../../../../docs/effects.md#model-molang)时，从 `client-mod:client.effect.Molang` 的编译、变量、预算和条件短路入手。缓动函数查 `client-mod:client.effect.MolangEasing`，初始化、数组、属性和动画前脚本查 `client-mod:client.effect.ModelExpressions`。查询名录 `client-mod:client.effect.MolangQueries` 只负责名称识别。确认实际取值要读 `client-mod:client.effect.world.MolangSnapshot#capture`、`client-mod:client.effect.world.BedrockModel#bindGeometry` 和 `client-mod:client.effect.world.WorldEffects`。无对应值时测试 `??`，同时用已定义的零作反例。不要把 Java 端没有的数据写成完整基岩行为包支持。

模型补值查 `client-mod:client.effect.Molang#input`。用 `v.query.timer_flag_2`、缺少的乘客数据和真实的 false 检查边界。测试 `client-mod:client.effect.world.BedrockModel#captureBone` 时对照上一次基础层、同一帧发光和阴影，确认子骨骼先请求父骨骼也能在下一帧读取。方块和高度图查询只使用下一轮已加载区块的快照。检查两个客户端的 `q.heightmap`、相对标签、帧时间和实际上下位移。扩展查询时同步核对手册缺失列表与 `client-1201/shared-client.gradle`。

自由模型和基岩动画分别构造一个损坏通道与一个正常动作，核对日志的资源路径、动作、骨骼和字段，保留几何和预算校验。动画帧序查 `client-mod:client.effect.world.blockbench.TextureTimeline`，插值和 MER 发光层查 `client-mod:client.effect.world.BlockbenchAtlas`。用空场像素、三种贴图颜色、实际发光顶点和重载前后图集数核实双端渲染。

[LabPBR](../../../../docs/effects.md#pbr-study) 转换查 `client-mod:client.effect.world.blockbench.LabPbr`，可选纹理注册和交付查 `client-mod:client.effect.world.PbrTexture`。只向 Iris 或 Oculus 注册本项目的图集类，装载器拥有接收的纹理。确认 26.3 通过 `getTexture()` 建立跟踪，1.20.1 在共享代码适配时交换 ARGB 与 ABGR。先关光影检查基础色与独立发光，再用相同几何和底色对照 MER 与完整打包通道。比较切回原材质前后的截图，核对交付计数、释放、阴影通道和实际帧率限制。不要承诺光影包未提供的反射或视差效果。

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
