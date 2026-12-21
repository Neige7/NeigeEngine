const fs = require('node:fs');
const path = require('node:path');
const catalog = require('./catalog');

const server = '../server-plugin/src/main/resources/';
const client = '../client-mod/src/main/resources/assets/neigeengine/';
const at = relative => path.join(__dirname, '..', relative);
const files = (dir, suffix) => fs.readdirSync(at(dir)).filter(name => name.endsWith(suffix)).sort();
const read = file => fs.readFileSync(at(file), 'utf8').replaceAll('\r\n', '\n').trimEnd();
const links = new Map();

function sources(id) {
  if (id === 'config') return [server + 'config.yml'];
  if (id === 'gui' || id === 'native') {
    return files(server + 'gui', '.yml')
      .filter(name => /^(native|interface)[-\.]/.test(name) === (id === 'native'))
      .map(name => server + 'gui/' + name);
  }
  if (id === 'migrations') {
    return files(server + 'migrations', '.md')
      .sort((a,b) => b.localeCompare(a, 'en', {numeric: true}))
      .map(name => server + 'migrations/' + name);
  }
  if (id === 'geometry' || id === 'emitters') {
    const dirs = id === 'geometry' ? ['models', 'animations'] : ['particles'];
    return dirs.flatMap(dir => [...files(client + dir, '.json'), ...files(client + dir, '.bbmodel')]
      .map(name => client + dir + '/' + name));
  }
  return files(server + id, '.yml').map(name => server + id + '/' + name);
}

const english = 'i18n/en/';
const titles = require('../i18n/en/docusaurus-plugin-content-docs/current.json');

function generate() {
  for (const [id, [title, guide]] of Object.entries(catalog)) {
    const list = sources(id);
    if (!list.length) throw new Error('示例缺失 ' + id);
    writePage(id, title, guide, list, false);
    writePage(id, titles['sidebar.manual.doc.' + title].message, guide, list, true);
  }
}

function writePage(id, title, guide, list, en) {
  const dir = en ? english + 'docusaurus-plugin-content-docs/current/samples' : 'samples';
  fs.mkdirSync(at(dir), {recursive: true});
  const text = ['# ' + title, '[' + (en ? 'Usage guide' : '查看用法') + '](../' + guide + '.md)'];
  // Docusaurus 的翻页链接会直接读取侧栏原始标签，英文页需指定本地标题。
  if (en) text.unshift('---\npagination_label: ' + JSON.stringify(title) + '\n---');
  if (id === 'migrations') {
    text.push(en
      ? 'These are English translations of the bundled guides, newest first. New installations need no migration. On upgrade, apply only the versions you crossed, starting with the oldest.'
      : '按版本倒序列出随插件打包的原文。首次安装无需迁移。升级时只处理实际跨过的版本，按从旧到新的顺序执行。');
  } else if (id === 'geometry' || id === 'emitters') {
    text.push(en
      ? 'These files ship with the client. Give your assets unique names and match the paths, locators and animation names in your presets.'
      : '来自客户端内置资源。为自己的资源起新名字，保持预设里的路径、定位器和动画名一致。');
  } else {
    text.push(en
      ? 'These are the original files from the plugin, including Chinese comments and display text. Paths are relative to `plugins/NeigeEngine/`. Copy only the entries you need. Check IDs for conflicts, then verify switches and referenced files.'
      : '来自插件内置配置。以下路径相对 `plugins/NeigeEngine/`。请先比对已有 ID，只选取需要的条目，检查启用开关和引用的文件。');
  }
  for (const file of list) {
    const name = file.replace(server, '').replace(client, 'assets/neigeengine/');
    const key = path.parse(file).name.replaceAll('.', '-');
    const data = read(en && id === 'migrations' ? english + 'migrations/' + path.basename(file) : file);
    const migration = id === 'migrations';
    const heading = migration ? 'v' + path.basename(file, '.md').replaceAll('.', '-') : key;
    links.set(file, './samples/' + id + '.md' + (list.length === 1 ? '' : '#' + heading));
    if (list.length > 1) text.push('## ' + heading);
    if (migration) {
      text.push(data.replace(/^(#+) /gm, '##$1 '));
    } else {
      const language = file.endsWith('.yml') ? 'yaml' : 'json';
      if (language === 'json') JSON.parse(data);
      text.push('`' + name + '`', '```' + language + '\n' + data + '\n```');
    }
  }
  const output = at(dir + '/' + id + '.md');
  const content = text.join('\n\n') + '\n';
  if (!fs.existsSync(output) || fs.readFileSync(output, 'utf8') !== content) {
    fs.writeFileSync(output, content);
  }
}

// 中文原稿与英文译稿的相对路径深度不同，站内都跳转到当前语言的示例页。
function sampleLinks() {
  return function visit(node) {
    if (node.type === 'link') {
      const source = node.url.replace(/^(?:\.\.\/)+(?=server-plugin\/|client-mod\/)/, '../');
      if (links.has(source)) node.url = links.get(source);
    }
    node.children?.forEach(visit);
  };
}

module.exports = {generate, sampleLinks};
