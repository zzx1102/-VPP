<template>
<!-- VPP-MODULE: 运营驾驶舱：ThreeMaps 风格大屏 -->
  <div class="screen-viewport" ref="boxRef">
    <div class="screen" :style="stageStyle" :class="{ full: isFull }">
      <div class="screen-bg">
        <div class="vignette"></div>
        <div class="bg-overlay"></div>
      </div>
      <div class="side-zs left-zs"></div>
      <div class="side-zs right-zs"></div>

      <header class="m-header">
        <div class="m-header-wrap">
          <div class="m-header-title">聚能云枢 · 虚拟电厂运营驾驶舱</div>
          <!-- 统一命名案例：全文只用「太原某商业综合体虚拟电厂」这一个场景 -->
          <div class="m-header-subtext">太原某商业综合体虚拟电厂 · 中央空调 / 储能 / 充电站 / 屋顶光伏</div>
        </div>
        <div class="m-header-left">
          <span class="status-dot" title="在线"></span>
          <span class="nav-item active">运营总览</span>
          <span class="nav-item" @click="goBackend('/resource/customer')">资源管理</span>
          <span class="nav-item" @click="goBackend('/control/plan')">调控管理</span>
        </div>
        <div class="m-header-right">
          <span class="clock">{{ nowText }}</span>
          <button class="fs-btn" @click="loadData">刷新</button>
          <button class="fs-btn" @click="toggleFull">{{ isFull ? '退出全屏' : '全屏' }}</button>
          <button class="fs-btn ghost" @click="goBackend('/resource/customer')">退出</button>
        </div>
      </header>

      <!-- P0 边界声明：演示口径说清楚，避免把仿真说成实测。关过一次本会话内不再出现 -->
      <div v-if="scopeTipVisible" class="scope-tip-wrap">
        <el-alert
          type="info"
          show-icon
          closable
          @close="closeScopeTip"
          title="演示说明：本系统的负荷与执行结果为仿真闭环；电价形态依据山西电力交易公开日统计生成，非现场出清数据；碳排放采用可配置的区域电网排放因子（当前 0.5703 tCO₂/MWh）做教学测算，可替换为地方公布值。"
        />
      </div>

      <main class="body">
        <section class="col left left-wrap">
          <div class="left-wrap-3d">
            <div class="panel rank-panel grow">
              <div class="p-hd">
                <span class="p-title">资源类型排行榜</span>
                <img class="p-zs" src="@/assets/threemaps/images/m-card/title-zs1.svg" alt="" />
                <div class="p-scan"><img src="@/assets/threemaps/images/m-card/saoguang.svg" alt="" /></div>
              </div>
              <div class="p-bd rank-bd">
                <div class="rank-tabs">
                  <button
                    v-for="t in rankTabs"
                    :key="t.key"
                    type="button"
                    class="rank-tab"
                    :class="{ on: rankCat === t.key }"
                    @click="rankCat = t.key"
                  >{{ t.label }}</button>
                </div>
                <div class="rank-hint">{{ currentRankMeta.hint }}</div>
                <div class="rank-subs">
                  <div v-for="s in currentRankMeta.subs" :key="s.name" class="rank-sub">
                    <em>{{ s.name }}</em>
                    <span>{{ s.desc }}</span>
                  </div>
                </div>
                <div class="rank-list" :class="{ 'is-more': rankListMore }" ref="rankListRef" @scroll.passive="syncRankFade">
                  <div
                    v-for="(row, idx) in rankRows"
                    :key="row.name + idx"
                    class="rank-row"
                    :class="{ on: activeSite === row.name }"
                    @click="selectSite(row.name, true)"
                  >
                    <i class="rank-no" :class="'r' + Math.min(idx + 1, 3)">{{ idx + 1 }}</i>
                    <div class="rank-main">
                      <div class="rank-name">
                        <b>{{ row.displayName || row.name }}</b>
                        <span class="rank-tag">{{ row.subLabel }}</span>
                      </div>
                      <div class="rank-bar"><i :style="{ width: row.barPct + '%' }"></i></div>
                    </div>
                    <div class="rank-val">
                      <strong>{{ row.scoreText }}</strong>
                      <small>{{ row.scoreUnit }}</small>
                    </div>
                  </div>
                  <div v-if="!rankRows.length" class="rank-empty">该类暂无户号资源</div>
                </div>
              </div>
            </div>

            <div class="panel grow" style="flex: 0 0 auto; height: 340px">
              <div class="p-hd">
                <span class="p-title">资源结构</span>
                <img class="p-zs" src="@/assets/threemaps/images/m-card/title-zs1.svg" alt="" />
                <div class="p-scan"><img src="@/assets/threemaps/images/m-card/saoguang.svg" alt="" /></div>
              </div>
              <div class="p-bd"><div ref="pieRef" class="chart"></div></div>
            </div>
          </div>
        </section>

        <section class="col center">
          <div class="top-count-card">
            <div class="count-card">
              <div class="count-card-left">
                <div class="count-card-icon icon-a"></div>
                <div class="count-card-title">
                  <div class="title-zh">累计调控电量</div>
                  <div class="title-en">TOTAL DISPATCH ENERGY</div>
                </div>
              </div>
              <div class="count-card-right">
                <div class="value">
                  <span v-for="(ch, i) in flopA" :key="'a'+i">{{ ch }}</span>
                </div>
                <div class="unit">kWh</div>
              </div>
            </div>
            <div class="count-card">
              <div class="count-card-left">
                <div class="count-card-icon icon-b"></div>
                <div class="count-card-title">
                  <div class="title-zh">累计净收益</div>
                  <div class="title-en">TOTAL NET REVENUE</div>
                </div>
              </div>
              <div class="count-card-right">
                <div class="value amber">
                  <span v-for="(ch, i) in flopB" :key="'b'+i">{{ ch }}</span>
                </div>
                <div class="unit">元</div>
              </div>
            </div>
          </div>

          <div class="kpi-strip">
            <div class="kpi-cell" v-for="k in kpiStrip" :key="k.label">
              <span>{{ k.label }}</span>
              <strong>{{ k.value }}<small>{{ k.unit }}</small></strong>
            </div>
          </div>

          <div class="map-panel">
            <div class="p-hd center-hd">
              <span class="p-title">山西聚合资源分布</span>
              <img class="p-zs" src="@/assets/threemaps/images/m-card/title-zs1.svg" alt="" />
              <div class="p-scan"><img src="@/assets/threemaps/images/m-card/saoguang.svg" alt="" /></div>
            </div>
            <div class="map-deco">
              <div class="map-radar"></div>
              <div class="map-grid"></div>
              <div class="map-scan-line"></div>
              <div class="map-glow map-glow-a"></div>
              <div class="map-glow map-glow-b"></div>
              <i class="map-corner map-corner-tl"></i>
              <i class="map-corner map-corner-tr"></i>
              <i class="map-corner map-corner-bl"></i>
              <i class="map-corner map-corner-br"></i>
            </div>
            <div ref="mapRef" class="map-chart"></div>
            <div class="map-legend">
              <div class="map-legend-title">资源类型</div>
              <div class="map-legend-row">
                <div v-for="item in mapLegendItems" :key="item.tag" class="map-legend-item">
                  <span
                    class="map-legend-dot"
                    :style="{ background: item.color, boxShadow: `0 0 8px ${item.color}` }"
                  ></span>
                  <span class="map-legend-text">{{ item.label }}</span>
                </div>
              </div>
            </div>
            <transition name="card-fade">
              <div
                class="site-card"
                v-if="activeCluster && cardVisible"
                :key="activeCluster.key"
                :style="cardStyle"
                @mouseenter="onCardMouseenter"
                @mouseleave="onCardMouseleave"
              >
                <button
                  v-if="cardPinned"
                  type="button"
                  class="sc-close"
                  title="关闭"
                  @click="closeClusterCard"
                >×</button>
                <div class="sc-pic sc-pic-cluster" :style="{ background: activeCluster.bg }">
                  <div class="sc-accent" :style="{ background: activeCluster.color }"></div>
                  <strong>{{ activeCluster.city }}</strong>
                  <span class="sc-meter">户号 <b>{{ activeCluster.count }}</b> 个</span>
                  <span class="sc-cap">聚合容量 <b>{{ activeCluster.aggMw.toFixed(2) }}</b> MW</span>
                  <div v-if="activeCluster.typeTags?.length" class="sc-type-pills">
                    <span
                      v-for="tag in activeCluster.typeTags"
                      :key="tag"
                      class="sc-type-pill"
                    >{{ tag }}</span>
                  </div>
                </div>
                <div class="sc-cluster-list">
                  <div
                    v-for="s in activeCluster.sites"
                    :key="s.name"
                    class="sc-cluster-item"
                    :class="{ on: activeSite === s.name }"
                    @click="selectSite(s.name, true)"
                  >
                    <i class="sc-type-badge" :style="typeBadgeStyle(s.tag)">{{ s.short }}</i>
                    <b>{{ s.name }}</b>
                    <span>{{ s.subLabel }}</span>
                    <em>{{ (s.aggMw || 0).toFixed(2) }} MW</em>
                  </div>
                </div>
              </div>
            </transition>
          </div>
        </section>

        <section class="col right right-wrap">
          <div class="right-wrap-3d">
            <div class="panel">
              <div class="p-hd">
                <span class="p-title">平台说明</span>
                <img class="p-zs" src="@/assets/threemaps/images/m-card/title-zs1.svg" alt="" />
                <div class="p-scan"><img src="@/assets/threemaps/images/m-card/saoguang.svg" alt="" /></div>
              </div>
              <div class="p-bd">
                <div class="intro">
                  <div class="intro-pic"><span>VPP</span></div>
                  <p>
                    聚合可调负荷、光伏、储能与充电设施，支持能力申报、调控执行与收益测算。
                    本页汇总：聚合容量、今日计划、执行成功率、累计调控电量与净收益。
                  </p>
                </div>
              </div>
            </div>

            <div class="panel grow">
              <div class="p-hd">
                <span class="p-title">聚合容量趋势</span>
                <img class="p-zs" src="@/assets/threemaps/images/m-card/title-zs1.svg" alt="" />
                <div class="p-scan"><img src="@/assets/threemaps/images/m-card/saoguang.svg" alt="" /></div>
              </div>
              <div class="p-bd"><div ref="capRef" class="chart"></div></div>
            </div>

            <div class="panel" style="margin-top: -10px">
              <div class="p-hd">
                <span class="p-title">调控执行进度</span>
                <img class="p-zs" src="@/assets/threemaps/images/m-card/title-zs1.svg" alt="" />
                <div class="p-scan"><img src="@/assets/threemaps/images/m-card/saoguang.svg" alt="" /></div>
              </div>
              <div class="p-bd">
                <div class="progress-list">
                  <div class="pg" v-for="p in progresses" :key="p.name">
                    <div class="pg-top">
                      <span>{{ p.name }}</span>
                      <em>{{ p.pct }}%</em>
                    </div>
                    <div class="pg-track">
                      <div class="pg-fill" :style="{ width: p.pct + '%' }"><i></i></div>
                      <div class="pg-seg"></div>
                    </div>
                  </div>
                </div>
              </div>
            </div>

            <div class="panel">
              <div class="p-hd">
                <span class="p-title">综合效益</span>
                <img class="p-zs" src="@/assets/threemaps/images/m-card/title-zs1.svg" alt="" />
                <div class="p-scan"><img src="@/assets/threemaps/images/m-card/saoguang.svg" alt="" /></div>
              </div>
              <div class="p-bd">
                <div class="benefit benefit-list">
                  <div class="b-item" v-for="b in benefits" :key="b.name">
                    <div class="b-icon" :class="b.icon"><span></span></div>
                    <div class="b-txt">
                      <span>{{ b.name }}</span>
                      <strong>{{ b.value }}<small>{{ b.unit }}</small></strong>
                    </div>
                    <div class="b-bar"><i :style="{ width: b.bar }"></i></div>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </section>
      </main>

      <footer class="bottom-tray">
        <div class="bottom-tray-arrow">
          <img src="@/assets/threemaps/images/bottom-menu-arrow-big.svg" alt="" />
          <img src="@/assets/threemaps/images/bottom-menu-arrow-small.svg" alt="" />
        </div>
        <div class="ticker-track">
          <div class="ticker-run">
            <span v-for="(t, i) in tickers" :key="'a'+i">{{ t }}</span>
            <span v-for="(t, i) in tickers" :key="'b'+i">{{ t }}</span>
          </div>
        </div>
        <div class="bottom-tray-arrow is-reverse">
          <img src="@/assets/threemaps/images/bottom-menu-arrow-big.svg" alt="" />
          <img src="@/assets/threemaps/images/bottom-menu-arrow-small.svg" alt="" />
        </div>
      </footer>
    </div>
  </div>
</template>


<script setup name="Cockpit">
/** 运营驾驶舱：ThreeMaps 风格大屏 */
import * as echarts from 'echarts'
import { getCockpitSummary } from '@/api/vpp/cockpit'
import useTagsViewStore from '@/store/modules/tagsView'

const router = useRouter()
const boxRef = ref(null)
const pieRef = ref(null)
const mapRef = ref(null)
const capRef = ref(null)
const rankListRef = ref(null)
/** 排行榜还有未显示的行时置 true，用底部渐隐提示"还能往下滚" */
const rankListMore = ref(false)

let pieChart, mapChart, capChart
let timer = null
const nowText = ref('')
const isFull = ref(false)

/** 演示口径提示的存储键：关掉后在本次会话内不再出现，避免反复遮挡演示画面 */
const SCOPE_TIP_KEY = 'vpp.cockpit.scopeTipClosed'
const scopeTipVisible = ref(readScopeTip())
function readScopeTip() {
  try { return sessionStorage.getItem(SCOPE_TIP_KEY) !== '1' } catch (e) { return true }
}
function closeScopeTip() {
  scopeTipVisible.value = false
  try { sessionStorage.setItem(SCOPE_TIP_KEY, '1') } catch (e) { /* 隐私模式下忽略 */ }
}
const activeSite = ref('工业负荷')
const activeCluster = ref(null)
const cityClusters = ref([])
const cardVisible = ref(false)
const cardPinned = ref(false)
const cardHover = ref(false)
const cardPos = ref({ left: 420, top: 120 })
const stageStyle = ref({})
const DESIGN_W = 1920
const DESIGN_H = 1080
const CARD_W = 280
const CARD_H = 210
const rankCat = ref('LOAD')

const rankTabs = [
  { key: 'LOAD', label: '负荷资源' },
  { key: 'GEN', label: '电源资源' },
  { key: 'ESS', label: '储能资源' },
  { key: 'COMPOSITE', label: '复合聚合' }
]

const rankMeta = {
  LOAD: {
    hint: '按户号类型「负荷资源」展示；可调潜力分层：刚性 / 柔性可调 / 可中断。',
    subs: [
      { name: '刚性负荷', desc: '可调空间极小，不允许随意关停' },
      { name: '柔性可调负荷', desc: '具备一定可调潜力' },
      { name: '可中断负荷', desc: '紧急工况可全切大功率，获取补贴' }
    ]
  },
  GEN: {
    hint: '按户号类型「电源资源」展示；间歇式只能降出力，可控分布式可上下调并支持启停。',
    subs: [
      { name: '间歇式分布式电源', desc: '出力由自然资源决定，只能降出力、无法人为增发' },
      { name: '可控分布式电源', desc: '燃料驱动，出力人为可控，支持启停' }
    ]
  },
  ESS: {
    hint: '按户号类型「储能资源」展示；充电等效负荷、放电等效电源分别申报。',
    subs: [
      { name: '充电状态', desc: '等效负荷，走负荷侧申报' },
      { name: '放电状态', desc: '等效电源，走电源侧申报' }
    ]
  },
  COMPOSITE: {
    hint: '按户号资源类型「聚合资源 / 复合聚合」展示；多类资源打包后的统一申报与结算出口。',
    subs: [
      { name: '复合聚合单元', desc: '多类资源统一申报 / 统一结算出口' }
    ]
  }
}

const currentRankMeta = computed(() => rankMeta[rankCat.value] || rankMeta.LOAD)

const cardStyle = computed(() => ({
  left: cardPos.value.left + 'px',
  top: cardPos.value.top + 'px',
  right: 'auto'
}))

const flopA = ref(['0', '0', '0', '0', '0', '0'])
const flopB = ref(['0', '0', '0', '0', '0', '0'])
const aggMw = ref('3.60')
const planCnt = ref(12)
const okRate = ref(96)

const tickers = ref([
  '工业负荷 18:00–21:00 可调窗口开启，申报 1.25 MW',
  '分布式光伏今日发电完成率 92%，并网正常',
  '储能电站 SOC 68%，可支撑约 45 分钟快速响应',
  '充电设施有序充电执行中，响应率 94%',
  '本月净收益较上月回升，详情见收益测算模块'
])

const typeMeta = {
  LOAD: { label: '负荷资源', short: '负', bg: 'linear-gradient(145deg,#0a2a48 0%,#1a6fa8 55%,#164a8a 100%)' },
  PV: { label: '电源资源', short: '光', bg: 'linear-gradient(145deg,#0a3a36 0%,#1aa8a0 55%,#0f6b60 100%)' },
  STORAGE: { label: '储能资源', short: '储', bg: 'linear-gradient(145deg,#0d2a28 0%,#2a8f6e 55%,#1a5c48 100%)' },
  CHARGE: { label: '复合聚合', short: '聚', bg: 'linear-gradient(145deg,#0a3d32 0%,#2f9f78 55%,#0f5f48 100%)' }
}

const cityCoords = {
  '太原': [112.55, 37.87],
  '大同': [113.30, 40.09],
  '阳泉': [113.58, 37.86],
  '长治': [113.12, 36.20],
  '晋城': [112.85, 35.50],
  '朔州': [112.43, 39.33],
  '晋中': [112.74, 37.69],
  '运城': [111.00, 35.03],
  '忻州': [112.73, 38.42],
  '临汾': [111.52, 36.09],
  '吕梁': [111.13, 37.52]
}

const fallbackSites = [
  {
    name: '工业负荷', short: '负', tag: 'LOAD', category: 'LOAD',
    subLabel: '柔性可调负荷', desc: '工商业可调负荷集群',
    coord: [112.55, 37.87], size: 28, aggMw: 0, downMw: 0, upMw: 0, score: 0,
    bg: typeMeta.LOAD.bg,
    metrics: [
      { k: '可调容量', v: '-' }, { k: '聚合容量', v: '-' },
      { k: '户号', v: '-' }, { k: '最大下调', v: '-' },
      { k: '地址', v: '-' }, { k: '资源类型', v: '负荷' }
    ]
  }
]

const sites = ref([...fallbackSites])
const siteCoords = reactive({})

let clusterByKey = {}
let hideCardTimer = null

const clusterTypeColors = {
  LOAD: '#1ec8ff',
  PV: '#3dff9a',
  STORAGE: '#3cb889',
  CHARGE: '#f5c542'
}

const clusterTypeBgs = {
  LOAD: typeMeta.LOAD.bg,
  PV: typeMeta.PV.bg,
  STORAGE: typeMeta.STORAGE.bg,
  CHARGE: typeMeta.CHARGE.bg
}

const mapLegendItems = Object.keys(clusterTypeColors).map(tag => ({
  tag,
  label: typeMeta[tag]?.label || tag,
  color: clusterTypeColors[tag]
}))

function hexAlpha(hex, alpha) {
  const h = String(hex || '').replace('#', '')
  if (h.length < 6) return `rgba(30, 200, 255, ${alpha})`
  const r = parseInt(h.slice(0, 2), 16)
  const g = parseInt(h.slice(2, 4), 16)
  const b = parseInt(h.slice(4, 6), 16)
  return `rgba(${r}, ${g}, ${b}, ${alpha})`
}

function typeBadgeStyle(tag) {
  const color = clusterTypeColors[tag] || clusterTypeColors.LOAD
  return {
    background: hexAlpha(color, 0.14),
    borderColor: hexAlpha(color, 0.42),
    color,
    boxShadow: `0 0 8px ${hexAlpha(color, 0.28)}`
  }
}

function dominantClusterTag(sites) {
  const counts = {}
  ;(sites || []).forEach(s => {
    counts[s.tag] = (counts[s.tag] || 0) + 1
  })
  return Object.entries(counts).sort((a, b) => b[1] - a[1])[0]?.[0] || 'LOAD'
}

function buildTypeTags(sites) {
  const seen = new Set()
  const labels = []
  ;(sites || []).forEach(s => {
    const label = typeMeta[s.tag]?.label || s.tag
    if (!seen.has(label)) {
      seen.add(label)
      labels.push(label)
    }
  })
  return labels
}

// 仅调整标签方位，不移动点位坐标
// offset 是城市名标签相对坐标点的像素偏移。太原 / 晋中在地图上只差 0.19° 经度、
// 0.18° 纬度，投影后两个标签中心只隔 19px（字号 13、行高 15），几乎贴成一个
// 两行方块，读起来像"太原晋中"一个地名。上推下压 8+10px 拉开到 37px。
// labelPos 是给聚合点的 label 用的（当前 series 里 label 未开，留着备用）。
const cityLabelLayout = {
  '太原': { labelPos: 'top', offset: [0, -8] },
  '阳泉': { labelPos: 'right' },
  '晋中': { labelPos: 'left', offset: [0, 10] },
  '忻州': { labelPos: 'top' },
  '吕梁': { labelPos: 'left' }
}

function regionAreaColor(city, has, t, idx) {
  const shift = (idx % 4) * 5
  if (has) {
    return {
      type: 'radial', x: 0.45, y: 0.38, r: 0.92,
      colorStops: [
        { offset: 0, color: `rgba(${56 + Math.round(t * 18)}, ${150 + Math.round(t * 28)}, ${228 + Math.round(t * 12)}, 0.88)` },
        { offset: 0.65, color: `rgba(${32 + Math.round(t * 12)}, ${98 + Math.round(t * 20)}, ${168 + Math.round(t * 10)}, 0.78)` },
        { offset: 1, color: 'rgba(18, 62, 118, 0.72)' }
      ]
    }
  }
  return {
    type: 'radial', x: 0.45, y: 0.4, r: 0.9,
    colorStops: [
      { offset: 0, color: `rgba(${36 + shift}, ${112 + shift}, ${188 + shift}, 0.76)` },
      { offset: 0.6, color: `rgba(${26 + shift}, ${82 + shift}, ${148 + shift}, 0.7)` },
      { offset: 1, color: 'rgba(16, 52, 98, 0.64)' }
    ]
  }
}

const MAP_HUB_CITY = '太原'

function buildCityLabelNodes() {
  return Object.keys(cityCoords).map(city => {
    const off = cityLabelLayout[city]?.offset
    return {
      name: city,
      value: [...cityCoords[city]],
      // 逐点覆盖 label 配置，只带 offset；位置仍走 series 的 position: 'inside'
      ...(off ? { label: { offset: off } } : {})
    }
  })
}

/** 相邻地市之间的淡色辅助连线，填充底图层次 */
function buildRegionMeshLines() {
  const cities = Object.keys(cityCoords)
  const lines = []
  for (let i = 0; i < cities.length; i++) {
    for (let j = i + 1; j < cities.length; j++) {
      const a = cityCoords[cities[i]]
      const b = cityCoords[cities[j]]
      const d = Math.hypot(a[0] - b[0], a[1] - b[1])
      if (d < 1.65) {
        lines.push({ coords: [a, b] })
      }
    }
  }
  return lines
}

/** 以太原为枢纽，向有资源的地市发射淡粒子流线 */
function buildHubFlowLines(clusters) {
  const hub = cityCoords[MAP_HUB_CITY]
  if (!hub) return []
  return (clusters || [])
    .filter(c => c.city !== MAP_HUB_CITY)
    .map(c => {
      const target = cityCoords[c.city] || c.coord
      const dx = target[0] - hub[0]
      const dy = target[1] - hub[1]
      const sign = dx >= 0 ? 1 : -1
      return {
        coords: [hub, target],
        lineStyle: {
          curveness: Math.min(0.26, Math.max(0.1, 0.14 + Math.abs(dy) * 0.012 * sign))
        }
      }
    })
}

function buildMapRegionStyles(clusters) {
  const aggByCity = {}
  let maxAgg = 0.001
  ;(clusters || []).forEach(c => {
    aggByCity[c.city] = c.aggMw
    maxAgg = Math.max(maxAgg, c.aggMw)
  })
  return Object.keys(cityCoords).map((city, idx) => {
    const agg = aggByCity[city] || 0
    const has = agg > 0
    const t = has ? agg / maxAgg : 0
    return {
      name: `${city}市`,
      itemStyle: {
        areaColor: regionAreaColor(city, has, t, idx),
        borderColor: has ? `rgba(100, 240, 255, ${0.45 + t * 0.2})` : 'rgba(64, 210, 255, 0.34)',
        borderWidth: has ? 1.1 : 0.9
      },
      emphasis: {
        itemStyle: {
          areaColor: 'rgba(48, 220, 255, 0.34)',
          borderColor: 'rgba(120, 240, 255, 0.75)',
          borderWidth: 1.2
        }
      }
    }
  })
}

// 全局序号计数器：同一城市多个户号按出现顺序在基点周围错开，避免完全重叠
const _cityIndex = {}
function resolveCityFromText(text) {
  for (const city of Object.keys(cityCoords)) {
    if (text.includes(city)) return city
  }
  return null
}

function resolveCity(meter) {
  const addr = (meter.address || '') + (meter.meterName || '')
  return resolveCityFromText(addr) || '其他'
}

function buildCityClusters(list) {
  const groups = {}
  ;(list || []).forEach(s => {
    const city = s.city || '其他'
    if (!groups[city]) groups[city] = []
    groups[city].push(s)
  })
  return Object.entries(groups).map(([city, sites]) => {
    const sorted = [...sites].sort((a, b) => (b.score || 0) - (a.score || 0))
    const base = cityCoords[city]
    const coord = base
      ? [...base]
      : [
        sorted.reduce((sum, s) => sum + s.coord[0], 0) / sorted.length,
        sorted.reduce((sum, s) => sum + s.coord[1], 0) / sorted.length
      ]
    const aggMw = sorted.reduce((sum, s) => sum + (s.aggMw || 0), 0)
    const count = sorted.length
    const dominantTag = dominantClusterTag(sorted)
    return {
      key: `cluster:${city}`,
      city,
      name: `${city} · ${count}`,
      coord,
      count,
      sites: sorted,
      aggMw,
      dominantTag,
      color: clusterTypeColors[dominantTag] || clusterTypeColors.LOAD,
      bg: clusterTypeBgs[dominantTag] || clusterTypeBgs.LOAD,
      typeTags: buildTypeTags(sorted),
      labelPos: cityLabelLayout[city]?.labelPos || (coord[0] > 113.2 ? 'left' : 'right'),
      size: Math.max(18, Math.min(40, aggMw * 14 + count * 5 + 14))
    }
  }).sort((a, b) => b.count - a.count || b.aggMw - a.aggMw)
}

function _nextCityOffset(city, stepDeg = 0.18) {
  const i = (_cityIndex[city] = (_cityIndex[city] || 0) + 1)
  // 行列散布：以 0.18° ≈ ~20km 为一个网格
  const ring = Math.floor((i - 1) / 8)        // 第几圈
  const slot = (i - 1) % 8                     // 圈内第几个
  const ang = (slot / 8) * Math.PI * 2
  const r = (ring + 1) * stepDeg
  return [Math.cos(ang) * r, Math.sin(ang) * r]
}

function resolveCoord(meter) {
  const meterId = Number(meter.meterId || 0)
  // 优先按 meterId 哈希散布（同 meterId 永远同坐标，避免刷新跳动）
  const hashOffset = [
    ((meterId * 9301 + 49297) % 233280) / 233280 - 0.5,   // -0.5 ~ 0.5
    ((meterId * 36741 + 12791) % 233280) / 233280 - 0.5
  ]

  const addr = (meter.address || '') + (meter.meterName || '')
  for (const [city, xy] of Object.entries(cityCoords)) {
    if (addr.includes(city)) {
      // 第一个命中城市的站点（按 meterId 升序）保留基点，其余加偏移
      // 用 meterId 是否含特定位判断是否首位：取该城市 meterId 最小的保持原坐标
      const dxy = _nextCityOffset(city)
      // 第一位偏移归零
      const off = (_cityIndex[city] === 1) ? [0, 0] : dxy
      return [+(xy[0] + off[0]).toFixed(4), +(xy[1] + off[1]).toFixed(4)]
    }
  }
  // 未识别城市：先按 meterId 哈希散到山西中部附近，再加一个 meterId 衍生的小偏移
  const base = [112.5 + hashOffset[0] * 2.2, 37.0 + hashOffset[1] * 2.0]
  return [+(base[0]).toFixed(4), +(base[1]).toFixed(4)]
}

function classifyLoadSub(agg, down) {
  const ratio = agg > 1e-6 ? down / agg : 0
  if (ratio < 0.08 || down < 0.05) return { key: 'rigid', label: '刚性负荷' }
  if (ratio >= 0.45 || down >= 0.8) return { key: 'interrupt', label: '可中断负荷' }
  return { key: 'flex', label: '柔性可调负荷' }
}

function siteCategory(tag) {
  if (tag === 'PV') return 'GEN'
  if (tag === 'STORAGE') return 'ESS'
  if (tag === 'CHARGE') return 'COMPOSITE'
  if (tag === 'LOAD') return 'LOAD'
  return 'LOAD'
}

function buildSitesFromMeters(meters) {
  Object.keys(_cityIndex).forEach(k => delete _cityIndex[k])
  const list = (meters || []).map((m, idx) => {
    const meta = typeMeta[m.resourceType] || typeMeta.LOAD
    const city = resolveCity(m)
    const coord = resolveCoord(m)
    const agg = Number(m.aggregateMw || m.ratedMw || 0)
    const down = Number(m.maxDownMw || 0)
    const up = Number(m.maxUpMw || 0)
    const tag = m.resourceType || 'LOAD'
    let sub = { key: 'flex', label: meta.label }
    if (tag === 'LOAD') sub = classifyLoadSub(agg, down)
    else if (tag === 'CHARGE') sub = { key: 'composite', label: '复合聚合' }
    else if (tag === 'PV') sub = { key: 'intermittent', label: '间歇式分布式电源' }
    else if (tag === 'STORAGE') sub = { key: 'ess', label: down >= up ? '放电优先' : '充电优先' }
    return {
      name: m.meterName || m.meterNo || ('资源' + (idx + 1)),
      short: meta.short,
      tag,
      category: siteCategory(tag),
      subKey: sub.key,
      subLabel: sub.label,
      customerName: m.customerName || '',
      city,
      desc: (m.customerName || '') + ' · ' + (m.address || meta.label),
      coord,
      size: Math.max(12, Math.min(32, agg * 18 + 10)),
      bg: meta.bg,
      meterId: m.meterId,
      aggMw: agg,
      downMw: down,
      upMw: up,
      score: Math.max(agg, down, up),
      metrics: [
        { k: '聚合容量', v: agg.toFixed(3) + ' MW' },
        { k: '最大下调', v: down.toFixed(3) + ' MW' },
        { k: '最大上调', v: up.toFixed(3) + ' MW' },
        { k: '户号编码', v: m.meterNo || '-' },
        { k: '地址', v: m.address || '-' },
        { k: '资源类型', v: meta.label },
        { k: '分层标签', v: sub.label }
      ]
    }
  })
  return list.length ? list : [...fallbackSites]
}

const rankRows = computed(() => {
  const cat = rankCat.value
  // 四个 Tab 均按户号资源类型筛选：LOAD / PV / STORAGE / CHARGE
  const rows = sites.value
    .filter(s => s.category === cat || (!s.category && siteCategory(s.tag) === cat))
    .map(s => ({
      name: s.name,
      displayName: s.name,
      subLabel: s.subLabel || typeMeta[s.tag]?.label || s.tag,
      score: Number(s.score != null ? s.score : Math.max(s.aggMw || 0, s.downMw || 0))
    }))
  rows.sort((a, b) => b.score - a.score)
  const max = rows[0]?.score || 1
  return rows.map(r => ({
    name: r.name,
    displayName: r.displayName || r.name,
    subLabel: r.subLabel,
    scoreText: r.score.toFixed(2),
    scoreUnit: 'MW',
    barPct: Math.max(6, Math.round((r.score / max) * 100))
  }))
})

/** 排行榜溢出检测：底部渐隐只在"确实还有没显示的行"时出现，
    否则数据刚好放下时最后一行也会被压暗 */
function syncRankFade() {
  const el = rankListRef.value
  if (!el) return
  rankListMore.value = el.scrollHeight - el.clientHeight - el.scrollTop > 4
}
watch(rankRows, () => nextTick(syncRankFade), { flush: 'post' })

function syncClusterCoords(clusters) {
  Object.keys(siteCoords).forEach(k => delete siteCoords[k])
  ;(clusters || []).forEach(c => {
    if (c.coord) siteCoords[c.key] = c.coord
  })
}

const progresses = ref([
  { name: '今日调控完成率', pct: 72 },
  { name: '申报响应达成率', pct: 86 }
])

const benefits = ref([
  { name: '节约标煤', value: '128.6', unit: '吨', icon: 'i1', bar: '78%' },
  { name: '减排二氧化碳', value: '336.2', unit: '吨', icon: 'i2', bar: '86%' },
  { name: '削峰填谷电量', value: '45.8', unit: '万kWh', icon: 'i3', bar: '64%' },
  { name: '等效绿电占比', value: '31.4', unit: '%', icon: 'i4', bar: '52%' }
])

const kpiStrip = ref([
  { label: '在线户号', value: '-', unit: '个' },
  { label: '聚合容量', value: '-', unit: 'MW' },
  { label: '今日削减', value: '-', unit: '千kWh' },
  { label: '执行成功率', value: '-', unit: '%' }
])

const typeMap = { LOAD: '负荷资源', PV: '电源资源', STORAGE: '储能资源', CHARGE: '复合聚合' }

function animateFlop(target, refDigits) {
  const end = Math.max(0, Math.floor(Number(target) || 0))
  const start = Math.max(0, end - Math.floor(end * 0.18))
  const duration = 900
  const t0 = performance.now()
  function step(now) {
    const p = Math.min(1, (now - t0) / duration)
    const ease = 1 - Math.pow(1 - p, 3)
    const cur = Math.round(start + (end - start) * ease)
    refDigits.value = pad6(cur)
    if (p < 1) requestAnimationFrame(step)
  }
  requestAnimationFrame(step)
}

function disposeCharts() {
  ;[pieChart, mapChart, capChart].forEach(c => {
    try { if (c) c.dispose() } catch (e) { /* ignore dispose errors */ }
  })
  pieChart = mapChart = capChart = null
}

function goBackend(path) {
  if (document.fullscreenElement) {
    document.exitFullscreen().catch(() => {})
  }
  disposeCharts()
  // 大屏页不参与 keep-alive，避免切走后残留状态挡住业务页
  try {
    useTagsViewStore().delCachedView({ name: 'Cockpit', path: '/cockpit' })
  } catch (e) { /* ignore */ }
  nextTick(() => {
    router.push(path).catch(() => {
      window.location.assign(path)
    })
  })
}

function updateStage() {
  const w = window.innerWidth
  const h = window.innerHeight
  const s = Math.min(w / DESIGN_W, h / DESIGN_H)
  stageStyle.value = {
    width: DESIGN_W + 'px',
    height: DESIGN_H + 'px',
    transform: `scale(${s})`,
    left: `${(w - DESIGN_W * s) / 2}px`,
    top: `${(h - DESIGN_H * s) / 2}px`
  }
  nextTick(() => onResize())
}

function pad6(n) {
  return String(Math.max(0, Math.floor(Number(n) || 0))).padStart(6, '0').slice(-6).split('')
}

function findClusterBySite(siteName) {
  const site = sites.value.find(s => s.name === siteName)
  if (!site) return null
  const key = `cluster:${site.city}`
  if (clusterByKey[key]) return clusterByKey[key]
  return cityClusters.value.find(c => c.city === site.city) || null
}

function highlightCluster(clusterKey) {
  if (!mapChart) return
  mapChart.dispatchAction({ type: 'downplay', seriesIndex: 4 })
  if (clusterKey) {
    mapChart.dispatchAction({ type: 'highlight', seriesIndex: 4, name: clusterKey })
  }
}

function selectSite(name, pinCard = false) {
  activeSite.value = name
  const cluster = findClusterBySite(name)
  if (!cluster) return
  activeCluster.value = cluster
  cardVisible.value = true
  if (pinCard) cardPinned.value = true
  nextTick(() => {
    positionCardNear(cluster.key)
    highlightCluster(cluster.key)
  })
}

function positionCardNear(name, eventPixel) {
  const panel = mapRef.value && mapRef.value.parentElement
  if (!panel) return
  const panelW = panel.clientWidth
  const panelH = panel.clientHeight
  const chartLeft = 8
  const chartTop = 42

  let px = panelW * 0.55
  let py = panelH * 0.35

  if (eventPixel && eventPixel.length === 2) {
    px = eventPixel[0] + chartLeft
    py = eventPixel[1] + chartTop
  } else if (mapChart) {
    let p = null
    if (siteCoords[name]) {
      try { p = mapChart.convertToPixel({ geoIndex: 0 }, siteCoords[name]) } catch (e) { /* ignore */ }
    }
    if ((!p || p.length < 2) && echarts.getMap && !echarts.getMap('shanxi')) {
      const pct = { 工业负荷: [52, 42], 分布式光伏: [62, 62], 储能电站: [58, 18], 充电设施: [32, 78] }
      const pt = pct[name]
      if (pt) {
        px = chartLeft + (pt[0] / 100) * (panelW - 16)
        py = chartTop + (pt[1] / 100) * (panelH - 50)
      }
    } else if (p && p.length === 2) {
      px = p[0] + chartLeft
      py = p[1] + chartTop
    }
  }

  let left = px + 18
  let top = py - 40
  if (left + CARD_W > panelW - 12) left = px - CARD_W - 18
  if (left < 12) left = 12
  if (top < 48) top = 48
  if (top + CARD_H > panelH - 12) top = panelH - CARD_H - 12

  cardPos.value = { left: Math.round(left), top: Math.round(top) }
}

function tick() {
  const d = new Date()
  const pad = n => String(n).padStart(2, '0')
  const week = ['日', '一', '二', '三', '四', '五', '六'][d.getDay()]
  nowText.value = `${d.getFullYear()}年${pad(d.getMonth() + 1)}月${pad(d.getDate())}日 星期${week} ${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())}`
}

function axisStyle() {
  return {
    axisLabel: { color: 'rgba(158,203,255,.85)', fontSize: 13 },
    axisLine: { lineStyle: { color: 'rgba(40,120,200,.45)' } },
    splitLine: { lineStyle: { color: 'rgba(40,100,170,.18)', type: 'dashed' } }
  }
}

function grad(colorStart, colorEnd) {
  return new echarts.graphic.LinearGradient(0, 0, 0, 1, [
    { offset: 0, color: colorStart },
    { offset: 1, color: colorEnd }
  ])
}

function initCharts() {
  if (!pieChart && pieRef.value) pieChart = echarts.init(pieRef.value)
  if (!mapChart && mapRef.value) mapChart = echarts.init(mapRef.value)
  if (!capChart && capRef.value) capChart = echarts.init(capRef.value)
}

function num(v, d = 0) {
  const n = Number(v)
  return Number.isFinite(n) ? n : d
}

function renderCharts(payload) {
  initCharts()
  const types = payload?.resourceTypes || []
  const todayLoad = payload?.todayLoad || []
  const controlTrend = payload?.controlTrend || []
  const revenueTrend = payload?.revenueTrend || []

  const pieData = (types && types.length)
    ? types.map(i => ({ name: typeMap[i.name] || i.name, value: num(i.aggregateMw || i.value, 1) }))
    : [{ name: '暂无资源', value: 1 }]
  if (pieChart) pieChart.setOption({
    color: ['#1ec8ff', '#3dff9a', '#3cb889', '#f5c542'],
    tooltip: { trigger: 'item', backgroundColor: 'rgba(4,20,45,.92)', borderColor: '#1ec8ff', textStyle: { color: '#d7ecff', fontSize: 14 } },
    series: [{
      type: 'pie',
      // 半径从 ['60%','88%'] 收到 ['54%','74%']：
      // 面板内宽只有 ~367px，88% 时环半径 127，加上引线(6+8)和"复合聚合"四个字
      // （13px 约 52px 宽）共需 193px，而半宽只有 183 —— ECharts 会把标签截成
      // "复…" / "7.…"。收小后左右各留 ~19px 余量，四个标签都能完整显示。
      radius: ['54%', '74%'],
      center: ['50%', '50%'],
      padAngle: 3,
      label: {
        color: '#c5e3ff',
        formatter: '{b|{b}}\n{d|{d}%}',
        rich: { b: { fontSize: 12, lineHeight: 16, color: '#9ecbff' }, d: { fontSize: 13, lineHeight: 17, color: '#fff', fontWeight: 700 } }
      },
      labelLine: { length: 5, length2: 7, lineStyle: { color: 'rgba(30,180,255,.45)' } },
      data: pieData,
      itemStyle: {
        borderColor: '#041428',
        borderWidth: 3,
        shadowBlur: 12,
        shadowColor: 'rgba(30,200,255,.25)'
      },
      emphasis: { scale: true, scaleSize: 6 }
    }],
    graphic: [{
      type: 'group',
      left: 'center',
      top: '45%',
      children: [
        { type: 'text', style: { text: '资源', fill: '#8fc3ef', fontSize: 14, textAlign: 'center' }, left: 'center' },
        { type: 'text', style: { text: '结构', fill: '#e8f6ff', fontSize: 16, fontWeight: 700, textAlign: 'center' }, top: 14, left: 'center' }
      ]
    }]
  }, true)

  // capacity / load trend: prefer todayLoad 96 points sampled, else control/revenue trend
  let xLabels = []
  let seriesA = []
  let seriesB = []
  let legend = ['聚合基线', '实际负荷']
  if (todayLoad.length) {
    const step = Math.max(1, Math.floor(todayLoad.length / 12))
    for (let i = 0; i < todayLoad.length; i += step) {
      const p = todayLoad[i]
      const idx = Number(p.pointIndex != null ? p.pointIndex : i)
      const h = Math.floor(idx / 4)
      const m = (idx % 4) * 15
      xLabels.push(String(h).padStart(2, '0') + ':' + String(m).padStart(2, '0'))
      seriesA.push(num(p.baselineMw))
      seriesB.push(num(p.actualMw))
    }
  } else if (controlTrend.length || revenueTrend.length) {
    legend = ['目标下调', '实际下调']
    const map = {}
    controlTrend.forEach(r => { map[r.label] = { a: num(r.targetMw), b: num(r.execMw) } })
    revenueTrend.forEach(r => {
      if (!map[r.label]) map[r.label] = { a: 0, b: 0 }
    })
    xLabels = Object.keys(map)
    seriesA = xLabels.map(k => map[k].a)
    seriesB = xLabels.map(k => map[k].b)
  } else {
    xLabels = ['暂无']
    seriesA = [0]
    seriesB = [0]
  }

  if (capChart) capChart.setOption({
    tooltip: { trigger: 'axis', backgroundColor: 'rgba(4,20,45,.92)', borderColor: '#1ec8ff', textStyle: { color: '#d7ecff', fontSize: 14 } },
    legend: { data: legend, top: 0, right: 0, textStyle: { color: '#8fc3ef', fontSize: 13 }, itemWidth: 10, itemHeight: 2, icon: 'rect' },
    grid: { left: 34, right: 8, top: 28, bottom: 22 },
    xAxis: { type: 'category', data: xLabels, boundaryGap: false, ...axisStyle() },
    yAxis: { type: 'value', ...axisStyle(), splitNumber: 4 },
    series: [
      {
        name: legend[0], type: 'line', smooth: 0.4, symbol: 'circle', symbolSize: 5,
        data: seriesA,
        lineStyle: { width: 2, color: '#1ec8ff', shadowColor: 'rgba(30,200,255,.7)', shadowBlur: 10 },
        itemStyle: { color: '#1ec8ff', borderColor: '#fff', borderWidth: 1 },
        areaStyle: {
          color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
            { offset: 0, color: 'rgba(30,200,255,.28)' },
            { offset: 1, color: 'rgba(30,200,255,0)' }
          ])
        }
      },
      {
        name: legend[1], type: 'line', smooth: 0.4, symbol: 'circle', symbolSize: 5,
        data: seriesB,
        lineStyle: { width: 2, color: '#3dff9a', shadowColor: 'rgba(61,255,154,.55)', shadowBlur: 10 },
        itemStyle: { color: '#3dff9a', borderColor: '#fff', borderWidth: 1 }
      }
    ]
  }, true)
}

async function ensureShanxiMap() {
  if (echarts.getMap('shanxi')) return true
  try {
    const res = await fetch('/geo/shanxi.json')
    const geo = await res.json()
    echarts.registerMap('shanxi', geo)
    return true
  } catch (e) {
    return false
  }
}

function mapEventPixel(params) {
  if (params.event && params.event.offsetX != null) {
    return [params.event.offsetX, params.event.offsetY]
  }
  return null
}

function showClusterCard(clusterKey, pixel, pin = false) {
  const cluster = clusterByKey[clusterKey]
  if (!cluster) return
  cancelHideCard()
  activeCluster.value = cluster
  if (cluster.sites?.length && !cluster.sites.some(s => s.name === activeSite.value)) {
    activeSite.value = cluster.sites[0].name
  }
  cardVisible.value = true
  if (pin) cardPinned.value = true
  highlightCluster(clusterKey)
  nextTick(() => positionCardNear(clusterKey, pixel))
}

function hideSiteCard() {
  cardVisible.value = false
  activeCluster.value = null
  cardPinned.value = false
  highlightCluster(null)
}

function closeClusterCard() {
  hideSiteCard()
}

function cancelHideCard() {
  if (hideCardTimer) {
    clearTimeout(hideCardTimer)
    hideCardTimer = null
  }
}

function scheduleHideCard() {
  cancelHideCard()
  hideCardTimer = setTimeout(() => {
    if (!cardPinned.value && !cardHover.value) hideSiteCard()
  }, 160)
}

function onCardMouseenter() {
  cardHover.value = true
  cancelHideCard()
}

function onCardMouseleave() {
  cardHover.value = false
  if (!cardPinned.value) scheduleHideCard()
}

function bindMapInteraction() {
  mapChart.off('click')
  mapChart.off('mouseover')
  mapChart.off('mouseout')
  mapChart.off('globalout')
  mapChart.off('georoam')
  mapChart.on('mouseover', params => {
    if (params.seriesType !== 'effectScatter' && params.componentSubType !== 'effectScatter') return
    showClusterCard(params.name, mapEventPixel(params))
  })
  mapChart.on('mouseout', params => {
    if (params.seriesType !== 'effectScatter' && params.componentSubType !== 'effectScatter') return
    if (!cardPinned.value) scheduleHideCard()
  })
  mapChart.on('click', params => {
    if (params.seriesType !== 'effectScatter' && params.componentSubType !== 'effectScatter') return
    showClusterCard(params.name, mapEventPixel(params), true)
  })
  mapChart.on('globalout', () => {
    if (!cardPinned.value && !cardHover.value) scheduleHideCard()
  })
  mapChart.on('georoam', () => {
    if (cardVisible.value && activeCluster.value) {
      positionCardNear(activeCluster.value.key)
    }
  })
}

function renderShanxiMap() {
  initCharts()
  const clusters = cityClusters.value.length ? cityClusters.value : buildCityClusters(sites.value || [])
  clusterByKey = Object.fromEntries(clusters.map(c => [c.key, c]))
  const regionStyles = buildMapRegionStyles(clusters)
  const flowLines = buildHubFlowLines(clusters)
  const meshLines = buildRegionMeshLines()
  const nodes = clusters.map(c => ({
    name: c.key,
    value: [c.coord[0], c.coord[1], c.size || 20],
    cityLabel: c.city,
    dotColor: c.color,
    itemStyle: {
      color: c.color,
      shadowBlur: 12,
      shadowColor: `${c.color}77`
    },
    label: { position: c.labelPos || 'right' }
  }))
  mapChart.setOption({
    backgroundColor: 'transparent',
    geo: {
      map: 'shanxi',
      roam: true,
      zoom: 1.08,
      scaleLimit: { min: 0.6, max: 8 },
      layoutCenter: ['50%', '52%'],
      layoutSize: '96%',
      regions: regionStyles,
      label: { show: false },
      itemStyle: {
        areaColor: regionAreaColor('_', false, 0, 0),
        borderColor: 'rgba(64, 210, 255, 0.34)',
        borderWidth: 0.9,
        shadowColor: 'rgba(30, 180, 255, 0.28)',
        shadowBlur: 14
      },
      emphasis: {
        label: { show: false },
        itemStyle: {
          areaColor: 'rgba(48, 220, 255, 0.32)',
          borderColor: 'rgba(120, 240, 255, 0.7)',
          shadowBlur: 18,
          shadowColor: 'rgba(48, 220, 255, 0.35)'
        }
      }
    },
    series: [
      {
        type: 'lines',
        coordinateSystem: 'geo',
        zlevel: 0,
        silent: true,
        data: meshLines,
        lineStyle: {
          color: 'rgba(56, 190, 255, 0.14)',
          width: 0.7,
          curveness: 0.08,
          opacity: 0.8
        }
      },
      {
        type: 'scatter',
        coordinateSystem: 'geo',
        zlevel: 4,
        silent: true,
        symbol: 'circle',
        symbolSize: 0,
        data: buildCityLabelNodes(),
        label: {
          show: true,
          formatter: '{b}',
          position: 'inside',
          color: 'rgba(210, 236, 255, 0.88)',
          fontSize: 13,
          fontWeight: 600,
          textBorderColor: 'rgba(0, 16, 36, 0.85)',
          textBorderWidth: 2
        },
        emphasis: {
          scale: false,
          label: {
            show: true,
            color: '#fff',
            fontSize: 14,
            fontWeight: 700
          }
        },
        tooltip: { show: false }
      },
      {
        type: 'lines',
        coordinateSystem: 'geo',
        zlevel: 1,
        silent: true,
        data: flowLines,
        effect: {
          show: flowLines.length > 0,
          period: 4,
          trailLength: 0.55,
          constantSpeed: 45,
          symbol: 'circle',
          symbolSize: 4.5,
          color: '#9ae6ff',
          shadowBlur: 6,
          shadowColor: 'rgba(154, 230, 255, 0.85)',
          loop: true
        },
        lineStyle: {
          color: 'rgba(80, 220, 255, 0.42)',
          width: 1.4,
          curveness: 0.18,
          opacity: 0.85,
          shadowColor: 'rgba(48, 200, 255, 0.35)',
          shadowBlur: 4
        }
      },
      {
        type: 'scatter',
        coordinateSystem: 'geo',
        zlevel: 2,
        silent: true,
        data: nodes,
        symbolSize: v => Math.max(16, v[2] / 1.2),
        itemStyle: {
          color: p => p.data?.dotColor || '#30dcff',
          opacity: 0.12,
          shadowBlur: 12,
          shadowColor: 'rgba(48, 220, 255, 0.22)'
        }
      },
      {
        type: 'effectScatter',
        coordinateSystem: 'geo',
        zlevel: 3,
        data: nodes,
        symbol: 'circle',
        symbolSize: v => Math.max(10, v[2] / 1.65),
        rippleEffect: { brushType: 'stroke', scale: 2.2, period: 4, number: 1 },
        label: { show: false },
        emphasis: {
          scale: 1.2,
          itemStyle: {
            shadowBlur: 22,
            borderColor: '#fff',
            borderWidth: 1.5
          }
        },
        tooltip: {
          show: true,
          backgroundColor: 'rgba(4, 20, 45, 0.92)',
          borderColor: '#1ec8ff',
          textStyle: { color: '#d7ecff', fontSize: 13 },
          formatter: p => {
            const c = clusterByKey[p.name]
            if (!c) return ''
            const types = (c.typeTags || []).join(' · ')
            return `<strong>${c.city}</strong><br/>户号：${c.count} 个<br/>聚合容量：${c.aggMw.toFixed(2)} MW${types ? '<br/>' + types : ''}`
          }
        }
      }
    ]
  }, true)
  bindMapInteraction()
}

function renderFallbackMap() {
  initCharts()
  const pts = (sites.value || []).map((s, i) => ({
    name: s.name,
    x: 30 + (i % 3) * 20,
    y: 25 + Math.floor(i / 3) * 22
  }))
  mapChart.clear()
  mapChart.setOption({
    grid: { left: 0, right: 0, top: 0, bottom: 0 },
    xAxis: { show: false, min: 0, max: 100 },
    yAxis: { show: false, min: 0, max: 100, inverse: true },
    series: [{
      type: 'graph',
      coordinateSystem: 'cartesian2d',
      layout: 'none',
      roam: true,
      scaleLimit: { min: 0.5, max: 5 },
      label: { show: true, color: '#e8f6ff', fontSize: 14, position: 'bottom' },
      lineStyle: { color: 'rgba(30,200,255,.4)', width: 1.2 },
      data: pts.map(p => ({
        name: p.name,
        value: [p.x, p.y],
        symbolSize: 20,
        itemStyle: { color: '#3dff9a', shadowBlur: 16, shadowColor: '#3dff9a' }
      })),
      links: [
        { source: '工业负荷', target: '分布式光伏' },
        { source: '工业负荷', target: '商业综合体' },
        { source: '商业综合体', target: '储能电站' },
        { source: '储能电站', target: '充电设施' },
        { source: '分布式光伏', target: '数据中心' }
      ]
    }]
  }, true)
  mapChart.off('click')
  mapChart.off('mouseover')
  mapChart.off('mouseout')
  mapChart.off('globalout')
  mapChart.on('mouseover', params => {
    if (!params.name || !sites.value.some(s => s.name === params.name)) return
    activeSite.value = params.name
    cardVisible.value = true
    nextTick(() => positionCardNearFallback(params.name, pts, mapEventPixel(params)))
  })
  mapChart.on('mouseout', params => {
    if (!params.name || !sites.value.some(s => s.name === params.name)) return
    cardVisible.value = false
  })
  mapChart.on('globalout', () => {
    cardVisible.value = false
  })
}

function positionCardNearFallback(name, pts, eventPixel) {
  const panel = mapRef.value && mapRef.value.parentElement
  if (!panel) return
  const panelW = panel.clientWidth
  const panelH = panel.clientHeight
  const chartLeft = 8
  const chartTop = 42
  let px, py
  if (eventPixel) {
    px = eventPixel[0] + chartLeft
    py = eventPixel[1] + chartTop
  } else {
    const pt = pts.find(p => p.name === name) || pts[0]
    px = chartLeft + (pt.x / 100) * (panelW - 16)
    py = chartTop + (pt.y / 100) * (panelH - 50)
  }
  let left = px + 18
  let top = py - 40
  if (left + CARD_W > panelW - 12) left = px - CARD_W - 18
  if (left < 12) left = 12
  if (top < 48) top = 48
  if (top + CARD_H > panelH - 12) top = panelH - CARD_H - 12
  cardPos.value = { left: Math.round(left), top: Math.round(top) }
}

async function paintAll(payload) {
  renderCharts(payload || {})
  const ok = await ensureShanxiMap()
  if (ok) renderShanxiMap()
  else renderFallbackMap()
}

function loadData() {
  getCockpitSummary().then(async res => {
    const d = res.data || {}
    const s = d.stats || {}

    const built = buildSitesFromMeters(d.meters || [])
    sites.value = built
    cityClusters.value = buildCityClusters(built)
    syncClusterCoords(cityClusters.value)
    if (!built.some(x => x.name === activeSite.value)) {
      activeSite.value = built[0]?.name || ''
    }

    const execMwh = num(s.totalExecMwh)
    const netYuan = num(s.totalNetAmount)
    flopA.value = pad6(0)
    flopB.value = pad6(0)
    animateFlop(Math.round(execMwh * 1000), flopA)
    animateFlop(Math.round(netYuan), flopB)


    aggMw.value = num(s.aggregateMw).toFixed(2)
    planCnt.value = num(s.todayPlanCount)
    okRate.value = num(s.todaySuccessRate).toFixed(0)
    kpiStrip.value = [
      { label: '在线户号', value: String(num(s.meterCount)), unit: '个' },
      { label: '聚合容量', value: num(s.aggregateMw).toFixed(2), unit: 'MW' },
      { label: '今日计划', value: String(num(s.todayPlanCount)), unit: '项' },
      { label: '执行成功率', value: num(s.todaySuccessRate).toFixed(0), unit: '%' }
    ]

    const rate = num(s.todaySuccessRate)
    const target = num(s.totalTargetMwh)
    const exec = num(s.totalExecMwh)
    progresses.value[0].pct = Math.min(99, Math.round(rate > 0 ? rate : (target > 0 ? exec / target * 100 : 0)))
    progresses.value[1].pct = Math.min(99, Math.round(target > 0 ? Math.min(99, exec / target * 100) : (rate > 0 ? rate : 0)))

    // benefits from exec energy
    const coal = (exec * 0.1229).toFixed(1)
    const co2 = (exec * 0.785).toFixed(1)
    const peak = (exec).toFixed(1)
    const green = Math.min(99, Math.round(num(s.aggregateMw) > 0 ? (num(s.maxDownMw) / num(s.aggregateMw) * 100) : 0))
    benefits.value = [
      { name: '节约标煤', value: coal, unit: '吨', icon: 'i1', bar: Math.min(99, Math.round(num(coal))) + '%' },
      { name: '减排二氧化碳', value: co2, unit: '吨', icon: 'i2', bar: Math.min(99, Math.round(num(co2) / 4)) + '%' },
      { name: '削峰填谷电量', value: peak, unit: 'MWh', icon: 'i3', bar: Math.min(99, Math.round(num(peak) * 8)) + '%' },
      { name: '可调容量占比', value: String(green), unit: '%', icon: 'i4', bar: green + '%' }
    ]

    tickers.value.splice(0, tickers.value.length,
      '聚合容量 ' + num(s.aggregateMw).toFixed(2) + ' MW · 今日计划 ' + num(s.todayPlanCount) + ' · 成功率 ' + num(s.todaySuccessRate).toFixed(0) + '%',
      '在线户号 ' + num(s.meterCount) + '，聚合容量 ' + num(s.aggregateMw).toFixed(2) + ' MW',
      '今日调控计划 ' + num(s.todayPlanCount) + ' 项，执行成功率 ' + num(s.todaySuccessRate).toFixed(0) + '%',
      '累计执行电量 ' + exec.toFixed(3) + ' MWh，累计净收益 ' + num(s.totalNetAmount).toFixed(2) + ' 元',
      '本月净收益 ' + num(s.monthNetAmount).toFixed(2) + ' 元，最大可下调 ' + num(s.maxDownMw).toFixed(3) + ' MW'
    )

    await paintAll(d)
  }).catch(async () => {
    animateFlop(0, flopA)
    animateFlop(0, flopB)
    await paintAll({})
  })
}

function toggleFull() {
  const el = boxRef.value
  if (!document.fullscreenElement) {
    el.requestFullscreen().then(() => { isFull.value = true; nextTick(updateStage) }).catch(() => {})
  } else {
    document.exitFullscreen().then(() => { isFull.value = false; nextTick(updateStage) }).catch(() => {})
  }
}

function onResize() {
  ;[pieChart, mapChart, capChart].forEach(c => c && c.resize())
  // 缩放后可用高度变了，排行榜是否溢出要重新判断
  nextTick(syncRankFade)
}

function onFsChange() {
  isFull.value = !!document.fullscreenElement
  updateStage()
}

onMounted(() => {
  updateStage()
  tick()
  timer = setInterval(tick, 1000)
  loadData()
  nextTick(syncRankFade)
  window.addEventListener('resize', updateStage)
  document.addEventListener('fullscreenchange', onFsChange)
})

onActivated(() => {
  nextTick(() => {
    updateStage()
    onResize()
  })
})

onBeforeUnmount(() => {
  clearInterval(timer)
  timer = null
  window.removeEventListener('resize', updateStage)
  document.removeEventListener('fullscreenchange', onFsChange)
  disposeCharts()
})
</script>

<style scoped>
@font-face {
  font-family: "D-DIN";
  src: url("@/assets/threemaps/font/D-DIN.otf") format("opentype");
  font-display: swap;
}
@font-face {
  font-family: "D-DIN-Bold";
  src: url("@/assets/threemaps/font/D-DIN-Bold.otf") format("opentype");
  font-display: swap;
}
@font-face {
  font-family: "阿里妈妈数黑体 Bold";
  src: url("@/assets/threemaps/font/AlimamaShuHeiTi-Bold.woff2") format("woff2");
  font-display: swap;
}

.screen-viewport {
  width: 100vw;
  height: 100vh;
  overflow: hidden;
  background: #000;
  position: relative;
}
.screen {
  --cyan: #30dcff;
  --mint: #3cb889;
  --amber: #f0c674;
  --line: rgba(79, 197, 221, 0.14);
  --panel: rgba(10, 28, 52, 0.38);
  --digit-font: "D-DIN-Bold", "D-DIN", "Segoe UI", sans-serif;
  position: absolute;
  transform-origin: left top;
  overflow: hidden;
  color: #c4f3fe;
  background: #030a1c;
  display: flex;
  flex-direction: column;
  padding: 0 0 8px;
  box-sizing: border-box;
  font-family: "PingFang SC", "Microsoft YaHei", sans-serif;
}
.screen-bg { pointer-events: none; position: absolute; inset: 0; overflow: hidden; }
.vignette {
  position: absolute; inset: 0;
  background:
    radial-gradient(70% 55% at 50% 48%, rgba(24, 90, 160, 0.22), transparent 68%),
    radial-gradient(90% 70% at 50% 20%, rgba(12, 40, 90, 0.35), transparent 70%);
}
.bg-overlay {
  position: absolute; inset: 0;
  opacity: 0.32;
  background: url("@/assets/threemaps/images/bg.png") no-repeat center / cover;
  mix-blend-mode: screen;
}
.side-zs {
  pointer-events: none;
  position: absolute;
  top: 50%;
  margin-top: -540px;
  width: 100px;
  height: 1080px;
  z-index: 4;
  background-repeat: no-repeat;
  background-size: contain;
  opacity: 0.28;
  animation: bkPulse 6s ease-in-out infinite;
}
.left-zs {
  left: 0;
  background-image: url("@/assets/threemaps/images/left-kuang.svg");
}
.right-zs {
  right: 0;
  background-image: url("@/assets/threemaps/images/right-kuang.svg");
}
@keyframes bkPulse {
  0%, 100% { opacity: 0.32; }
  50% { opacity: 0.12; }
}

.m-header {
  position: relative;
  z-index: 6;
  flex-shrink: 0;
  height: 90px;
  width: 100%;
}
.m-header-wrap {
  position: absolute;
  left: 50%;
  transform: translateX(-50%);
  width: 1920px;
  height: 90px;
  background: url("@/assets/threemaps/images/header-bg.png") no-repeat center / 100%;
  text-align: center;
  box-sizing: border-box;
  padding-top: 10px;
  pointer-events: none;
}
.m-header-title {
  font-size: 40px;
  letter-spacing: 2px;
  font-family: "阿里妈妈数黑体 Bold", "Microsoft YaHei", sans-serif;
  background: -webkit-linear-gradient(rgba(117, 232, 255, 1), rgba(255, 255, 255, 1));
  -webkit-background-clip: text;
  background-clip: text;
  -webkit-text-fill-color: transparent;
  line-height: 1.15;
}
.m-header-subtext {
  opacity: 0.64;
  font-size: 15px;
  letter-spacing: 1px;
  white-space: nowrap;
  font-family: "PingFang SC", "Microsoft YaHei", sans-serif;
  color: rgba(196, 243, 254, 1);
  margin-top: 2px;
}
/* 顶部演示口径提示：按常规文档流插入，只压缩主体高度，不覆盖 KPI 卡片 */
.scope-tip-wrap {
  position: relative;
  z-index: 6;
  flex-shrink: 0;
  padding: 0 28px;
  margin-bottom: 6px;
}
.scope-tip-wrap :deep(.el-alert) {
  border-radius: 10px;
  background: rgba(10, 32, 60, 0.72);
  border: 1px solid rgba(48, 220, 255, 0.4);
}
.scope-tip-wrap :deep(.el-alert__title) {
  font-size: 15px;
  line-height: 1.55;
  color: #cfeaff;
}
.scope-tip-wrap :deep(.el-alert__description) { color: #cfeaff; }
.m-header-left,
.m-header-right {
  position: absolute;
  top: 48px;
  z-index: 2;
  display: flex;
  align-items: center;
  gap: 14px;
  color: #fff;
}
.m-header-left { left: 36px; }
.m-header-right { right: 36px; }
.status-dot {
  width: 8px; height: 8px; border-radius: 50%;
  background: #3cb889;
  box-shadow: 0 0 0 3px rgba(60,184,137,.25);
}
.nav-item {
  font-size: 16px;
  color: rgba(196, 243, 254, 0.72);
  cursor: pointer;
  padding: 4px 2px;
  transition: color .2s;
}
.nav-item:hover, .nav-item.active { color: #fff; }
.nav-item.active {
  background: -webkit-linear-gradient(#75e8ff, #fff);
  -webkit-background-clip: text;
  background-clip: text;
  -webkit-text-fill-color: transparent;
}
.clock {
  font-family: "D-DIN", sans-serif;
  font-size: 16px;
  color: #c4f3fe;
  letter-spacing: 1px;
}
.fs-btn {
  border: 1px solid rgba(48, 220, 255, 0.22);
  background: rgba(16, 56, 96, 0.35);
  color: #e8f6ff;
  padding: 4px 12px;
  cursor: pointer;
  font-size: 15px;
  border-radius: 6px;
  backdrop-filter: blur(6px);
}
.fs-btn:hover { border-color: rgba(48, 220, 255, 0.55); color: #fff; background: rgba(20, 70, 120, 0.45); }
.fs-btn.ghost {
  background: transparent;
  border-color: rgba(255,255,255,.14);
}

.top-count-card {
  position: relative;
  z-index: 5;
  display: flex;
  justify-content: center;
  align-items: stretch;
  gap: 56px;
  padding: 14px 28px 10px;
  flex-shrink: 0;
  width: 100%;
  box-sizing: border-box;
  border-radius: 16px;
  background:
    radial-gradient(ellipse 80% 120% at 50% 0%, rgba(48, 220, 255, 0.1), transparent 70%),
    rgba(6, 18, 40, 0.28);
  border: 1px solid rgba(48, 220, 255, 0.1);
  box-shadow:
    inset 0 1px 0 rgba(180, 230, 255, 0.08),
    0 12px 40px rgba(0, 20, 60, 0.25);
  backdrop-filter: blur(10px);
}
.count-card {
  display: flex;
  align-items: center;
  flex: 1;
  min-width: 0;
  padding: 4px 8px;
}
.count-card-left { display: flex; align-items: center; }
.count-card-icon {
  width: 52px; height: 52px;
  margin-right: 10px;
  background-repeat: no-repeat;
  background-position: center;
  background-size: 100%;
  filter: drop-shadow(0 0 10px rgba(48, 220, 255, 0.35));
}
.count-card-icon.icon-a { background-image: url("@/assets/threemaps/images/icon1.png"); }
.count-card-icon.icon-b { background-image: url("@/assets/threemaps/images/icon2.png"); }
.count-card-title .title-zh {
  font-weight: 700;
  font-size: 20px;
  color: #fff;
  white-space: nowrap;
}
.count-card-title .title-en {
  font-family: "D-DIN", sans-serif;
  font-size: 14px;
  color: #fff;
  opacity: 0.45;
  padding-top: 4px;
  letter-spacing: 0.5px;
}
.count-card-right {
  display: flex;
  align-items: flex-end;
  padding-left: 18px;
}
.count-card-right .value {
  font-family: var(--digit-font);
  font-size: 40px;
  color: #fff;
  letter-spacing: 3px;
  margin-right: 8px;
  text-shadow: 0 0 22px rgba(120, 220, 255, 0.55);
  white-space: nowrap;
}
.count-card-right .value.amber {
  color: #ffe08a;
  text-shadow: 0 0 22px rgba(255, 200, 100, 0.55);
}
.count-card-right .unit {
  font-size: 15px;
  color: #fff;
  opacity: 0.45;
  padding-bottom: 5px;
}

.kpi-strip {
  position: relative;
  z-index: 5;
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
  width: 100%;
  margin: 8px 0;
  flex-shrink: 0;
  box-sizing: border-box;
}
.kpi-cell {
  text-align: center;
  padding: 10px 8px;
  border: 1px solid rgba(48, 220, 255, 0.1);
  border-radius: 10px;
  background: rgba(8, 24, 48, 0.32);
  backdrop-filter: blur(8px);
  box-shadow: inset 0 1px 0 rgba(180, 230, 255, 0.05);
}
.kpi-cell span {
  display: block;
  font-size: 14px;
  color: rgba(196, 243, 254, 0.55);
  margin-bottom: 4px;
}
.kpi-cell strong {
  font-family: var(--digit-font);
  font-size: 26px;
  color: #fff;
  text-shadow: 0 0 14px rgba(48, 220, 255, 0.35);
}
.kpi-cell small {
  font-size: 14px;
  margin-left: 3px;
  color: rgba(196, 243, 254, 0.45);
  font-weight: 400;
}

.body {
  position: relative;
  z-index: 5;
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: 400px 1fr 400px;
  grid-template-rows: 1fr;
  gap: 10px;
  padding: 0 28px 4px;
}
.col {
  min-width: 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.left-wrap, .right-wrap {
  perspective: 600px;
  perspective-origin: 50% 50%;
}
.left-wrap-3d, .right-wrap-3d {
  flex: 1;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}
.left-wrap-3d {
  transform: rotateY(2.5deg);
  transform-origin: left center;
}
.right-wrap-3d {
  transform: rotateY(-2.5deg);
  transform-origin: right center;
}

.panel, .map-panel {
  position: relative;
  background: var(--panel);
  border: 1px solid rgba(79, 197, 221, 0.12);
  border-radius: 12px;
  box-shadow:
    inset 0 1px 0 rgba(180, 230, 255, 0.06),
    inset 0 0 40px rgba(8, 30, 60, 0.25),
    0 8px 28px rgba(0, 12, 40, 0.2);
  backdrop-filter: blur(12px);
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}
.panel.grow { flex: 1; }
.col.center .map-panel { flex: 1; }
.panel::before,
.panel::after,
.map-panel::before,
.map-panel::after {
  content: "";
  position: absolute;
  width: 8px;
  height: 8px;
  border: 1px solid rgba(48, 220, 255, 0.28);
  z-index: 3;
  pointer-events: none;
  opacity: 0.55;
}
.panel::before, .map-panel::before {
  left: 4px; top: 4px;
  border-right: 0; border-bottom: 0;
}
.panel::after, .map-panel::after {
  right: 4px; top: 4px;
  border-left: 0; border-bottom: 0;
}

.p-hd {
  position: relative;
  height: 34px;
  flex-shrink: 0;
  background: linear-gradient(90deg, rgba(48, 193, 255, 0.14), rgba(53, 168, 235, 0.04) 55%, transparent);
  border-bottom: 1px solid rgba(48, 220, 255, 0.12);
  overflow: hidden;
}
.p-hd.center-hd {
  text-align: center;
  background: linear-gradient(90deg, transparent, rgba(48, 193, 255, 0.12) 40%, rgba(48, 193, 255, 0.12) 60%, transparent);
}
.p-title {
  position: relative;
  z-index: 2;
  display: inline-block;
  padding: 0 14px 0 18px;
  height: 40px;
  line-height: 40px;
  font-size: 19px;
  font-weight: 600;
  letter-spacing: 1.5px;
  background: -webkit-linear-gradient(rgba(219, 249, 255, 1), rgba(169, 240, 255, 1));
  -webkit-background-clip: text;
  background-clip: text;
  -webkit-text-fill-color: transparent;
}
.p-zs {
  position: absolute;
  right: 12px;
  top: 11px;
  width: 110px;
  height: 11px;
  opacity: 0.9;
}
.p-scan {
  position: absolute;
  inset: 0;
  overflow: hidden;
  pointer-events: none;
}
.p-scan img {
  width: 89px;
  height: 34px;
  animation: saoguangMove 6s linear infinite;
}
@keyframes saoguangMove {
  from { transform: translateX(-160px); }
  to { transform: translateX(520px); }
}
.p-bd {
  position: relative;
  flex: 1;
  min-height: 0;
  padding: 8px 10px 10px;
  z-index: 1;
}

.chart {
  width: 100%;
  height: 100%;
  min-height: 110px;
}

.map-panel {
  flex: 1;
  padding: 0;
  position: relative;
  overflow: hidden;
}
.map-deco {
  pointer-events: none;
  position: absolute;
  left: 8px;
  right: 8px;
  top: 40px;
  bottom: 8px;
  z-index: 0;
}
.map-radar {
  position: absolute;
  left: 50%;
  top: 52%;
  width: 78%;
  height: 78%;
  transform: translate(-50%, -50%);
  border-radius: 50%;
  border: 1px solid rgba(48, 200, 255, 0.1);
  box-shadow:
    0 0 0 28px rgba(48, 200, 255, 0.03),
    0 0 0 56px rgba(48, 200, 255, 0.02),
    inset 0 0 40px rgba(30, 160, 255, 0.06);
}
.map-radar::before,
.map-radar::after {
  content: '';
  position: absolute;
  left: 50%;
  top: 50%;
  border-radius: 50%;
  border: 1px dashed rgba(48, 200, 255, 0.12);
  transform: translate(-50%, -50%);
}
.map-radar::before {
  width: 62%;
  height: 62%;
}
.map-radar::after {
  width: 42%;
  height: 42%;
}
.map-grid {
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(rgba(48, 220, 255, 0.06) 1px, transparent 1px),
    linear-gradient(90deg, rgba(48, 220, 255, 0.06) 1px, transparent 1px);
  background-size: 32px 32px;
  mask-image: radial-gradient(ellipse 80% 75% at 50% 52%, #000 15%, transparent 80%);
}
.map-scan-line {
  position: absolute;
  left: 8%;
  right: 8%;
  top: 42%;
  height: 1px;
  background: linear-gradient(90deg, transparent, rgba(80, 230, 255, 0.35), transparent);
  box-shadow: 0 0 12px rgba(48, 220, 255, 0.25);
  animation: mapScan 6s ease-in-out infinite;
  opacity: 0.55;
}
@keyframes mapScan {
  0%, 100% { transform: translateY(-38%); opacity: 0.2; }
  50% { transform: translateY(38%); opacity: 0.65; }
}
.map-glow {
  position: absolute;
  border-radius: 50%;
  filter: blur(2px);
}
.map-glow-a {
  left: 50%;
  top: 50%;
  width: 68%;
  height: 68%;
  transform: translate(-50%, -50%);
  background: radial-gradient(circle, rgba(48, 220, 255, 0.22), transparent 68%);
}
.map-glow-b {
  left: 38%;
  top: 42%;
  width: 32%;
  height: 32%;
  background: radial-gradient(circle, rgba(61, 255, 154, 0.14), transparent 70%);
  animation: mapGlowDrift 8s ease-in-out infinite alternate;
}
@keyframes mapGlowDrift {
  from { transform: translate(0, 0); opacity: 0.7; }
  to { transform: translate(24px, -16px); opacity: 1; }
}
.map-corner {
  position: absolute;
  width: 18px;
  height: 18px;
  border-color: rgba(72, 220, 255, 0.55);
  border-style: solid;
}
.map-corner-tl { left: 0; top: 0; border-width: 2px 0 0 2px; }
.map-corner-tr { right: 0; top: 0; border-width: 2px 2px 0 0; }
.map-corner-bl { left: 0; bottom: 0; border-width: 0 0 2px 2px; }
.map-corner-br { right: 0; bottom: 0; border-width: 0 2px 2px 0; }
.map-chart {
  position: absolute;
  left: 8px; right: 8px;
  top: 40px; bottom: 8px;
  z-index: 1;
}
.map-legend {
  position: absolute;
  right: 14px;
  bottom: 12px;
  left: auto;
  z-index: 3;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
  padding: 10px 14px 12px;
  min-width: 124px;
  box-sizing: border-box;
  border-radius: 10px;
  border: 1px solid rgba(48, 220, 255, 0.22);
  background: linear-gradient(145deg, rgba(8, 24, 52, 0.9), rgba(4, 14, 34, 0.85));
  backdrop-filter: blur(12px);
  box-shadow: 0 8px 24px rgba(0, 10, 30, 0.35), inset 0 1px 0 rgba(120, 220, 255, 0.08);
  pointer-events: none;
}
.map-legend-title {
  width: 100%;
  text-align: left;
  font-size: 13px;
  letter-spacing: 0.12em;
  color: rgba(158, 203, 255, 0.72);
  padding-bottom: 6px;
  border-bottom: 1px solid rgba(48, 220, 255, 0.14);
}
.map-legend-row {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
  width: 100%;
}
.map-legend-item {
  display: inline-flex;
  align-items: center;
  gap: 9px;
  flex-shrink: 0;
}
.map-legend-dot {
  display: block;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  flex-shrink: 0;
}
.map-legend-text {
  display: block;
  font-size: 14px;
  line-height: 1.25;
  color: #eaf8ff;
  white-space: nowrap;
}

.gallery {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}
.g-item {
  text-align: center;
  cursor: pointer;
  font-size: 14px;
  color: rgba(196, 243, 254, 0.75);
  transition: .2s;
}
.g-item.on, .g-item:hover { color: #fff; }
.g-pic {
  height: 42px;
  margin-bottom: 4px;
  border: 1px solid rgba(48, 220, 255, 0.14);
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
}
.g-item.on .g-pic {
  border-color: rgba(48, 220, 255, 0.45);
  box-shadow: 0 0 14px rgba(48, 220, 255, 0.22);
}
.g-pic em {
  font-style: normal;
  font-size: 17px;
  font-weight: 700;
  color: #e8f6ff;
}

.intro {
  display: grid;
  grid-template-columns: 64px 1fr;
  gap: 10px;
  align-items: center;
}
.intro-pic {
  height: 64px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid rgba(48, 220, 255, 0.16);
  border-radius: 10px;
  background: linear-gradient(145deg, rgba(10, 48, 88, 0.6), rgba(6, 24, 48, 0.5));
}
.intro-pic span {
  font-family: var(--digit-font);
  font-size: 17px;
  font-weight: 700;
  color: #8ebad4;
}
.intro p {
  margin: 0;
  font-size: 15px;
  line-height: 1.65;
  color: #9ecbff;
}

.progress-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 4px 2px;
}
.pg-top {
  display: flex;
  justify-content: space-between;
  font-size: 15px;
  color: #9ecbff;
  margin-bottom: 5px;
}
.pg-top em {
  font-style: normal;
  font-family: var(--digit-font);
  color: var(--cyan);
  font-weight: 700;
  text-shadow: 0 0 8px rgba(48, 220, 255, 0.55);
}
.pg-track {
  height: 10px;
  background: rgba(255,255,255,.04);
  border: 1px solid rgba(48, 220, 255, 0.12);
  border-radius: 6px;
  position: relative;
  overflow: hidden;
}
.pg-fill {
  height: 100%;
  position: relative;
  background: linear-gradient(90deg, #05839d, #30dcff 55%, #4ade80);
  box-shadow: 0 0 14px rgba(48, 220, 255, 0.45);
  transition: width .8s ease;
}
.pg-fill i {
  position: absolute;
  top: 0; bottom: 0; right: 0; width: 24px;
  background: linear-gradient(90deg, transparent, rgba(255,255,255,.55));
  animation: sweep 2s linear infinite;
}
.pg-seg {
  position: absolute; inset: 0;
  background: repeating-linear-gradient(90deg, transparent 0 8px, rgba(0,0,0,.22) 8px 9px);
  pointer-events: none;
}
@keyframes sweep { from { transform: translateX(-120%); } to { transform: translateX(20%); } }

.benefit {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}
.b-item {
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 8px;
  background: rgba(8, 28, 52, 0.35);
  border: 1px solid rgba(48, 220, 255, 0.1);
  border-radius: 8px;
  transition: .25s;
}
.b-item:hover {
  border-color: rgba(48, 220, 255, 0.28);
  box-shadow: 0 0 16px rgba(48, 220, 255, 0.12);
}
.b-icon {
  width: 28px; height: 28px; flex-shrink: 0;
  border-radius: 50%;
  display: flex; align-items: center; justify-content: center;
  background: radial-gradient(circle at 35% 35%, #7dd3fc, #0369a1);
  box-shadow: 0 0 12px rgba(48, 220, 255, 0.45);
}
.b-icon span {
  width: 10px; height: 10px;
  border: 1.5px solid rgba(255,255,255,.85);
  border-radius: 50%;
}
.b-icon.i2 { background: radial-gradient(circle at 35% 35%, #86efac, #047857); }
.b-icon.i3 { background: radial-gradient(circle at 35% 35%, #fde68a, #b45309); }
.b-icon.i4 { background: radial-gradient(circle at 35% 35%, #7dd3c0, #1a6b52); }
.b-txt span { display: block; font-size: 14px; color: #7eb6e8; }
.b-txt strong { font-size: 18px; color: #eef7ff; font-weight: 800; font-family: var(--digit-font); }
.b-txt small { font-size: 13px; color: #6ea4d6; margin-left: 2px; font-weight: 500; }
.b-bar {
  display: none;
}

.rank-bd {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-height: 0;
  height: 100%;
}
.rank-tabs {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 6px;
}
.rank-tab {
  border: 1px solid rgba(48, 220, 255, 0.14);
  background: rgba(8, 28, 52, 0.35);
  color: rgba(196, 243, 254, 0.7);
  font-size: 14px;
  padding: 6px 2px;
  border-radius: 8px;
  cursor: pointer;
  transition: .2s;
}
.rank-tab:hover { color: #fff; border-color: rgba(48, 220, 255, 0.35); }
.rank-tab.on {
  color: #fff;
  border-color: rgba(48, 220, 255, 0.45);
  background: rgba(48, 180, 255, 0.16);
  box-shadow: 0 0 12px rgba(48, 220, 255, 0.12);
}
.rank-hint {
  font-size: 14px;
  line-height: 1.45;
  color: rgba(196, 243, 254, 0.58);
  padding: 6px 8px;
  border-radius: 8px;
  background: rgba(6, 20, 40, 0.35);
  border: 1px solid rgba(48, 220, 255, 0.08);
}
.rank-subs {
  display: flex;
  flex-direction: column;
  gap: 4px;
  max-height: 92px;
  overflow: auto;
}
.rank-sub {
  display: grid;
  grid-template-columns: 92px 1fr;
  gap: 6px;
  font-size: 14px;
  padding: 4px 6px;
  border-radius: 6px;
  background: rgba(8, 28, 52, 0.28);
}
.rank-sub em {
  font-style: normal;
  color: #7ee0ff;
  font-weight: 650;
}
.rank-sub span { color: rgba(196, 243, 254, 0.55); line-height: 1.35; }
.rank-list {
  flex: 1;
  min-height: 0;
  overflow: auto;
  display: flex;
  flex-direction: column;
  justify-content: flex-start;
  gap: 8px;
  padding-right: 2px;
  /* 户号一多就会滚动：默认滚动条在这套深色皮肤上是一根亮白粗条，很扎眼，
     统一收成 4px 的青色细条；同时让滚动与边框留一点距离，别贴着行卡。 */
  scrollbar-width: thin;
  scrollbar-color: rgba(48, 220, 255, 0.38) transparent;
  scroll-behavior: smooth;
}
.rank-list::-webkit-scrollbar {
  width: 4px;
}
.rank-list::-webkit-scrollbar-track {
  background: transparent;
}
.rank-list::-webkit-scrollbar-thumb {
  background: rgba(48, 220, 255, 0.38);
  border-radius: 2px;
}
.rank-list::-webkit-scrollbar-thumb:hover {
  background: rgba(48, 220, 255, 0.62);
}
/* 还有未显示的行时，底部 22px 渐隐，避免行卡被硬切成半截 */
.rank-list.is-more {
  mask-image: linear-gradient(to bottom, #000 calc(100% - 22px), transparent 100%);
  -webkit-mask-image: linear-gradient(to bottom, #000 calc(100% - 22px), transparent 100%);
}
.rank-row {
  display: grid;
  grid-template-columns: 26px 1fr auto;
  gap: 8px;
  align-items: center;
  padding: 8px 8px;
  border-radius: 8px;
  border: 1px solid rgba(48, 220, 255, 0.1);
  background: rgba(8, 24, 48, 0.32);
  cursor: pointer;
  transition: .2s;
}
.rank-row:hover, .rank-row.on {
  border-color: rgba(48, 220, 255, 0.35);
  background: rgba(20, 60, 100, 0.32);
  box-shadow: 0 0 14px rgba(48, 220, 255, 0.1);
}
.rank-no {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-style: normal;
  font-family: var(--digit-font);
  font-size: 15px;
  color: #9ecbff;
  background: rgba(48, 220, 255, 0.1);
}
.rank-no.r1 { color: #041018; background: linear-gradient(135deg, #ffe08a, #f0c674); }
.rank-no.r2 { color: #041018; background: linear-gradient(135deg, #d7e7f5, #8fb7e6); }
.rank-no.r3 { color: #041018; background: linear-gradient(135deg, #f0b090, #d4885a); }
.rank-main { min-width: 0; }
.rank-name {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 4px;
  min-width: 0;
}
.rank-name b {
  font-size: 15px;
  color: #e8f6ff;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.rank-tag {
  flex-shrink: 0;
  font-size: 13px;
  color: #7ee0ff;
  padding: 1px 6px;
  border-radius: 10px;
  border: 1px solid rgba(48, 220, 255, 0.2);
  background: rgba(48, 220, 255, 0.08);
}
.rank-bar {
  height: 4px;
  border-radius: 4px;
  background: rgba(255, 255, 255, 0.06);
  overflow: hidden;
}
.rank-bar i {
  display: block;
  height: 100%;
  border-radius: 4px;
  background: linear-gradient(90deg, rgba(48, 220, 255, 0.25), #30dcff);
}
.rank-val {
  text-align: right;
  white-space: nowrap;
}
.rank-val strong {
  display: block;
  font-family: var(--digit-font);
  font-size: 18px;
  color: #fff;
}
.rank-val small {
  font-size: 13px;
  color: rgba(196, 243, 254, 0.45);
}
.rank-empty {
  text-align: center;
  color: rgba(196, 243, 254, 0.45);
  font-size: 15px;
  padding: 24px 8px;
}

.site-card {
  position: absolute;
  z-index: 8;
  width: 288px;
  background: linear-gradient(160deg, rgba(8, 22, 48, 0.92), rgba(4, 14, 34, 0.88));
  border: 1px solid rgba(48, 220, 255, 0.28);
  border-radius: 14px;
  backdrop-filter: blur(16px);
  box-shadow:
    0 18px 40px rgba(0, 10, 32, 0.5),
    0 0 32px rgba(48, 220, 255, 0.1),
    inset 0 1px 0 rgba(120, 220, 255, 0.1);
  overflow: hidden;
}
.sc-pic {
  position: relative;
  padding: 14px 16px 12px;
  border-bottom: 1px solid rgba(48, 220, 255, 0.14);
}
.sc-accent {
  position: absolute;
  left: 0;
  top: 0;
  width: 100%;
  height: 3px;
  opacity: 0.9;
}
.sc-pic strong {
  display: block;
  color: #fff;
  font-size: 20px;
  font-weight: 700;
  margin-bottom: 6px;
  letter-spacing: 0.04em;
  text-shadow: 0 0 16px rgba(48, 220, 255, 0.25);
}
.sc-pic span { font-size: 14px; color: rgba(196, 243, 254, 0.7); }
.sc-meter {
  display: block;
  margin-bottom: 4px;
  font-size: 14px;
  color: rgba(196, 243, 254, 0.82);
}
.sc-meter b {
  font-family: var(--digit-font);
  font-size: 16px;
  color: #9ae6ff;
  font-weight: 700;
}
.sc-cap b {
  font-family: var(--digit-font);
  font-size: 16px;
  color: var(--mint);
  font-weight: 700;
}
.sc-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 6px;
  padding: 10px 12px;
}
.sc-grid label { display: block; font-size: 13px; color: #7eb6e8; }
.sc-grid b {
  font-size: 16px;
  color: var(--mint);
  font-weight: 700;
  font-family: var(--digit-font);
}
.sc-pic-cluster {
  background: linear-gradient(145deg, rgba(10, 42, 72, 0.95) 0%, rgba(26, 111, 168, 0.88) 55%, rgba(22, 74, 138, 0.92) 100%);
}
.sc-type-pills {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 10px;
}
.sc-type-pill {
  font-size: 11px;
  color: rgba(196, 243, 254, 0.85);
  padding: 2px 8px;
  border-radius: 10px;
  border: 1px solid rgba(48, 220, 255, 0.22);
  background: rgba(4, 16, 36, 0.35);
}
.sc-close {
  position: absolute;
  top: 8px;
  right: 8px;
  z-index: 2;
  width: 22px;
  height: 22px;
  border: 1px solid rgba(48, 220, 255, 0.25);
  border-radius: 50%;
  background: rgba(4, 16, 36, 0.65);
  color: #c5e3ff;
  font-size: 16px;
  line-height: 1;
  cursor: pointer;
}
.sc-close:hover {
  border-color: rgba(48, 220, 255, 0.55);
  color: #fff;
}
.sc-cluster-list {
  max-height: 220px;
  overflow-y: auto;
  padding: 8px 10px 12px;
  scrollbar-width: thin;
  scrollbar-color: rgba(48, 220, 255, 0.25) transparent;
}
.sc-cluster-item {
  display: grid;
  grid-template-columns: 28px 1fr auto;
  grid-template-rows: auto auto;
  gap: 2px 8px;
  padding: 9px 10px;
  margin-bottom: 5px;
  border-radius: 10px;
  border: 1px solid rgba(48, 220, 255, 0.12);
  background: linear-gradient(135deg, rgba(8, 28, 58, 0.55), rgba(6, 20, 44, 0.4));
  cursor: pointer;
  transition: border-color .2s, background .2s, transform .2s, box-shadow .2s;
}
.sc-cluster-item:hover,
.sc-cluster-item.on {
  border-color: rgba(48, 220, 255, 0.42);
  background: linear-gradient(135deg, rgba(20, 60, 110, 0.62), rgba(12, 40, 78, 0.5));
  box-shadow: 0 0 14px rgba(48, 220, 255, 0.12);
  transform: translateX(2px);
}
.sc-type-badge {
  grid-column: 1;
  grid-row: 1 / span 2;
  align-self: center;
  width: 24px;
  height: 24px;
  border-radius: 7px;
  border: 1px solid transparent;
  font-size: 12px;
  font-style: normal;
  font-weight: 700;
  line-height: 22px;
  text-align: center;
}
.sc-cluster-item b {
  grid-column: 2;
  font-size: 14px;
  color: #e8f6ff;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.sc-cluster-item span {
  grid-column: 2;
  font-size: 12px;
  color: rgba(196, 243, 254, 0.55);
}
.sc-cluster-item em {
  grid-column: 3;
  grid-row: 1 / span 2;
  align-self: center;
  font-size: 14px;
  color: var(--mint);
  font-style: normal;
  font-family: var(--digit-font);
  font-weight: 700;
}
.card-fade-enter-active, .card-fade-leave-active { transition: all .35s ease; }
.card-fade-enter-from, .card-fade-leave-to { opacity: 0; transform: translateY(8px); }

.bottom-tray {
  position: relative;
  z-index: 6;
  flex-shrink: 0;
  height: 72px;
  margin-top: 4px;
  display: grid;
  grid-template-columns: 80px 1fr 80px;
  align-items: center;
  gap: 8px;
  padding: 18px 24px 8px;
  box-sizing: border-box;
  background: url("@/assets/threemaps/images/bottom-menu-bg.png") no-repeat center bottom / 1920px 90px;
  opacity: 0.92;
  filter: saturate(0.85);
}
.bottom-tray-arrow {
  display: flex;
  align-items: center;
  height: 30px;
  gap: 2px;
}
.bottom-tray-arrow.is-reverse { transform: scaleX(-1); }
.bottom-tray-arrow img:first-child {
  animation: arrowBounce 2s ease-in-out infinite;
}
.bottom-tray-arrow img:last-child {
  animation: arrowBounce2 2s ease-in-out infinite;
}
@keyframes arrowBounce {
  0%, 100% { transform: translateX(0); }
  50% { transform: translateX(40%); }
}
@keyframes arrowBounce2 {
  0%, 100% { transform: translateX(0); }
  50% { transform: translateX(30%); }
}
.ticker-track { overflow: hidden; white-space: nowrap; }
.ticker-run {
  display: inline-flex;
  gap: 48px;
  animation: marquee 28s linear infinite;
}
.ticker-run span { font-size: 15px; color: #b7d8f7; }
@keyframes marquee {
  from { transform: translateX(0); }
  to { transform: translateX(-50%); }
}

@media (max-width: 1400px) {
  .gallery { grid-template-columns: repeat(2, 1fr); }
  .m-header-title { font-size: 32px; }
}
</style>