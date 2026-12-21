const {themes} = require('prism-react-renderer');
const {generate, sampleLinks} = require('./scripts/samples');
const {manual} = require('./sidebars');
const {version} = require('./scripts/version');

generate();
const include = manual.flatMap(group => group.items.map(item => (item.id || item) + '.md'));
const siteIcon = 'img/neige-engine.jpg';
const repositoryUrl = 'https://github.com/Neige7/NeigeEngine';

/** @type {import('@docusaurus/types').Config} */
module.exports = {
  title: 'NeigeEngine',
  tagline: 'Minecraft 双端引擎使用手册',
  favicon: siteIcon,
  url: process.env.DOCS_URL || 'http://localhost:3000',
  baseUrl: process.env.DOCS_BASE_URL || '/',
  trailingSlash: true,
  onBrokenLinks: 'throw',
  onBrokenAnchors: 'throw',
  markdown: {format: 'detect', hooks: {onBrokenMarkdownLinks: 'throw'}},
  i18n: {
    defaultLocale: 'zh-Hans',
    locales: ['zh-Hans', 'en'],
    localeConfigs: {
      'zh-Hans': {label: '简体中文'},
      en: {label: 'English'},
    },
  },
  customFields: {version, repositoryUrl},
  presets: [['classic', {
    blog: false,
    docs: {
      path: '.',
      include,
      routeBasePath: '/',
      sidebarPath: require.resolve('./sidebars.js'),
      beforeDefaultRemarkPlugins: [sampleLinks],
    },
    theme: {customCss: require.resolve('./src/css/custom.css')},
    sitemap: process.env.DOCS_URL ? {} : false,
  }]],
  themes: [[require.resolve('@easyops-cn/docusaurus-search-local'), {
    hashed: false, language: ['zh', 'en'], indexBlog: false, docsRouteBasePath: '/',
    highlightSearchTermsOnTargetPage: true, explicitSearchResultPath: true,
  }]],
  themeConfig: {
    colorMode: {respectPrefersColorScheme: true},
    docs: {sidebar: {autoCollapseCategories: true, hideable: true}},
    navbar: {
      title: 'NeigeEngine',
      logo: {alt: '', src: siteIcon},
      items: [
        {type: 'doc', docId: 'getting-started', label: '使用手册'},
        {type: 'doc', docId: 'recipes', label: '配置实例'},
        {type: 'doc', docId: 'gallery', label: '实机图鉴'},
        {type: 'doc', docId: 'server-api', label: '开发接口'},
        {type: 'doc', docId: 'upgrades', label: 'v' + version, position: 'right'},
        {href: repositoryUrl, label: 'GitHub', position: 'right'},
        {type: 'localeDropdown', position: 'right'},
        {type: 'search', position: 'right'},
      ],
    },
    footer: {
      links: [
        {label: '版本选择', to: '/compatibility-1201/'},
        {label: '配置索引', to: '/server-configuration/'},
        {label: '测试与排障', to: '/testing-and-troubleshooting/'},
        {label: '源码与 Codex', to: '/source-guide/'},
      ],
      copyright: 'NeigeEngine · ' + version,
    },
    prism: {theme: themes.github, darkTheme: themes.vsDark, additionalLanguages: ['java','yaml','bash','groovy','sql','properties']},
  },
};
