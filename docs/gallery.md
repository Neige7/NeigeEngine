# 实机图鉴

这些画面来自安装了引擎的游戏客户端，窗口大小为 854 × 480。截图中的方块、位置、按键及示例物品由隔离测试服准备。看图时以图下注明的效果为准，自己的服务器可以替换全部示例素材。

想亲手做出一个界面，可以先从[按钮点击前后的两张实机图](first-menu.md#确认两端都收到了点击)开始。该例只需一个 YAML 文件。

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
