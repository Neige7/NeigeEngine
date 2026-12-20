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
    return dirs.flatMap(dir => files(client + dir, '.json').map(name => client + dir + '/' + name));
  }
  return files(server + id, '.yml').map(name => server + id + '/' + name);
}

function generate() {
  fs.mkdirSync(at('samples'), {recursive: true});
  for (const [id, [title, guide]] of Object.entries(catalog)) {
    const list = sources(id);
    if (!list.length) throw new Error('示例缺失 ' + id);
    const text = ['# ' + title, '[查看用法](../' + guide + '.md)'];
    if (id === 'migrations') {
      text.push('按版本倒序列出随插件打包的原文。首次安装无需迁移。升级时只处理实际跨过的版本，按从旧到新的顺序执行。');
    } else if (id === 'geometry' || id === 'emitters') {
      text.push('来自客户端内置资源。为自己的资源起新名字，保持预设里的路径、定位器和动画名一致。');
    } else {
      text.push('来自插件内置配置。以下路径相对 `plugins/NeigeEngine/`。请先比对已有 ID，只选取需要的条目，检查启用开关和引用的文件。');
    }
    for (const file of list) {
      const name = file.replace(server, '').replace(client, 'assets/neigeengine/');
      const key = path.parse(file).name.replaceAll('.', '-');
      const data = read(file);
      const migration = id === 'migrations';
      const heading = migration ? 'v' + path.basename(file, '.md').replaceAll('.', '-') : key;
      links.set(file, './samples/' + id + '.md' + (list.length === 1 ? '' : '#' + heading));
      if (list.length > 1) text.push('## ' + heading);
      if (migration) {
        text.push(data.replace(/^(#+) /gm, '##$1 '));
      } else {
        const language = file.endsWith('.json') ? 'json' : 'yaml';
        if (language === 'json') JSON.parse(data);
        text.push('`' + name + '`', '```' + language + '\n' + data + '\n```');
      }
    }
    const output = at('samples/' + id + '.md');
    const content = text.join('\n\n') + '\n';
    if (!fs.existsSync(output) || fs.readFileSync(output, 'utf8') !== content) {
      fs.writeFileSync(output, content);
    }
  }
}

// 仓库中的相对链接仍可在 Git 阅读器中打开，站内指向对应的完整示例。
function sampleLinks() {
  return function visit(node) {
    if (node.type === 'link' && links.has(node.url)) node.url = links.get(node.url);
    node.children?.forEach(visit);
  };
}

module.exports = {generate, sampleLinks};
