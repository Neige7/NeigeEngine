# 扩展开发

附属作者从[服务端 API 与事件](server-api.md)开始。下文区分附属接口和修改引擎源码的步骤。先核对[双端源码与构建入口](source-guide.md)。

## 第三方 API 审查

按下表列出的**具体入口**做兼容检查。稳定范围优先保护已有文档和事件签名。实验入口允许继续调整，变更时记录替代方案。引擎内部公开的 Java 可见性不等于对调用方承诺的稳定性。已按旧签名发布的附属继续纳入迁移核对。

| 领域 | 接口及分级 | 线程、所有权和维护缺口 |
| --- | --- | --- |
| 连接 | [ClientLinkEvent](lifecycle.md) 的 player、stage、link 访问器，`getEffects().link(player)`，ClientLink 原四分量、ready 和 supports 列为稳定范围 | 玩家所属线程。通知不可取消。过期结果按连接对象身份丢弃。引擎未启用、玩家离开时注意空值。新增能力保留旧构造及四分量解构 |
| 槽位 | [SlotChangeEvent、SlotChangedEvent](storage.md) 的事件监听、取消和物品读写为稳定范围 | 前者可取消或调整，后者只通知结果。真实写入受玩家数据锁与生命周期约束。不要缓存存储内部对象 |
| NPC 与技能 | [注册 NPC 和技能提供者](integrations.md#自定义接入)的注册、调用和注销为稳定范围 | 附属拥有注册，返回 Runnable 可幂等注销。禁用时引擎回收。成功仅表示接受请求 |
| 时钟与区域 | `getSchedulers().subscribe`、getNextRefreshTime、getLastRefreshTime 为实验入口 | 同 ID 订阅跨重载持续，附属禁用时主动执行注销句柄。全局回调涉及玩家时转所属线程，未知时钟分别返回 Long.MAX_VALUE 和 0。区域支持按 ID 或坐标查询、进入与离开通知和单次任务取消 |
| 自定义方块 | [身份 API](custom-blocks-api.md) 的 definitionId、instanceId、unregister 为实验入口 | 只在已加载区块所属线程调用。按本次放置的 UUID 注销身份，保留真实方块，自动模型与变速登记随下次同步撤回。手工展示由调用方管理。授权由调用方负责。测试用的 miningStep 不属于附属 API |
| 表单和投影 | `GuiManager` 的 open、close、setVariable、setSessionVariable、openOverlay、setOverlayVariable、closeOverlay 为实验入口 | 只更新原窗口或投影时用 [setSessionVariable](gui-sync.md#附属插件回写原界面)，异步返回服务端是否写入。按玩家写入仍指向调用时的窗口。open 返回 void，未承诺客户端绘制成功 |
| 场景 | `EffectManager` 的 play、playAt、attach、stop、animate、camera、model、navigate、block、blockAnimation 为实验入口 | 在观察者所属线程调用 [blockAnimation](item-models.md)，传入整数坐标和动作名，传 null 恢复预设。布尔结果只表示是否接受发送。缺动作完成回调 |
| 客户端扩展 | [自定义世界特效](#客户端自定义世界特效)的 `NeigeEngineMod.registerEffectType`、EffectAsset.Factory、动作与 Node 注册为实验入口 | 特效工厂的双参数入口永久注册，三参数入口提供注销句柄和资源释放回调。GUI 组件、物品与实体字段目前依赖引擎工厂和编译器源码 |
| 内部实现 | 测试 HTTP、诊断 JSON、网络包、资源缓存、会话 Map、存储锁和本项目内嵌的匹配类 | 附属不应直接改内部字段。 |

连接状态的构造签名为 `ClientLink(String status, String clientVersion, int resourceVersion, int capabilities)`，各分量保留同名访问器。四分量结构和构造由 `ClientLinkTest` 检查。附属可以读取 `ready()` 和 `supports(...)` 判断可用能力。

`EffectManager.extraCapabilities(player)` 与 `supportsExtra(player, mask)`，作为实验查询入口。扩展位独立编号，不能传给 `ClientLink.supports`。按[协议说明](client-protocol.md)先区分基础与扩展能力，再在玩家所属线程执行操作。能力只说明客户端能展示什么，不能替代服务端条件。

### 独立验收顺序

1. 用第三方项目声明 Paper API、已发行引擎 JAR、NeigeItems 和 MySQLSaferModified 的 `compileOnly` 依赖。消费者只打包自己的类和描述文件。先确认示例能编译，再记录 API、消费者和运行时引擎各自的版本与 SHA-256。
2. 在旧版运行一次同版冒烟，再原样加载冻结的消费者到新服。分别验证 Folia 和 Paper 的 READY、所属线程、槽位修改与取消、注销、切服和重连，核对插件实际加载版本。编译新示例与运行旧二进制分开出结果。
3. 对照冻结的接口和候选包，用兼容检查脚本复查方法描述符、静态与实例修饰符、调用方编译和运行结果。必要变更先提供替代接口，标注废弃期并写入[迁移指导](upgrades.md)。客户端消费者与服务端消费者分开验证。

[带样式的导航调用](navigation.md#旧客户端和附属插件)和普通 `navigate` 重载均为实验入口。编译调用示例时核对玩家、目的地、可选样式参数和 `boolean` 返回值。

附属只打包自己的类和资源。

### 客户端自定义世界特效

以下示例在玩家视线前方显示一个面向相机的青色方片。先建一个独立的 26.3 NeoForge 客户端 Mod，使用 JDK 25，把已发行的 NeigeEngine 客户端 JAR 加到 `compileOnly`。在 `neoforge.mods.toml` 中将 `neigeengine` 声明为客户端必需依赖，加载顺序为 `AFTER`。只打包自己的类和资源。另在 Forge 1.20.1 开发时必须切换为 Java 17 目标、Forge 映射、`mods.toml` 和对应的客户端依赖。不要把下面的 NeoForge 渲染签名直接编译到 Forge。

将以下入口放入自己的包，Mod ID 与描述文件都使用 `quadexample`。工厂接收服务端公开预设，按只读数据处理。这里用原版贴图，材质随资源包更新。

```java
package example.quad;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.resources.Identifier;
import net.neoforged.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionfc;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.EffectAsset;

@Mod("quadexample")
public final class QuadExample {
    public QuadExample() {
        NeigeEngineMod.registerEffectType("quadexample-marker",
            preset -> new Marker(Identifier.parse(preset.getString("texture", ""))));
    }

    private record Marker(Identifier texture) implements EffectAsset {
        @Override
        public int draw(Matrix4f pose, VertexConsumer out, float time, AnimationClip clip, Quaternionfc camera) {
            pose.rotate(camera);
            EffectAsset.vertex(pose, out, -.5f, -.5f, 0, 0, 1, -1, 0, 0, 1);
            EffectAsset.vertex(pose, out,  .5f, -.5f, 0, 1, 1, -1, 0, 0, 1);
            EffectAsset.vertex(pose, out,  .5f,  .5f, 0, 1, 0, -1, 0, 0, 1);
            EffectAsset.vertex(pose, out, -.5f,  .5f, 0, 0, 0, -1, 0, 0, 1);
            return 4;
        }
    }
}
```

将两个 Mod 放入客户端的 `mods/`，重启客户端。服务端在 `plugins/NeigeEngine/effect-extensions/quad.yml` 中添加预设，执行 `/neigeengine reload`。扩展类型必须显式填写 `type`，预设 ID 与其他场景目录共享。

```yaml
# 播放时使用的预设 ID。
cyan-marker:
  # 与客户端注册的类型名完全相同。
  type: quadexample-marker
  # 由 Marker 工厂读取的贴图标识。
  texture: minecraft:textures/block/cyan_concrete.png
  # 从当前视点沿视线向前放置三格。
  distance: 3
  # 持续一百个客户端刻。
  duration-ticks: 100
```

握手就绪后，在观察者 `viewer` 所属线程调用 `engine.getEffects().play(viewer, "cyan-marker")`。在开阔处保持视角，确认方片出现，再用 `engine.getEffects().stop(viewer, "cyan-marker")` 提前停止。服务端返回 `true` 表示已接受发送请求，无法证明客户端装有该扩展。自定义字段也会下发，请勿放入私密数据。

- 初始化时注册一次。类型名按原文区分大小写。空白名、重名和内置名会抛出 `IllegalArgumentException`，原工厂保持不变。内置名包括 `model`、`particle`、`sprite`、`camera`、`sound`、`trail`、`shockwave`、`gif`、`screen`、`environment`。注册名必须与预设的 `type` 一致。
- 引擎按预设 ID 缓存加载结果。停止再播可复用同一资源。资源刷新或会话重置会清空缓存，工厂注册仍保留。上述双参数入口返回 `void`，没有释放通知，适合只引用游戏管理的资源。
- `draw` 按实际写入的顶点数返回。只用传入的矩阵、时间、可空动画、相机朝向和已加载资源，避免访问实时世界或读文件。可在独立测试扩展中记录实际绘制次数并核对画面。

#### 注销工厂和释放资源

需要卸载扩展或自行管理资源时，使用三参数入口。用下面的字段、构造器和方法替换上例的构造器，保留 `Marker`。在自己的功能停用逻辑里调用 `disableMarker()`。示例只记录释放的贴图标识，原版贴图仍由游戏管理。

```java
private final Runnable unregister;

public QuadExample() {
    unregister = NeigeEngineMod.registerEffectType("quadexample-marker",
        preset -> new Marker(Identifier.parse(preset.getString("texture", ""))),
        asset -> System.getLogger("quadexample").log(System.Logger.Level.INFO,
            "已释放方片 {0}", ((Marker) asset).texture()));
}

public void disableMarker() {
    unregister.run();
}
```

- 可在任意线程注册或注销。注销后同名可立即重新注册，重复执行旧句柄不会影响新工厂。正在进行的加载和绘制可能尚未结束。引擎在客户端安全时机移除旧播放和缓存，调用方不要等待回调或提前销毁资源。
- 同一注册的多个预设可共享同一个仍在使用的对象。引擎按对象身份跟踪，最后一次 CPU 使用结束后才在客户端线程通知释放一次。重载、换包、切服、注销和正常退出都可能引发释放。禁止跨注册共享对象，包括同名重新注册和两种入口混用。已经释放的对象不能再次返回。加载抛错前取得的资源由工厂自行清理。
- 回调可以注册和注销，避免阻塞客户端线程。回调抛出的运行时异常会记录警告，不会重试或阻断其他通知。回调不保证 GPU 已完成绘制。由扩展自行管理的 GPU 资源仍需遵循对应图形接口的同步要求。强制结束进程时无法保证通知。

### Forge 1.20.1 的同一方片

为 1.20.1 建立独立的客户端附属，沿用上面的 `quadexample`、`cyan-marker` 与服务端配置。将下面的类放在该附属中。两段入口分别供不同游戏版本使用，同一实例只装一个。Forge 的坐标资源类型为 `ResourceLocation`，注解来自 `net.minecraftforge.fml`，注册仍从 `NeigeEngineMod` 进入。

- 以 Java 17 官方映射开发时，先在引擎仓库执行 `gradlew.bat :client-1201:build`，编译依赖使用 `client-1201/build/dev/` 的 `-dev.jar`。在 `META-INF/mods.toml` 中声明 `neigeengine` 为客户端必需依赖，`ordering` 为 `AFTER`。
- 附属用自己的 Forge 构建流程执行重映射。实际游戏安装 `client-1201/build/libs/` 的发行包与附属发行包。不要打入引擎类或把开发包放到玩家的 `mods/`。
- `disableMarker()` 是附属主动停用该功能时调用的方法，Forge 不会按这个名字自动调用。方片只借用游戏贴图，回调记录释放，不负责销毁原版资源。

```java
package example.quad;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionfc;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.EffectAsset;

@Mod("quadexample")
public final class QuadExample {
    private final Runnable unregister;

    public QuadExample() {
        unregister = NeigeEngineMod.registerEffectType("quadexample-marker", preset -> {
            var texture = ResourceLocation.tryParse(preset.getString("texture", ""));
            if (texture == null) throw new java.io.IOException("无效的 texture");
            return new Marker(texture);
        }, asset -> System.getLogger("quadexample").log(
            System.Logger.Level.INFO, "释放方片 {0}", ((Marker) asset).texture()));
    }

    public void disableMarker() {
        unregister.run();
    }

    private record Marker(ResourceLocation texture) implements EffectAsset {
        @Override
        public int draw(Matrix4f pose, VertexConsumer out, float time, AnimationClip clip, Quaternionfc camera) {
            var matrix = new Matrix4f(pose).rotate(camera);
            EffectAsset.vertex(matrix, out, -.5f, -.5f, 0, 0, 1, -1, 0, 0, 1);
            EffectAsset.vertex(matrix, out,  .5f, -.5f, 0, 1, 1, -1, 0, 0, 1);
            EffectAsset.vertex(matrix, out,  .5f,  .5f, 0, 1, 0, -1, 0, 0, 1);
            EffectAsset.vertex(matrix, out, -.5f,  .5f, 0, 0, 0, -1, 0, 0, 1);
            return 4;
        }
    }
}
```

可用同一个 `cyan-marker` 做两版对照。检查开始、停止、再次播放和停用工厂后的实际画面。附属端观察工厂加载次数和释放次数，停止一次播放不等于立即卸载缓存。

下文从引擎维护者角度说明内部实现。

## 1. 工程结构

```text
OpenSourceNeigeEngine/
├── common/
│   └── src/main/java/pers/neige/engine/common/
│       ├── gui/                 # GUI/组件/Overlay 数据模型和默认值
│       ├── nbt/                 # 无 Minecraft 依赖的二进制 NBT-like 编解码
│       └── network/             # GuiPacket envelope
├── server-plugin/
│   └── src/main/java/pers/neige/engine/
│       ├── NeigeEnginePlugin.java
│       ├── data/GuiDefinition.java
│       ├── gui/GuiComponent.java
│       ├── manager/GuiActionManager.java
│       ├── manager/GuiManager.java
│       └── user/GuiSession.java / GuiOverlaySession.java
├── client-mod/
│   └── src/main/java/pers/neige/engine/client/
│       ├── NeigeEngineMod.java
│       ├── gui/GuiScreen.java
│       └── network/GuiPayload.java / GuiActionPayload.java
└── docs/
```

GUI 类可以保留 `Gui` 名称，因为它们是功能模块内部实现。新增功能应使用自己的子包，例如：

```text
pers.neige.engine.chat
pers.neige.engine.entity
pers.neige.engine.client.overlay
```

## 2. 新增服务端动作

在 `GuiActionManager` 或未来拆出的模块动作管理器中注册：

```java
addConsumer("my-action", true, (context, content) -> {
    Player player = context.getPlayer();
    if (player != null) {
        plugin.recordEvent("my-action:" + content);
    }
});
```

注册动作时要明确 async-safe 标记：

- `true`：处理器可以在异步上下文执行。
- `false`：处理器不能在异步上下文执行，由 NeigeItems 动作系统安排到需要的线程。

不要在处理器内部自己包一层全局调度器来代替这个标记。动作必须返回可串行组合的结果；无返回值场景使用 `addConsumer`。

## 3. 新增 GUI 组件

当前组件的数据流是“服务端 YAML → `GuiDefinition`/`GuiComponent` → common `GuiComponentData` → 默认值裁剪后的 NBT → 客户端 `GuiComponentFactory` → 具体 `GuiComponent` 实现 → 绘制/输入”。
客户端组件定义位于 `client-mod/src/main/java/pers/neige/engine/client/gui/component`：

- `GuiComponent`：所有组件共享的 ID、父级、Evaluator 和客户端动作定义；
- `GuiComponentContext`：组件访问布局、变量、媒体和绘制服务的边界；
- `GuiComponentFactory`：按 `type` 创建具体实现；
- `gui.component.impl`：`LabelComponent`、`ButtonComponent`、`ScrollComponent`、`GifComponent`、`VideoComponent` 等独立实现。

新增组件至少需要同步修改：

1. `GuiDefinition`：读取 YAML 字段并保存在组件定义中；
2. `GuiComponent#toData()`：把字段和客户端动作列表转换为 common 数据模型；默认字段由 `GuiComponentData` 自动裁剪；
3. `GuiComponentFactory` 和 `gui.component.impl`：添加具体组件类，并仅通过 `GuiComponentContext` 使用屏幕服务；
4. `GuiScreen`：仅在确有新的布局、输入或协议行为时扩展编排逻辑；
5. `GuiScreen#sendAction()`：如有服务端输入行为，定义动作名和值并写入 NBT；
6. `client.action.ActionManager`：如有纯客户端行为，增加安全 API 或客户端内置动作；
7. `GuiManager#handleClientAction()`：服务端校验并查找服务端动作；
8. GUI YAML 示例和文档；
9. Paper 与 Folia 的集成测试，并在 NeoForge 客户端验证本地状态。

### 第三方组件与回退

目前没有面向附属的组件注册 API。复用外观和动作时，可以直接使用[公共模板 neige-choice](../server-plugin/src/main/resources/component-templates/example.yml)与[滚动列表实例](../server-plugin/src/main/resources/gui/layout-test.yml)。模板在服务端展开成内置 `button`，无需安装额外客户端 Mod。用 `/neigeengine open layout-test` 打开示例。

客户端先显示“晴空”和“海岸”，悬停第二项后高亮，点击得到本地事件 `sea`。未滚动时第三行的 `night` 不可点击，滚入视口后可点击。可以在两种 GUI 缩放下分别检查。

扩展绘制时最小边界如下。以下检查适用于修改引擎源码。

1. 布局仍由 `GuiScreen` 计算。扩展只接收已求值的边界、屏幕变换和祖先裁剪交集，不能绕过父级视口。
2. `GuiComponentFactory` 目前按内置类型构造。若引入可注销绘制器，应按注册实例识别所有者，拒绝覆盖内置名。未注册、旧端或卸载时继续绘制模板里的普通按钮。
3. 命中、焦点、键盘和动作分发仍归引擎。只给新增的外观复用原按钮的输入路径。涉及物品和业务状态时按原会话与服务端预设动作核验，不开放任意消息或输入法控制。

不要向旧端下发携带动作的未知类型。`UnknownComponent` 虽然不绘制内容，继承的 `isInteractive()` 仍可能因动作而参与命中，形成看不见的点击区域。需要可靠回退时，直接发送可见的内置组件。

### HUD 与世界 GUI

客户端组件也可以承载 Overlay 会话。服务端通过 `hud-open` 或 `world-open` 下发同样的 common GUI 数据和 Overlay NBT：

- `hud-open`：固定在客户端 GUI 坐标绘制，适合常驻 HUD；
- `world-open`：通过 `overlay.entity-id` 绑定客户端实体，或通过 `world-x/world-y/world-z` 使用世界坐标，投影到屏幕后绘制；
- `overlay.offset-x/y/z`：调整世界绑定组件相对于目标的位置；
- `overlay.duration-ticks`：大于 0 时由客户端自动过期，服务端也应在业务结束时发送 `overlay-close`；
- `overlay-update`：只更新 Overlay 的服务端变量，不重启客户端或重建其他 Overlay；
- `overlay-close`：按 Overlay ID 关闭单个实例。

因此怪物血条可以使用 `world-open` + 实体 ID，伤害提示可以使用短生命周期的 `world-open` + 世界坐标或实体偏移。Overlay 使用和普通 GUI 相同的 `GuiComponentFactory`、Evaluator、Node、Nashorn Action 与媒体组件；不同之处仅在于它没有 Screen 输入焦点，并由 `OverlayManager` 管理生命周期。

不要只在客户端添加一个可以触发业务的组件。任何会改变服务器状态的行为都必须经过服务端会话和动作校验。

## 本地界面、媒体与方块扩展 {#client-surfaces}

1.7.0 起，客户端附属可以在初始化时注册绘制逻辑。保留各次注册返回的 `AutoCloseable`，在附属退出时关闭。窗口实例的 `close` 另负责释放该次打开持有的资源。

| 入口 | 用法 |
| --- | --- |
| `GuiSurface.register(id, factory)` | 按 GUI ID 建立界面。绘制和命中共用 `PixelGrid`、`PixelClip` 与 `PixelScroll` 的坐标。可组合 `SurfaceActor`、`SurfaceMask`、`SurfaceCaptions` 和 `AlphaTrack`。 |
| `HudSurface.register(id, factory)` | 按 HUD ID 为每次打开创建实例。 |
| `ContainerSurface.register(factory)` | 先检查原版容器类型，无法处理时返回 `null`。`GuiScreen.surfaceItem` 提供展示物品。实际背包交互仍经原版容器和服务端校验。 |
| `ChatSurface.register(surface)` | 两端均可注册一个聊天界面，按需接管消息、输入绘制和点击位置映射。 |
| `NeigeEngineMod.activateBoundButton(id)` | 从本地点击回调在客户端主线程按已同步的绑定 ID 触发一次按下和松开。 |

用 `screen.surfaceGif(id, true)` 流式读取动画。GIF 按逻辑画布合成各帧位置和处置方式。`screen.surfaceVideo(id)` 使用视频时间戳播放，`surfaceMediaFrame(id)` 查询帧号。本地附属可用 `MediaManager.registerVideoDecoder(resource, decoder)` 给指定资源注册解码器。在输出首帧前返回 `false` 可交回内置解码器。播放时检查停止信号。要按视频时间限制移动，用 `CameraMovement` 传入成对的起点和持续毫秒数，打开时用单调纳秒时间调用 `start`，跳过时调用 `close`。

两端均可用 `SkullModels.replace(namespace, entries)` 更新指定命名空间的头颅模型。落地玩家头颅的档案属性 `neige_model` 指向已注册 ID。移除时提交空映射，恢复原版外观和选区。1.20.1 从 1.9.0 起提供这两个接口，附属请使用对应平台的资源标识和绘制类型编译。

## 4. 新增客户端能力

客户端能力应通过明确的 `CustomPacketPayload`、已有 envelope 或 `client-actions` 安全 API 扩展，而不是通过屏幕坐标、聊天文本或 Computer Use 作为唯一接口。客户端动作不得获得 Bukkit、Player 或服务端命令对象。

建议顺序：

1. 定义服务端状态和权限边界；
2. 定义协议字段；
3. 实现客户端状态接收；
4. 实现客户端动作回传；
5. 增加结构化测试入口；
6. 在 Paper 和 Folia 各跑一遍集成测试。

## 5. 新增非 GUI 模块

以后增加实体、HUD、聊天、快捷键或自动测试能力时：

- 顶层仍使用 `NeigeEngine` 和 `neigeengine` 命名空间。
- 模块自己的消息类型使用清晰的 kind 或子协议，例如 `entity-*`、`overlay-*`。
- 模块之间不要互相直接访问私有会话 Map；通过明确的服务接口传递状态。
- 模块需要服务端数据时，仍遵守 NeigeItems 动作和 Paper/Folia 调度规则。
- 模块需要客户端测试时，在测试 Mod 中增加结构化状态字段，不依赖截图作为唯一断言。

## 6. 构建和验收

代码变更后至少执行：

```bat
gradlew.bat buildBoth --no-daemon
```

修改协议、GUI 或线程时，按[双版本验收](testing-and-troubleshooting.md)复查 26.3 和 1.20.1 的实际行为。不要只在 Paper 上验证后宣称 Folia 兼容。
