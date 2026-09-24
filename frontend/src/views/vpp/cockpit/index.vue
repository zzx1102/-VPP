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
          <div class="m-header-subtext">VPP Operations Visualization Platform</div>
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
                <div class="rank-list">
                  <div
                    v-for="(row, idx) in rankRows"
                    :key="row.name + idx"
                    class="rank-row"
                    :class="{ on: activeSite === row.name }"
                    @click="selectSite(row.name)"
                  >
                    <i class="rank-no" :class="'r' + Math.min(idx + 1, 3)">{{ idx + 1 }}</i>
                    <div class="rank-main">
                      <div class="rank-name">
                        <b>{{ row.name }}</b>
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
            <div class="map-glow"></div>
            <div ref="mapRef" class="map-chart"></div>
            <transition name="card-fade">
              <div
                class="site-card"
                v-if="currentSite && cardVisible"
                :key="currentSite.name"
                :style="cardStyle"
              >
                <div class="sc-pic" :style="{ background: currentSite.bg }">
                  <strong>{{ currentSite.name }}</strong>
                  <span>{{ currentSite.desc }}</span>
                </div>
                <div class="sc-grid">
                  <div v-for="m in currentSite.metrics" :key="m.k">
                    <label>{{ m.k }}</label>
                    <b>{{ m.v }}</b>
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

let pieChart, mapChart, capChart
let timer = null
const nowText = ref('')
const isFull = ref(false)
const activeSite = ref('工业负荷')
const cardVisible = ref(false)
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
    hint: '按可调潜力分层：刚性 / 柔性可调 / 可中断；充电桩按柔性负荷侧申报。',
    subs: [
      { name: '刚性负荷', desc: '可调空间极小，不允许随意关停' },
      { name: '柔性可调负荷', desc: '具备一定可调潜力' },
      { name: '可中断负荷', desc: '紧急工况可全切大功率，获取补贴' }
    ]
  },
  GEN: {
    hint: '间歇式只能降出力；可控分布式可在额定区间上调、下调并支持启停。',
    subs: [
      { name: '间歇式分布式电源', desc: '出力由自然资源决定，只能降出力、无法人为增发' },
      { name: '可控分布式电源', desc: '燃料驱动，出力人为可控，支持启停' }
    ]
  },
  ESS: {
    hint: '充电等效负荷走负荷侧申报；放电等效电源走电源侧申报。',
    subs: [
      { name: '充电状态', desc: '等效负荷，走负荷侧申报' },
      { name: '放电状态', desc: '等效电源，走电源侧申报' }
    ]
  },
  COMPOSITE: {
    hint: '非单一物理设备，是聚合商把多类资源打包成统一出口的逻辑单元。',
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

const tickers = [
  '工业负荷 18:00–21:00 可调窗口开启，申报 1.25 MW',
  '分布式光伏今日发电完成率 92%，并网正常',
  '储能电站 SOC 68%，可支撑约 45 分钟快速响应',
  '充电设施有序充电执行中，响应率 94%',
  '本月净收益较上月回升，详情见收益测算模块'
]

const typeMeta = {
  LOAD: { label: '负荷', short: '负', bg: 'linear-gradient(145deg,#0a2a48 0%,#1a6fa8 55%,#164a8a 100%)' },
  PV: { label: '光伏', short: '光', bg: 'linear-gradient(145deg,#0a3a36 0%,#1aa8a0 55%,#0f6b60 100%)' },
  STORAGE: { label: '储能', short: '储', bg: 'linear-gradient(145deg,#0d2a28 0%,#2a8f6e 55%,#1a5c48 100%)' },
  CHARGE: { label: '充电桩', short: '充', bg: 'linear-gradient(145deg,#0a3d32 0%,#2f9f78 55%,#0f5f48 100%)' }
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

// 全局序号计数器：同一城市多个户号按出现顺序在基点周围错开，避免完全重叠
const _cityIndex = {}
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
  if (tag === 'LOAD' || tag === 'CHARGE') return 'LOAD'
  return 'LOAD'
}

function buildSitesFromMeters(meters) {
  const list = (meters || []).map((m, idx) => {
    const meta = typeMeta[m.resourceType] || typeMeta.LOAD
    const coord = resolveCoord(m)
    const agg = Number(m.aggregateMw || m.ratedMw || 0)
    const down = Number(m.maxDownMw || 0)
    const up = Number(m.maxUpMw || 0)
    const tag = m.resourceType || 'LOAD'
    let sub = { key: 'flex', label: meta.label }
    if (tag === 'LOAD') sub = classifyLoadSub(agg, down)
    else if (tag === 'CHARGE') sub = { key: 'flex', label: '柔性可调负荷' }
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
  let rows = []
  if (cat === 'COMPOSITE') {
    const byCust = {}
    sites.value.forEach(s => {
      const key = s.customerName || s.name
      if (!byCust[key]) {
        byCust[key] = {
          name: key,
          subLabel: '复合聚合单元',
          tags: new Set(),
          score: 0,
          siteName: s.name
        }
      }
      byCust[key].score += Number(s.score || s.aggMw || 0)
      byCust[key].tags.add(s.tag)
      if ((s.score || 0) > (byCust[key]._best || 0)) {
        byCust[key]._best = s.score || 0
        byCust[key].siteName = s.name
      }
    })
    rows = Object.values(byCust)
      .filter(r => r.tags.size >= 1)
      .map(r => ({
        name: r.siteName,
        displayName: r.name,
        subLabel: r.tags.size > 1 ? `复合·${r.tags.size}类` : '聚合单元',
        score: r.score
      }))
  } else {
    rows = sites.value
      .filter(s => s.category === cat || (!s.category && siteCategory(s.tag) === cat))
      .map(s => ({
        name: s.name,
        displayName: s.name,
        subLabel: s.subLabel || typeMeta[s.tag]?.label || s.tag,
        score: Number(s.score != null ? s.score : Math.max(s.aggMw || 0, s.downMw || 0))
      }))
  }
  rows.sort((a, b) => b.score - a.score)
  const max = rows[0]?.score || 1
  return rows.map(r => ({
    name: r.name,
    subLabel: r.subLabel,
    scoreText: r.score.toFixed(2),
    scoreUnit: 'MW',
    barPct: Math.max(6, Math.round((r.score / max) * 100))
  }))
})

function syncSiteCoords(list) {
  Object.keys(siteCoords).forEach(k => delete siteCoords[k])
  list.forEach(s => {
    if (s.coord) siteCoords[s.name] = s.coord
  })
}

const currentSite = computed(() => sites.value.find(s => s.name === activeSite.value) || sites.value[0])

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
  { label: '在线户号', value: '48', unit: '个' },
  { label: '聚合容量', value: '3.60', unit: 'MW' },
  { label: '今日削减', value: '1.28', unit: '千kWh' },
  { label: '执行成功率', value: '96', unit: '%' }
])

const typeMap = { LOAD: '负荷', PV: '光伏', STORAGE: '储能', CHARGE: '充电桩' }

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

function selectSite(name) {
  activeSite.value = name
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
      radius: ['60%', '88%'],
      center: ['50%', '50%'],
      padAngle: 3,
      label: { color: '#c5e3ff', fontSize: 13, formatter: '{b|{b}}\n{d|{d}%}', rich: { b: { fontSize: 13, color: '#9ecbff' }, d: { fontSize: 14, color: '#fff', fontWeight: 700 } } },
      labelLine: { length: 6, length2: 8, lineStyle: { color: 'rgba(30,180,255,.45)' } },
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

function showSiteCard(name, pixel) {
  if (!name || !sites.value.some(s => s.name === name)) return
  activeSite.value = name
  cardVisible.value = true
  nextTick(() => positionCardNear(name, pixel))
}

function hideSiteCard() {
  cardVisible.value = false
}

function bindMapInteraction() {
  mapChart.off('click')
  mapChart.off('mouseover')
  mapChart.off('mouseout')
  mapChart.off('globalout')
  mapChart.off('georoam')
  mapChart.on('mouseover', params => {
    if (params.seriesType !== 'effectScatter' && params.componentSubType !== 'effectScatter') return
    showSiteCard(params.name, mapEventPixel(params))
  })
  mapChart.on('mouseout', params => {
    if (params.seriesType !== 'effectScatter' && params.componentSubType !== 'effectScatter') return
    hideSiteCard()
  })
  mapChart.on('globalout', () => {
    hideSiteCard()
  })
  mapChart.on('georoam', () => {
    if (cardVisible.value && activeSite.value) {
      positionCardNear(activeSite.value)
    }
  })
}

function renderShanxiMap() {
  initCharts()
  const list = sites.value || []
  const nodes = list.map(s => ({
    name: s.name,
    value: [s.coord[0], s.coord[1], s.size || 18]
  }))
  const lineData = []
  for (let i = 0; i < nodes.length - 1; i++) {
    lineData.push({ coords: [nodes[i].value.slice(0, 2), nodes[i + 1].value.slice(0, 2)] })
  }
  mapChart.setOption({
    backgroundColor: 'transparent',
    geo: {
      map: 'shanxi',
      roam: true,
      zoom: 1.08,
      scaleLimit: { min: 0.6, max: 8 },
      layoutCenter: ['50%', '52%'],
      layoutSize: '96%',
      label: {
        show: true,
        color: 'rgba(180, 210, 235, .55)',
        fontSize: 13
      },
      itemStyle: {
        areaColor: {
          type: 'radial', x: 0.5, y: 0.5, r: 0.8,
          colorStops: [
            { offset: 0, color: 'rgba(28,110,190,.72)' },
            { offset: 1, color: 'rgba(8,36,78,.62)' }
          ]
        },
        borderColor: 'rgba(48,220,255,.35)',
        borderWidth: 0.8,
        shadowColor: 'rgba(48,220,255,.28)',
        shadowBlur: 22
      },
      emphasis: {
        itemStyle: {
          areaColor: 'rgba(48,220,255,.32)',
          shadowBlur: 28,
          shadowColor: 'rgba(48,220,255,.45)'
        },
        label: { show: true, color: '#e8f6ff', fontSize: 14 }
      }
    },
    series: [
      {
        type: 'lines',
        coordinateSystem: 'geo',
        zlevel: 1,
        effect: { show: true, period: 4, trailLength: 0.6, color: '#9ae6ff', symbolSize: 3.5 },
        lineStyle: { color: 'rgba(80,210,255,.28)', width: 1.2, curveness: 0.28 },
        data: lineData
      },
      {
        type: 'effectScatter',
        coordinateSystem: 'geo',
        zlevel: 2,
        data: nodes.map(n => ({ name: n.name, value: n.value })),
        symbolSize: v => Math.max(14, v[2] / 1.35),
        rippleEffect: { brushType: 'stroke', scale: 4, period: 2.6 },
        itemStyle: {
          color: '#4ecf9a',
          shadowBlur: 8,
          shadowColor: 'rgba(78,207,154,.4)'
        },
        label: {
          show: true,
          formatter: '{b}',
          position: 'right',
          color: '#e8f0f8',
          fontSize: 15,
          fontWeight: 600,
          textBorderColor: 'rgba(0,16,36,.85)',
          textBorderWidth: 2
        },
        emphasis: { scale: true },
        tooltip: { show: false }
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
    syncSiteCoords(built)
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

    tickers.splice(0, tickers.length,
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
  font-size: 16px;
  letter-spacing: 3px;
  font-family: "D-DIN", sans-serif;
  color: rgba(196, 243, 254, 1);
  margin-top: 2px;
}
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
}
.map-glow {
  pointer-events: none;
  position: absolute;
  left: 50%; top: 52%;
  width: 70%; height: 70%;
  transform: translate(-50%, -50%);
  background: radial-gradient(circle, rgba(48, 220, 255, 0.18), transparent 68%);
  z-index: 0;
}
.map-chart {
  position: absolute;
  left: 8px; right: 8px;
  top: 40px; bottom: 8px;
  z-index: 1;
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
  width: 280px;
  background: rgba(6, 18, 40, 0.78);
  border: 1px solid rgba(48, 220, 255, 0.2);
  border-radius: 12px;
  backdrop-filter: blur(14px);
  box-shadow: 0 14px 36px rgba(0, 12, 40, 0.45), 0 0 24px rgba(48, 220, 255, 0.08);
  overflow: hidden;
}
.sc-pic {
  padding: 12px 14px;
  border-bottom: 1px solid rgba(48, 220, 255, 0.12);
}
.sc-pic strong { display: block; color: #fff; font-size: 18px; margin-bottom: 4px; }
.sc-pic span { font-size: 14px; color: rgba(196, 243, 254, 0.7); }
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