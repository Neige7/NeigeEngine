import React, {useState} from 'react';
import Link from '@docusaurus/Link';
import Layout from '@theme/Layout';
import useDocusaurusContext from '@docusaurus/useDocusaurusContext';
import health from '../../images/health-damaged.png';
import nav from '../../images/navigation-style-open.png';
import furnace from '../../images/native-furnace.png';
import align from '../../images/image-map-drag.png';
import styles from './index.module.css';

const scenes = [
  ['首领血条', health, '总生命 200，剩余 181 时第 91 管显示一半', 'health-bars'],
  ['玩家导航', nav, '青色地线给出拐点，金色箭头指向行进方向', 'navigation'],
  ['原版熔炉', furnace, '保留熔炉菜单，由自定义界面显示槽位与进度', 'native-gui'],
  ['地图校准', align, '管理员对照地形，拖动图片并保存坐标偏移', 'image-map'],
];

const sections = [
  ['界面与交互', '用同一套组件搭建窗口、HUD 与世界投影。', [['组件字段','gui-schema'],['表单','gui-inputs'],['槽位','storage'],['世界投影','overlays']]],
  ['动作与输入', '把一次按键连接到动作、变量与服务端校验。', [['双端动作','actions-and-scripting'],['按键','key-sequences'],['表达式','expressions'],['事件','events']]],
  ['物品与实体', '按物品名称、组件、实体属性决定显示与玩法。', [['物品匹配','item-matching-audit'],['实体条件','entity-rules'],['模型','living-models'],['方块','custom-blocks']]],
  ['镜头与场景', '为一次技能组合运镜、粒子、声音和转场。', [['镜头','camera'],['粒子','particles'],['声音','world-media'],['屏幕特效','screenfx']]],
  ['世界与多人', '从一张主城地图开始，添加引导、区域与频道。', [['地图','map'],['导航','navigation'],['区域','regions'],['语音','voice']]],
  ['扩展开发', '接入玩家会话、事件、渲染资源与协议。', [['服务端 API','server-api'],['客户端扩展','extension-guide'],['协议','client-protocol'],['Codex','source-guide']]],
];

export default function Home() {
  const {siteConfig} = useDocusaurusContext();
  const [selected, select] = useState(0);
  const [name, image, text, page] = scenes[selected];
  return (
    <Layout title="使用手册" description="安装 NeigeEngine，为 Minecraft 服务器配置界面、模型、按键和地图，查阅双端 API 与实机示例。">
      <main>
        <section className={styles.hero}>
          <div className={styles.inner}>
            <div className={styles.copy}>
              <p className={styles.kicker}>MINECRAFT　/　双端引擎　·　v{siteConfig.customFields.version}</p>
              <h1>NeigeEngine</h1>
              <p>从第一个菜单到整座主城。用 YAML 描述界面和场景，用动作与脚本连接玩家和服务器。</p>
              <div className={styles.actions}>
                <Link to="/getting-started/">安装与启动 <span aria-hidden="true">→</span></Link>
                <Link to="/first-menu/">制作第一个菜单</Link>
              </div>
              <Link className={styles.versions} to="/compatibility-1201/">26.3 NeoForge　/　1.20.1 Forge 功能对照 ↗</Link>
              <div className={styles.community}>交流 QQ 群 <strong>1136761585</strong>　·　<Link to="/source-guide/">向自己的 Agent 提问</Link></div>
            </div>
            <div className={styles.preview}>
              <div className={styles.choices} role="group" aria-label="切换实机截图">
                {scenes.map(([label], i) => <button key={label} aria-pressed={selected === i}
                  onClick={() => select(i)}>{label}</button>)}
              </div>
              <Link to={'/' + page + '/'} aria-label={'查看' + name + '的配置'}>
                <img src={image} width="854" height="480" alt={text}/>
              </Link>
              <div className={styles.caption} aria-live="polite"><span>26.3 实机</span>{text}</div>
            </div>
          </div>
        </section>
        <section className={styles.guide} aria-label="功能导航">
          <h2>按功能查阅</h2>
          <div className={styles.sections}>
            {sections.map(([title, intro, links]) => <section key={title}>
              <h3>{title}</h3>
              <p>{intro}</p>
              <div>{links.map(([label, id]) => <Link key={id} to={'/' + id + '/'}>{label}</Link>)}</div>
            </section>)}
          </div>
        </section>
      </main>
    </Layout>
  );
}
