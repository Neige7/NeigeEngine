# 实机图鉴

这些画面来自安装了引擎的游戏客户端，窗口大小为 854 × 480。截图中的方块、位置、按键及示例物品由隔离测试服准备。看图时以图下注明的效果为准，自己的服务器可以替换全部示例素材。

想亲手做出一个界面，可以先从[按钮点击前后的两张实机图](first-menu.md#确认两端都收到了点击)开始。该例只需一个 YAML 文件。

## 余晖王庭 · 羽翼工坊 {#wing-atelier}

**<a href="pathname:///downloads/NeigeEngine-Sunfall-Atelier.zip" download>下载羽翼工坊示例包</a>**　适用于 NeigeEngine 1.6.0，含中英文菜单、两份 Blockbench 自由模型、贴图和 RGB 遮罩。可以单独安装，不会替换快捷栏。下方展示用的城门、角色装备和第三方光影不在包内。

![NeoForge 26.3 选择月潮，玩家穿着原有盔甲，身后出现青色羽翼与金色日轮](./images/sunfall-atelier-zh.png)

1. 在独立测试服备份 `plugins/NeigeEngine/`，检查文件名和 ID。分别合并压缩包中的 `gui/`、`models/`、`item-models/`、`resources/`，保留原文件。确认两端版本一致，客户端允许[加载服务器资源](resources.md)。
2. 执行 `/neigeengine reload` 并重连。资源就绪后，使用有权限的角色执行 `/neigeengine open sun-atelier-zh`。英文界面改为 `sun-atelier-en`。
3. 任选一行试穿。左侧显示玩家本人，关窗后切到第三人称看动作。再次打开，点「摘下日轮」只撤回头部装饰，点「全部卸下」清除这两件时装。停用时只移出这次添加的文件，重载并重连。

工坊调用客户端动作，只有本人看见。装备属性不变，也不会获得飞行能力。要让其他玩家看见，由服务端为各观察者[指定目标和时装](item-models.md#costume-layers)。

### 从一枚宝石到一对羽翼

![同一角色改选夜鸢，羽面变为紫色，羽缘变粉，日轮宝石变青](./images/sunfall-violet-zh.png)

右侧九枚宝石共用一张灰度图 `cabochon.png`。在 `gui/sun-atelier-zh.yml` 中，按组件 ID 设置 [`sections.ui-texture` 的 `tint`](gui-schema.md#ui-stage)。每行从左到右依次预告羽面、镶边和嵌饰的颜色。改配色时同步修改对应按钮的动作。以「月潮」为例，以下两条放在 `components.tide.actions.client.click` 中。

```yaml
# 用同一张 PNG 遮罩的红、绿、蓝通道分别染色。
- "costume: chest:wings@1 sun-wings @r=23E6E1 @g=DDF5FF @b=FFE059"
# 通过模型分组名称给日轮外圈和宝石分别乘色。
- "costume: head:halo@2 sun-halo rim=FFDF70 jewel=45FFEF"
```

![Forge 1.20.1 选择流火后只摘下日轮，红色羽翼与原盔甲仍在](./images/sunfall-unhalo-zh.png)

**Forge 1.20.1**　上图只执行了 `costume: head:halo@2 restore`。羽翼的 `chest:wings@1` 仍然有效。查看 `item-models/sun-atelier.yml` 可找到 64 × 64 的 `plume-mask.png`，它匹配模型第 0 张贴图的单帧尺寸。

### 看翼尖怎样弯曲 {#wing-skinning}

![NeoForge 26.3 关闭光影，流火羽翼向两侧展开](./images/sunfall-flight.png)

![同一机位下翼尖抬起，靠近胸甲的翼根仍贴在角色背后](./images/sunfall-lift.png)

**NeoForge 26.3，关闭光影。** 这是同一轮 `flight` 的两个姿态。打开 `resources/assets/neigeengine/models/sunfall/pinion.bbmodel`，每侧有 12 片羽毛。翼根、翼尖各有一根关节，中段顶点同时受两根关节影响。三秒循环中，关节用四元数插值旋转，中间的网格随权重弯曲。[蒙皮](effects.md#model-animation)决定顶点位置，遮罩决定颜色。

### 打开光影 {#wing-shaders}

![Iris 与 NeoForge 26.3，白天在琥珀之门前试穿流火](./images/sunfall-iris.png)

**NeoForge 26.3 · Iris 1.12.3 + Sodium 0.9.4**　与前面展开的「流火」同一机位和游戏时间，观察羽饰亮点、城门和地面的光照变化。

![Oculus 与 Forge 1.20.1，暮色下月潮的羽面和发光嵌饰](./images/sunfall-oculus.png)

**Forge 1.20.1 · Oculus 1.8.0 + Embeddium 0.3.31**　这张换成了黄昏的「月潮」。两版都使用 Complementary Reimagined r5.10.1，RP Support 选择 labPBR。羽翼提供基础色、法线、MER 和独立发光贴图。关掉光影仍可试穿和播放动作。其他光影包如何使用材质取决于其实体渲染支持，详见 [LabPBR](effects.md#pbr-study)。

## 余晖王庭 · 琥珀之门

![余晖王庭的像素骑士与城门](./images/sunfall-banner-zh.png)

这一组在 **Paper 26.3 与 NeoForge 26.3** 上拍摄。横幅裁自游戏中的标题界面，下面四张是完整截图。角色插画、地图和界面皮肤为这次演示制作，安装引擎后需自行配置。

![骑士的四个装备位和右侧的背包、快捷栏](./images/sunfall-inventory-zh.png)

**出发前整理行囊。** 左边四格绑定头盔、胸甲、护腿和靴子。右边前三排用 `player_9` 到 `player_35`，最后一排用 `player_0` 到 `player_8`。物品和堆叠数量来自[真实槽位](gui-schema.md#槽位映射与交互)。金币、属性和容量文字是演示值。

![岛屿地图上的琥珀之门和开始导航按钮](./images/sunfall-atlas-zh.png)

**选定目的地。** 岛屿和虚线是一张[菜单贴图](gui-schema.md#颜色贴图帧和物品)。点击「开始导航」会执行 `navigate-style: guide 0.5 164 -11.5 1`。换到自己的世界时，把前三个数字改成目标坐标。

![青色地线、橙色箭头和距离城门 28 格的方向条](./images/sunfall-route-zh.png)

**沿路进城。** 合上地图，青线沿可通行地面延伸，橙色箭头指向下一段。到达后[导航](navigation.md)自动结束。下方是[原版快捷栏](native-gui.md)换肤，物品和选中格随玩家操作变化。

![琥珀守门人的七管标记、战斗 HUD 和快捷栏](./images/sunfall-warden-zh.png)

**迎战守门人。** 首领满血 200 点，分成 10 管。实际生命值降到 133 点时，右侧显示 `x7`，当前一管剩 13 点。左下角的技能键是 [HUD](overlays.md) 布局示例，顶部的[首领血条](health-bars.md)读取实体生命值。

## 导航中的两种提示

![Forge 1.20.1 中的路线、箭头和剩余距离](./images/forge-navigation.png)

**Forge 1.20.1**　青线表示可行走路线，橙色箭头指向下一段，顶部显示目标距离。上方数字是直线距离，遇到障碍时实际行走距离可能更长。

![NeoForge 26.3 第三人称视角的箭头](./images/navigation-style-third.png)

**NeoForge 26.3**　切换到第三人称，箭头移至角色上方。想要只画线或只显示箭头，参考[导航预设](navigation.md)。

## 主城地图

![NeoForge 的地图与世界标记](./images/map.png)

**NeoForge 26.3**　[地形图](map.md)显示已采样的地表和配置的固定标记。区域边缘可提示屏外方向。

![Forge 的图片地图对齐界面](./images/forge-image-map.png)

**Forge 1.20.1**　[管理员校准](image-map.md)时，先调透明度对照真实地形，再拖动底图。保存的是世界坐标偏移，测试画面上的数字只适用于该测试世界。

## 界面与生命值

![26.3 的物品槽和熔炉进度](./images/native-furnace.png)

**NeoForge 26.3**　[原版熔炉](native-gui.md)仍由游戏负责烧炼和物品转移。引擎负责槽位区域和进度显示。

![首领受伤后，当前管半满、标记 x91](./images/health-damaged.png)

**NeoForge 26.3**　[百管首领](health-bars.md)每管两点血。181 点落在第 91 管，颜色变化与管数一起看。普通生物用同一套组件绘制头顶条。

## 方块、物品与骨骼

![1.20.1 自定义矿石模型和原版选择框](./images/forge-ore.png)

**Forge 1.20.1**　[自定义方块](custom-blocks.md)隐藏了石头的原版网格。青色模型没有改变射线选中的方块体积。能否开采和采集速度由服务端判断。

![1.20.1 的头部和手持外观](./images/forge-appearance.png)

**Forge 1.20.1**　头部和手中显示不同外观。配置时分开检查[背包、手持和穿戴](item-models.md)三种视角。

![26.3 的实体乘客定位器](./images/render-seats.png)

**NeoForge 26.3**　[乘客定位器](living-models.md)影响显示位置。排查姿态错位时先看骨骼层级，再核对乘客编号和缩放。

## 粒子与后处理

![1.20.1 的环形粒子](./images/forge-particles.png)

**Forge 1.20.1**　[粒子](particles.md)由预设和基岩粒子 JSON 一起描述。静态截图只能看一个时刻，循环周期和退场需要在游戏里连续观察。

![26.3 的冰霜滤镜](./images/sky-frost.png)

**NeoForge 26.3**　冰霜处理世界边缘，HUD 仍保持清晰。

![1.20.1 的波纹画面](./images/forge-ripple.png)

**Forge 1.20.1**　红白靶心提供清楚的参照边缘，便于确认波纹改变了取样位置。参阅[天空与后处理](sky-render.md)，或返回[配置实例](recipes.md)。
