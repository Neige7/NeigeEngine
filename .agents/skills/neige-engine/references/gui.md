# 界面、渲染与槽位

## 客户端附属界面

从[本地扩展](../../../../docs/extension-guide.md#client-surfaces)选择入口。普通界面看 `client-mod:client.gui.GuiSurface#register`，HUD 看 `client-mod:client.gui.overlay.HudSurface#register`，容器看 `client-mod:client.gui.ContainerSurface#register`。1.9.0 起双端聊天接管共用 `client-mod:client.gui.ChatSurface#register`，Forge 入口查 `client-1201:client.mixin.ChatScreenMixin` 和 `client-1201:client.mixin.ChatEntryMixin`。用 `engine-native` 检查绘制、光标落点和注销回退。分别检查返回空值的回退、坐标与输入、关闭后重开和原工厂重新注册。旧句柄再次关闭不能注销新实例。

媒体查 `client-mod:client.gui.GuiScreen#surfaceGif`、`client-mod:client.media.MediaManager#registerVideoDecoder`。核对 GIF 的局部帧和回退、视频乱序时间戳、关闭中断和纹理释放。用 `client-mod:client.NeigeEngineMod#activateBoundButton` 验证本地按钮触发已绑定动作，避免把服务端字符串当成本地指令执行。

## 一次打开

1. 先读[第一个菜单](../../../../docs/first-menu.md)和[组件参考](../../../../docs/gui-schema.md)，核对 `gui/` 和 `component-templates/`。模板参数的展开看 `server-plugin:data.ComponentTemplates#resolve`。定义读取看 `server-plugin:data.GuiDefinition#loadSection`、`server-plugin:data.GuiDefinition#loadComponents`。检查模板循环、重复 ID、加载顺序与嵌套 ID。
2. `server-plugin:manager.GuiManager#open` 创建玩家会话，`server-plugin:user.GuiInstance#matchesSession` 判断活动实例。对照 `server-plugin:gui.GuiComponent#toData`、`common:common.gui.GuiData`、`common:common.gui.GuiComponentData` 与 `client-mod:client.resource.GuiTemplateCache`。静态模板可以复用，输入和动作状态不可串到新窗口。
3. 客户端看 `client-mod:client.gui.GuiScreen#decode`、`client-mod:client.gui.component.GuiComponentFactory#create`，再查具体实现所在的 `client-mod:client.gui.component.impl` 包。布局、裁剪和点击从 `client-mod:client.gui.component.CellLayout`、`client-mod:client.gui.component.GuiBounds`、`client-mod:client.gui.GuiComponentTransform`、`client-mod:client.gui.component.impl.ScrollComponent` 入手。对照滚动前后、穿透与遮挡、缩放后可见区和点击区。
4. [字体](../../../../docs/resource-fonts.md)看 `client-mod:client.gui.component.GuiComponentFactory#create`、`client-mod:client.gui.component.ResourceText#draw` 和两个端的 `client-mod:client.gui.component.WidgetFont`、`client-1201:client.gui.component.WidgetFont`。动图与视频查 `client-mod:client.media.MediaManager`、`client-mod:client.media.impl.GifDecoder`、`client-mod:client.media.impl.Mp4Decoder`。检查素材、资源包刷新、下一帧变化和关闭释放。

### 自适应界面和 HUD

- 两版共用 `client-mod:client.gui.render.UiStageScaler`、`client-mod:client.gui.render.UiTextureSpec`、`client-mod:client.gui.motion.UiMotionEngine` 和 `client-mod:client.gui.component.UiSlotStyle`。优先改共享源码。平台绘制分别看 `client-mod:client.gui.render.UiDraw` 和 `client-1201:client.gui.render.UiDraw`，实体坐标还需核对 `client-mod:client.gui.component.impl.EntityComponent#render` 和 `client-1201:client.platform.GuiGraphicsExtractor#entity`。
- 按[界面配置](../../../../docs/gui-schema.md#ui-stage)配置设计画布，在两档 GUI 缩放下比对实际截图、点击与拖放。`client-mod:client.gui.GuiScreen#mouseClicked` 必须挡住只读主手预览。默认关闭空白处丢弃，验证时使用临时物品。检查 `client-mod:client.gui.overlay.OverlayInstance#syncHiddenLayers` 对多个 HUD 的合并以及更新、关闭和断开连接后的还原。

## 输入、提交与同步

- 1.11.0 的 [预览与交互](../../../../docs/gui-schema.md) 查 `client-mod:client.gui.component.impl.ItemDisplay`、`client-mod:client.gui.GuiScreen#isItemPreviewCurrent`、`client-mod:client.gui.GuiControls` 和 `client-mod:client.gui.component.ResourceText`。测试完整展示栈、背包只读、更新后重绘、鼠标三键和 Shift 的异步回调。提示中的列表长度与连接查 `common:common.nbt.ItemNodeQuery`，用同名物品切换非空和空列表。
- 回车由 `client-mod:client.gui.EnterKeys` 和 `client-mod:client.gui.component.impl.InputSubmission` 处理。将条件和动作放在同一层。检查空白、条件拒绝、清空时序、多行换行、输入焦点和关闭键。Forge 多行样式查 `client-1201:client.platform.Multiline`。使用套件的 `tooltip`、`inputs` 和 `pack` 场景。

- [表单](../../../../docs/gui-inputs.md)看 `common:common.gui.GuiInputData`、`client-mod:client.gui.component.impl.InputComponent`、`client-mod:client.gui.GuiScreen#setInput`。分清当前焦点、唯一输入框与指定组件。核对多行、长度、中文输入、失焦、更新变量后保留草稿和重开复位。
- 请求路径为 `client-mod:client.action.impl.PostAction` → `client-mod:client.gui.PendingPosts` → `server-plugin:manager.PostManager#handle` → `server-plugin:data.GuiPostHandler` → `server-plugin:manager.PostManager#reply`。将玩家文本作为数据处理。请求、通道、会话、输入大小和权限都要检查。普通点击另看 `server-plugin:manager.GuiManager#handleClientAction`。
- [变量更新](../../../../docs/gui-sync.md)看 `server-plugin:manager.GuiManager#setSessionVariable`、`server-plugin:manager.GuiSessionWrites#submit`、`server-plugin:user.GuiVariableBatch` 和 `client-mod:client.gui.GuiRefreshController`。验证同刻多写、改回原值、旧会话异步完成和投影独立性。刷新策略或槽位等有副作用时不能随意省包。

## 槽位与原版界面

复核映射槽位要走 `client-mod:client.gui.GuiScreen#mouseClicked`、`client-mod:client.gui.GuiScreen#mouseDragged`、`client-mod:client.gui.GuiScreen#mouseReleased`。直接发拖拽包会漏掉起点重复单击。左右键分别检查单击、跨槽只触发一次拖拽、取消后光标和槽位总量不变。目标隐藏或改绑时检查松开未提交，Shift 快移在按下时处理。

- [余晖王庭实机图](../../../../docs/gallery.md#余晖王庭--琥珀之门)可对照背包、任务地图、导航和首领 HUD。复刻时分开核对底图、槽位映射、导航动作与实体血量。截图里的金币、属性、容量文字和技能键是演示内容，需接入自己的数据和动作。
- [存储和事件](../../../../docs/storage.md)。`server-plugin:storage.SlotStorage#loadUser`、`server-plugin:storage.SlotStorage#saveUser`、`server-plugin:storage.SlotContainer#applyBatch` 管理命名容器。查 `server-plugin:manager.GuiSlots#interact`、`server-plugin:manager.GuiSlots#drag`、`server-plugin:manager.GuiSlots#commit`。复核光标、玩家槽和命名槽总量、锁、取消、回滚和持久化。
- 自定义点击监听 `server-plugin:event.SlotClickEvent`、`server-plugin:event.SlotClickedEvent`，涉及多个目标看 `server-plugin:event.SlotInteractionEvent`、`server-plugin:event.SlotSnapshot`。写入前后另有 `server-plugin:event.SlotChangeEvent`、`server-plugin:event.SlotChangedEvent`。拖拽检查全部目标。附属从 `server-plugin:api.EnginePlayer#slotsReady` 开始。切勿只依赖原版背包点击事件。
- [原版覆盖](../../../../docs/native-gui.md)。`common:common.gui.GuiTargetData`、`client-mod:client.gui.interfaceview.InterfaceManager#findTarget`、`client-mod:client.gui.interfaceview.NativeLayout`、`client-mod:client.gui.interfaceview.NativeSurface`。检查 target 类型与优先级、replace、原版槽号、原版操作包和菜单有效性。聊天、快捷栏、加载、复活另看两端对应 Mixin。覆盖原版容器不改变后端菜单所有权。

## 投影、血条与悬停

提示框图标从 `client-mod:client.gui.component.impl.ItemComponent#render` 追到 `client-mod:client.gui.GuiScreen#drawTooltipItem`。只有直接配置 `item: "<tooltip-item>"` 的物品组件复用悬停栈。对照原数量、改数量和同材质固定图标。保持同一格悬停，依次只改数量、名称、颜色。检查 `client-mod:client.gui.GuiScreen#renderTooltip` 在求宽高前清理节点和求值缓存，并核对实际像素与原堆叠。

在相邻格放一叠钻石，让不透明提示框覆盖它。核对图标和数字是否穿透背景。两端入口是 `client-mod:client.gui.tooltip.TooltipManager#render`。对照 `client-1201:client.platform.ClientAccess#tooltip` 和 `client-mod:client.platform.ClientAccess#tooltip`，Forge 的 Pre 事件在原版提升绘制深度之前触发，绘制结束要恢复矩阵。

- [HUD 与世界 GUI](../../../../docs/overlays.md)。查 `server-plugin:manager.GuiManager#openOverlay`、`server-plugin:user.GuiOverlaySession`、`common:common.gui.GuiOverlayData`、`client-mod:client.gui.overlay.OverlayManager#closeWorld`。核对观察者、实例 ID、渲染层、卸载和换世界。普通 HUD 与世界锚点生命周期不同。
- [血条](../../../../docs/health-bars.md)。查 `health-bars/`、`server-plugin:manager.HealthBarCatalog`、`client-mod:client.gui.overlay.HealthBarSelector`、`client-mod:client.gui.overlay.HealthAnimation` 和 `client-mod:client.gui.overlay.HealthBars#select`。用 200 点分成 100 管验证 181 点的半管边界。命中不显示时查距离、遮挡和优先级。
- [提示框](../../../../docs/tooltips.md)。查 `tooltips/`、`server-plugin:data.TooltipRule`、`server-plugin:manager.GuiManager#sendTooltipData`、`client-mod:client.gui.tooltip.TooltipManager#render`。区分配置中的 GUI 定义 ID 与运行时的 `tooltip:规则ID`。首行留给物品名称时将 `title` 显式设为空字符串。用同名不同物品和相同物品不同样式对照，同一帧检查规则顺序、位置和可见范围。匹配逻辑另见 [规则](items.md)。
