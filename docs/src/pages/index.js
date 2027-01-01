import React, {useState} from 'react';
import {translate} from '@docusaurus/Translate';
import Link from '@docusaurus/Link';
import Layout from '@theme/Layout';
import useDocusaurusContext from '@docusaurus/useDocusaurusContext';
import health from '../../images/health-damaged.png';
import nav from '../../images/navigation-style-open.png';
import furnace from '../../images/native-furnace.png';
import align from '../../images/image-map-drag.png';
import tideZh from '../../images/sunfall-atelier-zh.png';
import tideEn from '../../images/sunfall-atelier-en.png';
import violetZh from '../../images/sunfall-violet-zh.png';
import violetEn from '../../images/sunfall-violet-en.png';
import emberZh from '../../images/sunfall-unhalo-zh.png';
import emberEn from '../../images/sunfall-unhalo-en.png';
import wings from '../../images/sunfall-flight.png';
import lift from '../../images/sunfall-lift.png';
import iris from '../../images/sunfall-iris.png';
import oculus from '../../images/sunfall-oculus.png';
import styles from './index.module.css';

const scenes = [
  [translate({message: '首领血条'}), health, translate({message: '总生命 200，剩余 181 时第 91 管显示一半'}), 'health-bars'],
  [translate({message: '玩家导航'}), nav, translate({message: '青色地线给出拐点，金色箭头指向行进方向'}), 'navigation'],
  [translate({message: '原版熔炉'}), furnace, translate({message: '保留熔炉菜单，由自定义界面显示槽位与进度'}), 'native-gui'],
  [translate({message: '地图校准'}), align, translate({message: '管理员对照地形，拖动图片并保存坐标偏移'}), 'image-map'],
].map(([name, image, text, page]) => ({name, path: '/' + page + '/', shots: [['', image, text]]}));

function gallery(en) {
  return [
    {name: translate({message: '羽翼工坊'}), path: '/gallery/#wing-atelier', shots: [
      [translate({message: '月潮'}), en ? tideEn : tideZh, translate({message: '试穿青色羽翼与金色日轮，保留身上的盔甲'})],
      [translate({message: '夜鸢'}), en ? violetEn : violetZh, translate({message: '同一张遮罩，换成紫色羽面与粉色镶边'})],
      [translate({message: '流火'}), en ? emberEn : emberZh, translate({message: '单独摘下日轮，红色羽翼仍在'}), '1.20.1'],
    ]},
    {name: translate({message: '蒙皮与光影'}), path: '/gallery/#wing-skinning', shots: [
      [translate({message: '展翼'}), wings, translate({message: '关闭光影，观察流火羽翼展开时的轮廓'})],
      [translate({message: '抬翼'}), lift, translate({message: '同一轮振翅中，翼根和翼尖共同带动中段顶点'})],
      ['Iris', iris, translate({message: '同一机位开启 LabPBR，对照羽饰亮点和地面阴影'}), '26.3', '/gallery/#wing-shaders'],
      ['Oculus', oculus, translate({message: '黄昏的月潮，点亮羽毛上的嵌饰'}), '1.20.1', '/gallery/#wing-shaders'],
    ]},
    ...scenes,
  ];
}

const sponsors = [
  ['ki', 2200],
  ['11', 500],
  ['fake', 426],
  ['今夕', 100],
  ['扎啤奶蛙', 100],
  ['云', 100],
  ['午夜', 100],
  ['枕头', 100],
  ['绝世嘉豪', 100],
];

const sections = [
  [translate({message: '界面与交互'}), translate({message: '用同一套组件搭建窗口、HUD 与世界投影。'}), [
    [translate({message: '组件字段'}),'gui-schema'],
    [translate({message: '表单'}),'gui-inputs'],
    [translate({message: '槽位'}),'storage'],
    [translate({message: '世界投影'}),'overlays'],
  ]],
  [translate({message: '动作与输入'}), translate({message: '把一次按键连接到动作、变量与服务端校验。'}), [
    [translate({message: '双端动作'}),'actions-and-scripting'],
    [translate({message: '按键'}),'key-sequences'],
    [translate({message: '表达式'}),'expressions'],
    [translate({message: '事件'}),'events'],
  ]],
  [translate({message: '物品与实体'}), translate({message: '按物品名称、组件、实体属性决定显示与玩法。'}), [
    [translate({message: '物品匹配'}),'item-matching-audit'],
    [translate({message: '实体条件'}),'entity-rules'],
    [translate({message: '模型'}),'living-models'],
    [translate({message: '方块'}),'custom-blocks'],
  ]],
  [translate({message: '镜头与场景'}), translate({message: '为一次技能组合运镜、粒子、声音和转场。'}), [
    [translate({message: '镜头'}),'camera'],
    [translate({message: '粒子'}),'particles'],
    [translate({message: '声音'}),'world-media'],
    [translate({message: '屏幕特效'}),'screenfx'],
  ]],
  [translate({message: '世界与多人'}), translate({message: '从一张主城地图开始，添加引导、区域与频道。'}), [
    [translate({message: '地图'}),'map'],
    [translate({message: '导航'}),'navigation'],
    [translate({message: '区域'}),'regions'],
    [translate({message: '语音'}),'voice'],
  ]],
  [translate({message: '扩展开发'}), translate({message: '接入玩家会话、事件、渲染资源与协议。'}), [
    [translate({message: '服务端 API'}),'server-api'],
    [translate({message: '客户端扩展'}),'extension-guide'],
    [translate({message: '协议'}),'client-protocol'],
    ['Codex','source-guide'],
  ]],
];

export default function Home() {
  const {siteConfig, i18n} = useDocusaurusContext();
  const previews = gallery(i18n.currentLocale === 'en');
  const [selected, select] = useState(0);
  const [shot, setShot] = useState(0);
  const {name, path, shots} = previews[selected];
  const [, image, text, version, detail = path] = shots[shot];
  const sponsorTitle = translate({message: '赞助致谢'});
  return (
    <Layout title={translate({message: '使用手册'})} description={translate({message: '安装 NeigeEngine，为 Minecraft 服务器配置界面、模型、按键和地图，查阅双端 API 与实机示例。'})}>
      <main>
        <section className={styles.hero}>
          <div className={styles.inner}>
            <div className={styles.copy}>
              <p className={styles.kicker}>MINECRAFT　/　{translate({message: '双端引擎'})}　·　v{siteConfig.customFields.version}</p>
              <h1>NeigeEngine</h1>
              <p>{translate({message: '从第一个菜单到整座主城。用 YAML 描述界面和场景，用动作与脚本连接玩家和服务器。'})}</p>
              <div className={styles.actions}>
                <Link to="/getting-started/">{translate({message: '安装与启动'})} <span aria-hidden="true">→</span></Link>
                <Link to="/first-menu/">{translate({message: '制作第一个菜单'})}</Link>
                <Link href={siteConfig.customFields.repositoryUrl}>GitHub <span aria-hidden="true">↗</span></Link>
              </div>
              <Link className={styles.versions} to="/compatibility-1201/">{translate({message: '26.3 NeoForge　/　1.20.1 Forge 功能对照 ↗'})}</Link>
              <div className={styles.community}>
                {translate({message: '交流 QQ 群'})} <strong>1136761585</strong>　·　<Link to="/source-guide/">{translate({message: '向自己的 Agent 提问'})}</Link>　·　<a href="#sponsors">{sponsorTitle}</a>
              </div>
            </div>
            <div className={styles.preview}>
              <div className={styles.choices} role="group" aria-label={translate({message: '切换实机截图'})}>
                {previews.map(({name: label}, i) => <button key={label} aria-pressed={selected === i}
                  onClick={() => {select(i); setShot(0);}}>{label}</button>)}
              </div>
              <Link to={detail} aria-label={translate({message: '查看{scene}的配置'}, {scene: name})}>
                <img src={image} width="854" height="480" alt={text}/>
              </Link>
              {shots.length > 1 && <div className={styles.variants} role="group" aria-label={name}>
                {shots.map(([label], i) => <button key={label} aria-pressed={shot === i}
                  onClick={() => setShot(i)}>{label}</button>)}
              </div>}
              <div className={styles.caption} aria-live="polite">
                <span>{version === '1.20.1' ? translate({message: '1.20.1 实机'}) : translate({message: '26.3 实机'})}</span>{text}
              </div>
            </div>
          </div>
        </section>
        <section className={styles.guide} aria-label={translate({message: '功能导航'})}>
          <h2>{translate({message: '按功能查阅'})}</h2>
          <div className={styles.sections}>
            {sections.map(([title, intro, links]) => <section key={title}>
              <h3>{title}</h3>
              <p>{intro}</p>
              <div>{links.map(([label, id]) => <Link key={id} to={'/' + id + '/'}>{label}</Link>)}</div>
            </section>)}
          </div>
        </section>
        <section className={styles.sponsors} aria-labelledby="sponsors">
          <h2 id="sponsors">{sponsorTitle}</h2>
          <p>{translate({message: '感谢以下朋友的慷慨捐赠！每笔捐赠同时支持 NeigeEngine、NeigeMobs、NeigeDungeon 和 NeigeAttribute 的开发与维护。'})}</p>
          <dl>
            {sponsors.map(([sponsor, amount]) => <div key={sponsor}>
              <dt>{sponsor}</dt>
              <dd>{translate({message: '{amount} 元'}, {amount: String(amount)})}</dd>
            </div>)}
          </dl>
          <Link className="button button--outline button--primary" href="https://ifdian.net/a/Neige">
            {translate({message: '在爱发电支持 Neige'})} <span aria-hidden="true">↗</span>
          </Link>
        </section>
      </main>
    </Layout>
  );
}
