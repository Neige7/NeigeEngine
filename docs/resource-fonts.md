# GUI 和 HUD 资源字体

在 GUI、HUD 的 `label`、`button` 和 `checkbox` 上填写 `font`。GUI 还可以设置输入框 `font` 和界面顶层 `title-font`。字体沿用 Minecraft 的资源包格式，无需安装系统字体。未指定时继续使用原来的绘制方式。

## 添加字体

将字体描述放进 `plugins/NeigeEngine/resources/assets/neigeengine/font/ui/score.json`，即可用 `neigeengine:ui/score` 或 `ui/score` 选择它。使用位图字体时，在原版字体描述的 `providers` 中用 `type` 指定 `bitmap`，`file` 填 `neigeengine:font/score.png`，再把有使用权的图片放到同一命名空间的 `textures/font/score.png`。字符网格、行高和基线遵循游戏的字体描述。使用 TTF 时同样需要游戏能加载的字体描述。

修改后在服务端重新加载引擎。玩家需要启用该服资源包才能使用服务端提供的字体。字体名可用客户端 Evaluator，缺省或 `default` 指向原版默认字体。资源 ID 无效、字体未加载或某个字形缺失时，该字符使用原版字体。原版也缺字时由游戏绘制缺字符号。

### TrueType

例如将有权分发的 `score.ttf` 放进 `resources/assets/neigeengine/font/ui/`，在同目录的 `score.json` 写入以下字体描述。TrueType 文件的 `file` 路径从命名空间下的 `font/` 开始。GUI 的字体字段仍然填写字体描述的 ID，不写扩展名。

```json
{
  "providers": [
    { "type": "ttf", "file": "neigeengine:ui/score.ttf", "size": 12, "oversample": 1, "shift": [0, 0] }
  ]
}
```

以下设置只改变 GUI 标题和编辑内容的字体。输入框继续由原版 EditBox 处理点击、选择和横向滚动。原版聊天框和其他原生输入框保持游戏原有设置。

```yaml
# 该 GUI 的标题。
title: "查询"
# 指定标题所用的字体。
title-font: neigeengine:ui/score
# 自定义界面的组件。
components:
  # 搜索框。
  query:
    # 可编辑的单行内容。
    type: input
    # 距左侧边缘。
    x: 8
    # 位于标题下方。
    y: 24
    # 可用输入宽度。
    width: 128
    # 输入框高度。
    height: 20
    # 使用与标题相同的资源字体。
    font: neigeengine:ui/score
```

## 配置示例

在 GUI 文件的 `components` 下配置标签。

```yaml
# 分数标签。
score:
  # 文字组件。
  type: label
  # 从面板左边起算。
  x: 16
  # 从面板顶边起算。
  y: 18
  # 每行最多使用的逻辑像素。
  width: 104
  # 可见高度，允许显示两行原版文字。
  height: 18
  # 字体描述的资源名。
  font: neigeengine:ui/score
  # 每行文字靠右。
  align: right
  # 按实际字宽折行。
  wrap: true
  # 隐藏超出组件范围的部分。
  clip: true
  # 动态文字仍按普通标签求值。
  text: "今日积分 <score>"
```

- `align` 支持 `left`、`center`、`right`。按钮默认居中，并在垂直方向居中整个文字块。其余组件默认靠左。复选框先留出方框及间隔，再排版说明文字。
- `wrap` 和 `clip` 默认关闭。宽度为正时按实际字形折行，显式换行符仍会分行。开启裁剪后必须配置正的可用宽度和高度，原有滚动视口也会限制可见区域。每行按游戏的逻辑行高推进。
- 每个组件只缓存最近一次排版。文字、字体、折行宽度或实际字形来源变化时重新计算。测宽和绘制使用同一组字形。更换资源后已打开的 HUD 会自动使用新字宽。
- 带有非空 `image-replacements` 的标签按指定字体测量并绘制文字片段，图标保留独立宽高。图文混排、单行输入框和标题使用各自原有布局，仅支持切换字体。普通文字的 `align`、`wrap` 和 `clip` 不作用于这三条路径。

## 浮点字号和文字样式 {#ui-text}

26.3 和 1.20.1 的 `label`、`button`、`checkbox` 可直接设置 `font-scale`，范围为 `0.25` 到 `4`。同一界面有多个组件时，可在 `sections.ui-text` 指定默认样式和例外。

```yaml
# 界面扩展配置。
sections:
  # 标签、按钮和复选框的文字样式。
  ui-text:
    # 可换成已安装的资源字体 ID。
    default-font: "minecraft:default"
    # 默认字号倍率。
    default-scale: 0.75
    # 默认不显示阴影。
    default-shadow: false
    # 单独覆盖 ID 为 title-label 的组件。
    title-label:
      # 放大文字。
      font-scale: 1.1
      # 使文字垂直居中。
      valign: center
      # 将文字下移半个设计单位。
      dy: 0.5
```

按组件 ID 配置的 `font` 和 `font-scale` 优先，其次是组件自身的字段，最后才使用默认值。显式倍率 `1` 也能覆盖默认倍率。独立样式还支持 `scale`（`font-scale` 的别名）、`shadow`、`valign`（`top`、`center`、`middle`、`bottom`）、`dx` 和 `dy`。自动换行会计入倍率，裁剪范围仍然是组件边界。

普通界面的原字号保持原有采样。缩放自定义字体或启用自适应画布时，26.3 对自定义字形使用线性采样器，Forge 1.20.1 在该行的文字绘制批次中临时启用线性过滤并在绘制后还原。使用像素字体或混合缺字回退时请核对实际画面。

## 实测与边界

### TrueType 验收

准备一份只含大写 A 的字形文件。通过资源重载修改字形宽度，比较相同文本的绘制宽度与点击后的光标位置。移除文件后确认字体正常回退。

混排文字 `A中A` 的汉字单独回退。图文标签按字宽推进图标，GUI 和 HUD 分别检查图标像素及滚动区域内 GIF 的两帧颜色和可见范围。测试结束后恢复临时资源、配置和玩家选择。未测试字体合集、可变字体和复杂文字塑形。

### 位图验收

为测试玩家下发一份只含单个字符的位图字体。GUI 和 HUD 都会核对同一行内的资源字形与默认字形、缺字回退、居中、右对齐、换行和裁剪。

在 `neige-gui` 和 `neige-overlays` 的组件中读取 `text-layout`。其中 `custom`、`fallback` 记录使用资源字形与触发回退的字符数，`widths` 和 `origins` 记录每行宽度和起点，`frames` 和 `layouts` 分别记录绘制帧数和排版次数。截图另行检查品红字形的可见像素边界。在保持 HUD 打开时，将字形步进从 11 改为 6，宽 24 的标签会从两行变为一行。仅从服务端清单移除字体定义后，混排文本的 `custom` 应归零，`fallback` 应为 3。用例结束后恢复配置、资源和临时资源包偏好。
