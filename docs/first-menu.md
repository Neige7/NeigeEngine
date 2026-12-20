# 制作第一个菜单

这个例子只用标签、按钮和一个变量。一次点击产生两种可分辨的反馈。按钮在客户端改文字，服务器给玩家发一条消息。把两种效果分开观察，可以快速找出哪一端没有工作。

## 新建界面

在后端新建 `plugins/NeigeEngine/gui/welcome-demo.yml`。同一服务端的界面 ID 必须唯一。以下文件不依赖其他模板、材质包或数据库物品。

```yaml
# 界面 ID，打开命令使用这个值。
id: welcome-demo
# 界面标题。
title: "旅行手册"
# 面板宽度，按 GUI 像素计。
width: 220
# 面板高度。
height: 108
# 深色背景。
background-color: -15392729
# 每次打开的初始变量。
variables:
  # 当前页面的提示语。
  hint: "请点击下方按钮"
# 组件 ID 在当前界面中唯一。
components:
  # 展示状态。
  message:
    # 文字标签。
    type: label
    # 距面板左边的距离。
    x: 16
    # 距面板上边的距离。
    y: 26
    # 从当前界面读取变量。
    text: "<hint>"
    # 白色文字。
    color: -1
  # 交互入口。
  confirm:
    # 使用普通按钮。
    type: button
    # 按钮左边缘。
    x: 16
    # 按钮上边缘。
    y: 56
    # 按钮宽度。
    width: 188
    # 按钮高度。
    height: 24
    # 深青色底，便于看清白字。
    color: -16748954
    # 指针悬停时提高亮度。
    hover-color: -16743304
    # 按钮文案。
    text: "确认"
    # 将本地反馈和服务端动作分开。
    actions:
      # 只在本机改变显示。
      client:
        # 变量名和值用第一个空格分开。
        click: "client-set-variable: hint 已在本地点击"
      # 由服务器处理本次交互。
      server:
        # 使用 NeigeItems 的消息动作。
        click: "tell: &a服务器收到了确认"
```

## 确认两端都收到了点击

1. 在后端控制台运行 `neigeengine reload`。若显示保留原配置，先修复日志指向的文件。
2. 以装有对应 Mod 的玩家进入该后端，输入 `/neigeengine open welcome-demo`。顶端应显示初始提示语。
3. 左键点“确认”，文字变成“已在本地点击”。留意左下角绿色的服务端消息。若聊天栏被其他内容挡住，可以关闭界面后查看。
4. 重开界面，提示语回到初始值。本地变量只影响本次会话。长期保存物品请用[命名槽位](storage.md)，业务数据由服务端维护。

下面两张图在 **Forge 1.20.1、界面比例 2** 下直接使用本页的配置拍摄。

![刚打开旅行手册时，提示为请点击下方按钮](./images/first-menu.png)

按下“确认”后，面板内的白字由客户端改写，左下角的绿字由服务端发送。

![同一界面的点击结果，左下角还能看见服务器收到了确认](./images/first-menu-clicked.png)

| 观察到的现象 | 先检查 |
| --- | --- |
| 命令提示找不到界面 | 文件是否位于 `gui/` 第一层，ID 与命令是否一致，最近一次重载是否成功 |
| 有按钮，文字不变 | `actions.client.click` 的层次、`hint` 的拼写、标签是否被另一个组件覆盖 |
| 本地变化但没有聊天消息 | 重开最新会话，核对 `actions.server.click`、NeigeItems 及服务端动作日志 |
| 第一次能用，换服后失效 | 目标服是否装了插件和同一份配置，Velocity 是否注册通道 |

**不要把客户端提示语当作交易回执。** 在服务端再次检查玩家、库存和使用条件。需要把服务端结果带回当前界面时，选用 [post](gui-inputs.md#提交所选字段) 或[按会话写回变量](gui-sync.md)。

## 从单按钮到表单

- 玩家可用 `/neigeengine open input-form` 查看[留言预览](../server-plugin/src/main/resources/gui/input-form.yml)，按组件 ID 收集多个字段。详见[输入与提交](gui-inputs.md)。
- 需要多行选项时，对照[共享按钮](../server-plugin/src/main/resources/component-templates/example.yml)和[滚动网格](../server-plugin/src/main/resources/gui/layout-test.yml)。`<prop::caption>` 在加载时展开，`<hint>` 在玩家界面中求值。
- 要在游戏画面上持续显示信息，保留组件树，换用 [HUD 或世界投影](overlays.md)。悬停物品的展示则走[提示规则](tooltips.md)。
