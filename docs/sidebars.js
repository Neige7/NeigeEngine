const catalog = require('./scripts/catalog');
const group = (label, items) => ({type: 'category', label, items});
const doc = (id, label) => ({type: 'doc', id, label});

module.exports = {
  manual: [
    group('开始使用', [
      'getting-started', doc('compatibility-1201', '双版本与 Forge 支持范围'),
      'first-menu', 'recipes', 'gallery', 'upgrades',
    ]),
    group('安装与配置', [
      doc('server-configuration', '目录、命令和权限'), 'resources', 'testing-and-troubleshooting',
    ]),
    group('界面与交互', [
      'gui-schema', 'gui-inputs', 'gui-sync', 'storage', 'tooltips',
      'overlays', 'health-bars', 'native-gui', 'resource-fonts',
    ]),
    group('动作、变量与输入', [
      'actions-and-scripting', 'action-reference', 'expressions',
      'variables', 'client-nodes', 'key-sequences', 'events',
    ]),
    group('物品、实体与战斗', [
      doc('item-matching-audit', '物品与组件匹配'), 'entity-rules', 'item-models',
      'living-models', 'weapons', 'weapon-animations', 'custom-blocks',
    ]),
    group('镜头与场景', [
      doc('effects', '预设与播放'), 'camera', 'camera-drafts', 'particles',
      'world-media', 'trails', 'environment', 'screenfx', 'sky-render',
    ]),
    group('地图与多人玩法', [
      'map', 'image-map', 'navigation', doc('regions', '区域与定时器'),
      'voice', 'dynamic-access', 'integrations',
    ]),
    group('开发与扩展', [
      'architecture', 'server-api', 'lifecycle', 'custom-blocks-api',
      'paper-folia', 'render-load', 'extension-guide', 'client-protocol', 'source-guide',
    ]),
    group('内置示例原文', Object.entries(catalog).map(([id, [name]]) => doc('samples/' + id, name))),
  ],
};
