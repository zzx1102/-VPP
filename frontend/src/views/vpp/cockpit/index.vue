<template>
<!-- VPP-MODULE: 运营驾驶舱：全屏 KPI与趋势展示 -->
  <div class="screen-viewport" ref="boxRef">
    <div class="screen" :style="stageStyle" :class="{ full: isFull }">
    <div class="screen-bg">
      <div class="vignette"></div>
    </div>

    <div class="outer-frame">
      <i class="of tl"></i><i class="of tr"></i><i class="of bl"></i><i class="of br"></i>
    </div>

    <header class="hd">
      <div class="hd-deco"></div>
      <div class="hd-side left">
        <span class="status-dot" title="在线"></span>
        <span class="nav-item active">运营总览</span>
        <span class="nav-item" @click="goBackend('/resource/customer')">资源管理</span>
      </div>

      <div class="hd-center">
        <div class="title-block">
          <h1>聚能云枢 · 虚拟电厂运营驾驶舱</h1>
          <p>调控监测 · 资源聚合 · 收益复盘</p>
        </div>
      </div>

      <div class="hd-side right">
        <span class="nav-item" @click="goBackend('/control/plan')">调控管理</span>
        <span class="nav-item" @click="loadData">刷新</span>
        <span class="clock">{{ nowText }}</span>
        <button class="fs-btn" @click="toggleFull">{{ isFull ? '退出全屏' : '全屏' }}</button>
        <button class="fs-btn ghost" @click="goBackend('/resource/customer')">退出</button>
      </div>
    </header>

    <main class="body">
      <section class="col left">
        <div class="panel">
          <TechFrame />
          <div class="p-title"><span>聚合资源</span></div>
          <div class="gallery">
            <div
              v-for="s in sites"
              :key="s.name"
              class="g-item"
              :class="{ on: activeSite === s.name }"
              @click="selectSite(s.name)"
            >
              <div class="g-pic" :style="{ background: s.bg }">
                <em>{{ s.short }}</em>
              </div>
              <span>{{ s.name }}</span>
            </div>
          </div>
        </div>

        <div class="panel grow">
          <TechFrame />
          <div class="p-title"><span>可调能力规模</span></div>
          <div ref="scaleRef" class="chart"></div>
        </div>

        <div class="panel grow">
          <TechFrame />
          <div class="p-title"><span>负荷调控分析</span></div>
          <div ref="hBarRef" class="chart"></div>
        </div>

        <div class="panel grow">
          <TechFrame />
          <div class="p-title"><span>资源结构</span></div>
          <div ref="pieRef" class="chart"></div>
        </div>
      </section>

      <section class="col center">
        <div class="digitals">
          <div class="digital-box">
            <div class="d-label">累计调控电量<small>kWh</small></div>
            <div class="d-digits">
              <span v-for="(ch, i) in flopA" :key="'a'+i" class="digit">
                <b>{{ ch }}</b>
              </span>
            </div>
          </div>
          <div class="digital-box">
            <div class="d-label">累计净收益<small>元</small></div>
            <div class="d-digits">
              <span v-for="(ch, i) in flopB" :key="'b'+i" class="digit amber">
                <b>{{ ch }}</b>
              </span>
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
          <TechFrame thick />
          <div class="p-title center-t">
            <span>山西聚合资源分布</span>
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

      <section class="col right">
        <div class="panel">
          <TechFrame />
          <div class="p-title"><span>平台说明</span></div>
          <div class="intro">
            <div class="intro-pic">
              <span>VPP</span>
            </div>
            <p>
              聚合可调负荷、光伏、储能与充电设施，支持能力申报、调控执行与收益测算。
              本页汇总：聚合容量、今日计划、执行成功率、累计调控电量与净收益；左侧看资源结构，右侧看趋势与综合效益。
            </p>
          </div>
        </div>

        <div class="panel grow">
          <TechFrame />
          <div class="p-title"><span>聚合容量趋势</span></div>
          <div ref="capRef" class="chart"></div>
        </div>

        <div class="panel">
          <TechFrame />
          <div class="p-title"><span>调控执行进度</span></div>
          <div class="progress-list">
            <div class="pg" v-for="p in progresses" :key="p.name">
              <div class="pg-top">
                <span>{{ p.name }}</span>
                <em>{{ p.pct }}%</em>
              </div>
              <div class="pg-track">
                <div class="pg-fill" :style="{ width: p.pct + '%' }">
                  <i></i>
                </div>
                <div class="pg-seg"></div>
              </div>
            </div>
          </div>
        </div>

        <div class="panel">
          <TechFrame />
          <div class="p-title"><span>综合效益</span></div>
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
      </section>
    </main>

    <footer class="ticker">
      <div class="ticker-label">值班信息</div>
      <div class="ticker-track">
        <div class="ticker-run">
          <span v-for="(t, i) in tickers" :key="'a'+i">{{ t }}</span>
          <span v-for="(t, i) in tickers" :key="'b'+i">{{ t }}</span>
        </div>
      </div>
      <div class="ticker-meta">聚合容量 {{ aggMw }} MW · 今日计划 {{ planCnt }} · 成功率 {{ okRate }}%</div>
    </footer>
    </div>
  </div>
</template>


/** 运营驾驶舱：全屏 KPI与趋势展示 */
<script setup name="Cockpit">
import { defineComponent, h } from 'vue'
import * as echarts from 'echarts'
import { getCockpitSummary } from '@/api/vpp/cockpit'
import useTagsViewStore from '@/store/modules/tagsView'

const TechFrame = defineComponent({
  name: 'TechFrame',
  props: { thick: Boolean },
  setup(props) {
    return () => h('div', { class: ['tech-frame', props.thick ? 'thick' : ''] }, [
      h('i', { class: 'c tl' }), h('i', { class: 'c tr' }),
      h('i', { class: 'c bl' }), h('i', { class: 'c br' }),
      h('i', { class: 'e top' }), h('i', { class: 'e bot' }),
      h('i', { class: 'e left' }), h('i', { class: 'e right' })
    ])
  }
})

const router = useRouter()
const boxRef = ref(null)
const scaleRef = ref(null)
const hBarRef = ref(null)
const pieRef = ref(null)
const mapRef = ref(null)
const capRef = ref(null)

let scaleChart, hBarChart, pieChart, mapChart, capChart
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
    name: '工业负荷', short: '负', tag: 'LOAD', desc: '工商业可调负荷集群',
    coord: [112.55, 37.87], size: 28,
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

function buildSitesFromMeters(meters) {
  const list = (meters || []).map((m, idx) => {
    const meta = typeMeta[m.resourceType] || typeMeta.LOAD
    const coord = resolveCoord(m)
    const agg = Number(m.aggregateMw || m.ratedMw || 0)
    const down = Number(m.maxDownMw || 0)
    const up = Number(m.maxUpMw || 0)
    return {
      name: m.meterName || m.meterNo || ('资源' + (idx + 1)),
      short: meta.short,
      tag: m.resourceType || 'LOAD',
      desc: (m.customerName || '') + ' · ' + (m.address || meta.label),
      coord,
      size: Math.max(12, Math.min(32, agg * 18 + 10)),
      bg: meta.bg,
      meterId: m.meterId,
      metrics: [
        { k: '聚合容量', v: agg.toFixed(3) + ' MW' },
        { k: '最大下调', v: down.toFixed(3) + ' MW' },
        { k: '最大上调', v: up.toFixed(3) + ' MW' },
        { k: '户号编码', v: m.meterNo || '-' },
        { k: '地址', v: m.address || '-' },
        { k: '资源类型', v: meta.label }
      ]
    }
  })
  return list.length ? list : [...fallbackSites]
}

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
  ;[scaleChart, hBarChart, pieChart, mapChart, capChart].forEach(c => {
    try { if (c) c.dispose() } catch (e) { /* ignore dispose errors */ }
  })
  scaleChart = hBarChart = pieChart = mapChart = capChart = null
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
    axisLabel: { color: 'rgba(158,203,255,.85)', fontSize: 10 },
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
  if (!scaleChart && scaleRef.value) scaleChart = echarts.init(scaleRef.value)
  if (!hBarChart && hBarRef.value) hBarChart = echarts.init(hBarRef.value)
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
  const controlByType = payload?.controlByType || []
  const todayLoad = payload?.todayLoad || []
  const controlTrend = payload?.controlTrend || []
  const revenueTrend = payload?.revenueTrend || []

  const order = ['LOAD', 'PV', 'STORAGE', 'CHARGE']
  const labels = order.map(k => typeMap[k] || k)
  const typeIndex = {}
  order.forEach((k, i) => { typeIndex[k] = i })

  const declareData = order.map(() => 0)
  const execData = order.map(() => 0)
  types.forEach(t => {
    const i = typeIndex[t.name]
    if (i == null) return
    declareData[i] = num(t.maxDownMw || t.aggregateMw)
  })
  controlByType.forEach(t => {
    const i = typeIndex[t.name]
    if (i == null) return
    declareData[i] = Math.max(declareData[i], num(t.targetMw))
    execData[i] = num(t.execMw)
  })
  // if no control yet, show declare as soft exec preview
  if (execData.every(v => v === 0)) {
    execData.forEach((_, i) => { execData[i] = +(declareData[i] * 0.9).toFixed(3) })
  }

  scaleChart.setOption({
    tooltip: { trigger: 'axis', backgroundColor: 'rgba(4,20,45,.92)', borderColor: '#1ec8ff', textStyle: { color: '#d7ecff', fontSize: 11 } },
    legend: { data: ['可调能力', '实际执行'], top: 0, right: 0, textStyle: { color: '#8fc3ef', fontSize: 10 }, itemWidth: 8, itemHeight: 8, icon: 'roundRect' },
    grid: { left: 36, right: 8, top: 28, bottom: 22 },
    xAxis: { type: 'category', data: labels, ...axisStyle(), axisLabel: { color: 'rgba(158,203,255,.85)', fontSize: 9, interval: 0 } },
    yAxis: { type: 'value', ...axisStyle(), name: 'MW', nameTextStyle: { color: '#7eb6e8', fontSize: 10 }, splitNumber: 4 },
    series: [
      {
        name: '可调能力', type: 'bar', barWidth: 9, barGap: '40%',
        data: declareData,
        itemStyle: { borderRadius: [2, 2, 0, 0], color: grad('rgba(58,160,216,.9)', 'rgba(58,160,216,.18)') }
      },
      {
        name: '实际执行', type: 'bar', barWidth: 9,
        data: execData,
        itemStyle: { borderRadius: [2, 2, 0, 0], color: grad('rgba(60,184,137,.9)', 'rgba(60,184,137,.15)') }
      }
    ]
  }, true)

  const planBars = order.map((_, i) => +(declareData[i] * 1000).toFixed(0))
  const actualBars = order.map((_, i) => +(execData[i] * 1000).toFixed(0))
  hBarChart.setOption({
    tooltip: { trigger: 'axis', backgroundColor: 'rgba(4,20,45,.92)', borderColor: '#1ec8ff', textStyle: { color: '#d7ecff', fontSize: 11 } },
    legend: { data: ['计划(kW)', '实际(kW)'], top: 0, right: 0, textStyle: { color: '#8fc3ef', fontSize: 10 }, itemWidth: 8, itemHeight: 8, icon: 'roundRect' },
    grid: { left: 56, right: 14, top: 28, bottom: 6 },
    xAxis: { type: 'value', ...axisStyle(), splitNumber: 3 },
    yAxis: { type: 'category', data: labels.slice().reverse(), ...axisStyle() },
    series: [
      {
        name: '计划(kW)', type: 'bar', data: planBars.slice().reverse(), barWidth: 7,
        itemStyle: { borderRadius: 2, color: grad('rgba(30,200,255,.2)', 'rgba(30,200,255,.9)') }
      },
      {
        name: '实际(kW)', type: 'bar', data: actualBars.slice().reverse(), barWidth: 7,
        itemStyle: { borderRadius: 2, color: grad('rgba(245,197,66,.15)', 'rgba(245,197,66,.95)') }
      }
    ]
  }, true)

  const pieData = (types && types.length)
    ? types.map(i => ({ name: typeMap[i.name] || i.name, value: num(i.aggregateMw || i.value, 1) }))
    : [{ name: '暂无资源', value: 1 }]
  pieChart.setOption({
    color: ['#1ec8ff', '#3dff9a', '#3cb889', '#f5c542'],
    tooltip: { trigger: 'item', backgroundColor: 'rgba(4,20,45,.92)', borderColor: '#1ec8ff', textStyle: { color: '#d7ecff', fontSize: 11 } },
    series: [{
      type: 'pie',
      radius: ['52%', '72%'],
      center: ['50%', '54%'],
      padAngle: 3,
      label: { color: '#c5e3ff', fontSize: 10, formatter: '{b|{b}}\n{d|{d}%}', rich: { b: { fontSize: 10, color: '#9ecbff' }, d: { fontSize: 11, color: '#fff', fontWeight: 700 } } },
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
      top: '48%',
      children: [
        { type: 'text', style: { text: '资源', fill: '#8fc3ef', fontSize: 11, textAlign: 'center' }, left: 'center' },
        { type: 'text', style: { text: '结构', fill: '#e8f6ff', fontSize: 13, fontWeight: 700, textAlign: 'center' }, top: 14, left: 'center' }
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

  capChart.setOption({
    tooltip: { trigger: 'axis', backgroundColor: 'rgba(4,20,45,.92)', borderColor: '#1ec8ff', textStyle: { color: '#d7ecff', fontSize: 11 } },
    legend: { data: legend, top: 0, right: 0, textStyle: { color: '#8fc3ef', fontSize: 10 }, itemWidth: 10, itemHeight: 2, icon: 'rect' },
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
        fontSize: 10
      },
      itemStyle: {
        areaColor: {
          type: 'radial', x: 0.5, y: 0.5, r: 0.8,
          colorStops: [
            { offset: 0, color: 'rgba(28,110,190,.72)' },
            { offset: 1, color: 'rgba(8,36,78,.62)' }
          ]
        },
        borderColor: '#4cc9ff',
        borderWidth: 1.2,
        shadowColor: 'rgba(40,180,255,.65)',
        shadowBlur: 18
      },
      emphasis: {
        itemStyle: {
          areaColor: 'rgba(50,170,255,.5)',
          shadowBlur: 24,
          shadowColor: 'rgba(80,200,255,.8)'
        },
        label: { show: true, color: '#e8f6ff', fontSize: 11 }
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
          fontSize: 12,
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
      label: { show: true, color: '#e8f6ff', fontSize: 11, position: 'bottom' },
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
  ;[scaleChart, hBarChart, pieChart, mapChart, capChart].forEach(c => c && c.resize())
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
.screen-viewport {
  width: 100vw;
  height: 100vh;
  overflow: hidden;
  background: #01060f;
  position: relative;
}
.screen {
  --cyan: #3aa0d8;
  --mint: #3cb889;
  --amber: #d4a84b;
  --line: rgba(70, 140, 190, .38);
  --panel: rgba(8, 28, 52, .88);
  --digit-font: 'Segoe UI', 'Microsoft YaHei', sans-serif;
  position: absolute;
  transform-origin: left top;
  overflow: hidden;
  color: #c8dced;
  background: #061525;
  display: flex;
  flex-direction: column;
  padding: 10px 16px 10px;
  box-sizing: border-box;
  font-family: 'Microsoft YaHei', 'PingFang SC', 'Segoe UI', sans-serif;
}
.screen.full {
  /* fullscreen handled by viewport */
}

.screen-bg { pointer-events: none; position: absolute; inset: 0; overflow: hidden; }
.vignette {
  position: absolute; inset: 0;
  background:
    radial-gradient(90% 70% at 50% 30%, rgba(20,60,100,.25), transparent 65%),
    linear-gradient(180deg, #071a2e 0%, #061525 55%, #040f1c 100%);
}
.outer-frame { pointer-events: none; position: absolute; inset: 6px; z-index: 5; }
.outer-frame .of {
  position: absolute;
  width: 16px; height: 16px;
  border: 1px solid rgba(90, 170, 210, .55);
}
.outer-frame .tl { left: 0; top: 0; border-right: 0; border-bottom: 0; }
.outer-frame .tr { right: 0; top: 0; border-left: 0; border-bottom: 0; }
.outer-frame .bl { left: 0; bottom: 0; border-right: 0; border-top: 0; }
.outer-frame .br { right: 0; bottom: 0; border-left: 0; border-top: 0; }
.status-dot {
  width: 8px; height: 8px; border-radius: 50%;
  background: #3cb889;
  margin-right: 4px;
  box-shadow: 0 0 0 3px rgba(60,184,137,.2);
}
.fs-btn.ghost {
  background: transparent;
  border-color: rgba(255,255,255,.2);
  color: #9ecbff;
  box-shadow: none;
  clip-path: none;
  border-radius: 2px;
}
.fs-btn.ghost:hover { border-color: var(--cyan); color: #fff; }
.ticker {
  position: relative;
  z-index: 2;
  flex-shrink: 0;
  height: 34px;
  margin-top: 8px;
  display: grid;
  grid-template-columns: 72px 1fr 300px;
  align-items: center;
  gap: 10px;
  border: 1px solid rgba(70,140,190,.3);
  background: rgba(6, 22, 40, .85);
  padding: 0 10px;
}
.ticker-label {
  font-size: 12px;
  font-weight: 600;
  color: #8eb6d4;
  text-align: center;
  border-right: 1px solid rgba(70,140,190,.25);
}
.ticker-track { overflow: hidden; white-space: nowrap; }
.ticker-run {
  display: inline-flex;
  gap: 48px;
  animation: marquee 28s linear infinite;
}
.ticker-run span { font-size: 12px; color: #b7d8f7; }
.ticker-meta {
  font-size: 12px;
  color: #7eb6e8;
  text-align: right;
  font-variant-numeric: tabular-nums;
}
@keyframes marquee {
  from { transform: translateX(0); }
  to { transform: translateX(-50%); }
}
.hd, .body, .panel, .digitals, .map-panel { position: relative; z-index: 1; }

.hd {
  height: 78px;
  display: grid;
  grid-template-columns: 1fr 1.55fr 1fr;
  align-items: center;
  flex-shrink: 0;
  position: relative;
}
.hd-deco {
  position: absolute;
  left: 0; right: 0; bottom: 0;
  height: 2px;
  background: linear-gradient(90deg, transparent 2%, rgba(30,200,255,.15) 18%, rgba(30,200,255,.85) 50%, rgba(30,200,255,.15) 82%, transparent 98%);
  box-shadow: 0 0 12px rgba(30,200,255,.45);
}
.hd-deco::before, .hd-deco::after {
  content: '';
  position: absolute;
  top: -3px;
  width: 8px; height: 8px;
  background: var(--cyan);
  transform: rotate(45deg);
  box-shadow: 0 0 10px var(--cyan);
}
.hd-deco::before { left: 18%; }
.hd-deco::after { right: 18%; }
.hd-side { display: flex; align-items: center; gap: 16px; }
.hd-side.right { justify-content: flex-end; gap: 12px; }
.nav-item {
  position: relative;
  font-size: 13px;
  color: rgba(158, 203, 255, .75);
  cursor: pointer;
  padding: 6px 2px;
  transition: color .2s;
}
.nav-item:hover, .nav-item.active {
  color: #eef6ff;
}
.nav-item.active::after {
  content: '';
  position: absolute; left: 0; right: 0; bottom: 0;
  height: 2px;
  background: var(--cyan);
  opacity: .85;
}
.clock {
  color: #9ecbff;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  padding: 4px 8px;
  border: 1px solid rgba(70,140,190,.28);
  background: rgba(6, 22, 40, .6);
}
.fs-btn {
  border: 1px solid rgba(70,160,200,.5);
  background: rgba(16, 56, 96, .75);
  color: #e8f6ff;
  padding: 5px 12px;
  cursor: pointer;
  font-size: 12px;
  border-radius: 2px;
}
.fs-btn:hover {
  color: #fff;
  border-color: #7db8d8;
  background: rgba(24, 72, 118, .85);
}

.hd-center {
  display: flex;
  align-items: center;
  justify-content: center;
  min-width: 0;
}
.title-block {
  text-align: center;
  padding: 4px 12px;
  min-width: 0;
}
.title-block h1 {
  margin: 0;
  font-size: clamp(18px, 2vw, 26px);
  font-weight: 700;
  letter-spacing: 2px;
  white-space: nowrap;
  color: #e8f3fb;
}
.title-block p {
  margin: 4px 0 0;
  font-size: 12px;
  color: rgba(140, 180, 210, .85);
  letter-spacing: 1px;
}

.body {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: 1.02fr 1.55fr 1.02fr;
  gap: 12px;
  padding-bottom: 2px;
}
.col {
  min-width: 0;
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.panel, .map-panel {
  background: var(--panel);
  border: 1px solid var(--line);
  padding: 10px 12px 8px;
  position: relative;
}
.panel.grow { flex: 1; min-height: 0; display: flex; flex-direction: column; }

.tech-frame { pointer-events: none; position: absolute; inset: 0; z-index: 2; }
.tech-frame .c {
  position: absolute;
  width: 10px; height: 10px;
  border: 1px solid rgba(90, 170, 210, .55);
}
.tech-frame.thick .c { width: 12px; height: 12px; }
.tech-frame .tl { left: -1px; top: -1px; border-right: 0; border-bottom: 0; }
.tech-frame .tr { right: -1px; top: -1px; border-left: 0; border-bottom: 0; }
.tech-frame .bl { left: -1px; bottom: -1px; border-right: 0; border-top: 0; }
.tech-frame .br { right: -1px; bottom: -1px; border-left: 0; border-top: 0; }
.tech-frame .e { display: none; }

.p-title {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 6px;
  flex-shrink: 0;
  position: relative;
  z-index: 3;
}
.p-title span {
  font-size: 14px;
  font-weight: 600;
  color: #e4eef8;
  padding-left: 10px;
  position: relative;
  letter-spacing: .5px;
}
.p-title span::before {
  content: '';
  position: absolute; left: 0; top: 4px;
  width: 3px; height: 12px;
  background: var(--cyan);
}
.p-title em { display: none; }
.p-title.center-t {
  justify-content: center;
  flex-direction: column;
  align-items: center;
  gap: 2px;
}
.p-title.center-t span { padding-left: 0; }
.p-title.center-t span::before { display: none; }

.chart { flex: 1; min-height: 112px; width: 100%; position: relative; z-index: 1; }

.gallery {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
  position: relative;
  z-index: 1;
}
.g-item {
  text-align: center;
  cursor: pointer;
  color: #8fc3ef;
  font-size: 11px;
  transition: .25s;
}
.g-item.on, .g-item:hover { color: #fff; transform: translateY(-2px); }
.g-pic {
  height: 54px;
  margin-bottom: 5px;
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
  overflow: hidden;
  border: 1px solid rgba(70,140,190,.3);
}
.g-item.on .g-pic {
  border-color: var(--cyan);
}
.g-pic em {
  font-style: normal;
  font-size: 18px;
  font-weight: 700;
  color: rgba(255,255,255,.92);
  z-index: 1;
}
.g-pic b { display: none; }

.digitals {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 28px;
  flex-shrink: 0;
  padding: 6px 20px 4px;
}
.kpi-strip {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 10px;
  flex-shrink: 0;
  margin: 4px 4px 8px;
  position: relative;
  z-index: 2;
}
.kpi-cell {
  text-align: center;
  padding: 8px 6px;
  background: linear-gradient(180deg, rgba(12,48,92,.55), rgba(6,22,48,.4));
  border: 1px solid rgba(40,140,220,.35);
  box-shadow: inset 0 0 16px rgba(30,140,255,.08);
  clip-path: polygon(8px 0, calc(100% - 8px) 0, 100% 8px, 100% calc(100% - 8px), calc(100% - 8px) 100%, 8px 100%, 0 calc(100% - 8px), 0 8px);
}
.kpi-cell span {
  display: block;
  font-size: 11px;
  color: #7eb6e8;
  margin-bottom: 4px;
}
.kpi-cell strong {
  font-family: var(--digit-font);
  font-size: 20px;
  color: #e8f6ff;
  text-shadow: 0 0 10px rgba(30,200,255,.45);
}
.kpi-cell small {
  font-size: 11px;
  color: #6ea4d6;
  margin-left: 3px;
  font-weight: 500;
}
.digital-box { text-align: center; }
.d-label {
  color: #b0cce0;
  font-size: 13px;
  margin-bottom: 8px;
  letter-spacing: .5px;
}
.d-label i { display: none; }
.d-label small { color: #6f8fa8; margin-left: 4px; font-size: 11px; }
.d-digits { display: inline-flex; gap: 6px; }
.digit {
  width: 38px; height: 50px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  position: relative;
  background: linear-gradient(180deg, rgba(18,52,88,.95), rgba(8,24,48,.98));
  border: 1px solid rgba(80,150,200,.45);
}
.digit::before {
  content: '';
  position: absolute; left: 0; right: 0; top: 50%;
  height: 1px;
  background: rgba(0,0,0,.4);
}
.digit b {
  font-family: var(--digit-font);
  font-size: 28px;
  font-weight: 700;
  color: #eaf4fb;
  position: relative;
  z-index: 1;
}
.digit.amber {
  border-color: rgba(212,168,75,.45);
}
.digit.amber b { color: #f3e6c4; }

.map-panel {
  flex: 1;
  min-height: 0;
  padding: 10px;
}
.map-glow {
  position: absolute;
  inset: 40px 10% 12%;
  background: radial-gradient(circle at 50% 48%, rgba(58,160,216,.1), transparent 62%);
  pointer-events: none;
  z-index: 0;
}
.map-chart { position: absolute; inset: 42px 8px 8px; z-index: 1; }

.site-card {
  position: absolute;
  width: 280px;
  background: rgba(6, 20, 38, .95);
  border: 1px solid rgba(70,150,200,.5);
  box-shadow: 0 8px 24px rgba(0,0,0,.4);
  overflow: hidden;
  z-index: 4;
  pointer-events: none;
  transition: left .25s ease, top .25s ease;
}
.sc-pic {
  height: 78px;
  display: flex;
  flex-direction: column;
  justify-content: flex-end;
  padding: 10px 12px;
  position: relative;
}
.sc-badge {
  position: absolute;
  top: 8px; right: 8px;
  font-size: 10px;
  font-weight: 800;
  letter-spacing: 1px;
  color: #04101f;
  background: var(--mint);
  padding: 1px 6px;
  box-shadow: 0 0 12px rgba(61,255,154,.55);
}
.sc-pic strong {
  font-size: 16px;
  color: #fff;
  text-shadow: 0 2px 10px rgba(0,0,0,.55);
}
.sc-pic span {
  font-size: 11px;
  color: rgba(230,245,255,.82);
  margin-top: 2px;
}
.sc-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 1px;
  background: rgba(40,120,200,.28);
}
.sc-grid > div {
  background: rgba(5, 20, 44, .96);
  padding: 7px 9px;
}
.sc-grid label {
  display: block;
  font-size: 10px;
  color: #7eb6e8;
}
.sc-grid b {
  font-size: 13px;
  color: var(--mint);
  font-weight: 700;
  text-shadow: 0 0 8px rgba(61,255,154,.35);
}
.card-fade-enter-active, .card-fade-leave-active { transition: all .35s ease; }
.card-fade-enter-from, .card-fade-leave-to { opacity: 0; transform: translateY(8px); }

.intro {
  display: grid;
  grid-template-columns: 78px 1fr;
  gap: 10px;
  align-items: center;
  position: relative;
  z-index: 1;
}
.intro-pic {
  height: 78px;
  position: relative;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid rgba(70,140,190,.35);
  background: linear-gradient(145deg, #0a3058, #061830);
}
.intro-pic span {
  font-family: var(--digit-font);
  font-size: 14px;
  font-weight: 700;
  color: #8ebad4;
}
.intro p {
  margin: 0;
  font-size: 12px;
  line-height: 1.7;
  color: #9ecbff;
}

.progress-list {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 8px 2px 10px;
  position: relative;
  z-index: 1;
}
.pg-top {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: #9ecbff;
  margin-bottom: 6px;
}
.pg-top em {
  font-style: normal;
  font-family: var(--digit-font);
  color: var(--cyan);
  font-weight: 700;
  text-shadow: 0 0 8px rgba(30,200,255,.55);
}
.pg-track {
  height: 12px;
  background: rgba(255,255,255,.05);
  border: 1px solid rgba(30,120,200,.35);
  position: relative;
  overflow: hidden;
}
.pg-fill {
  height: 100%;
  position: relative;
  background: linear-gradient(90deg, #0284c7, #22d3ee 55%, #4ade80);
  box-shadow: 0 0 14px rgba(34,211,238,.45);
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
  padding-bottom: 4px;
  position: relative;
  z-index: 1;
}
.benefit-list {
  grid-template-columns: 1fr;
  gap: 6px;
}
.benefit-list .b-item {
  display: grid;
  grid-template-columns: 30px 1fr 72px;
  align-items: center;
  gap: 8px;
}
.b-bar {
  height: 6px;
  background: rgba(255,255,255,.06);
  border: 1px solid rgba(30,120,200,.25);
  overflow: hidden;
}
.b-bar i {
  display: block;
  height: 100%;
  background: linear-gradient(90deg, #0284c7, #22d3ee);
  box-shadow: 0 0 8px rgba(34,211,238,.4);
}
.b-item {
  display: flex;
  gap: 8px;
  align-items: center;
  padding: 8px;
  background: linear-gradient(135deg, rgba(10, 48, 92, .55), rgba(6, 24, 52, .4));
  border: 1px solid rgba(30,120,200,.3);
  transition: .25s;
}
.b-item:hover {
  border-color: rgba(30,200,255,.55);
  box-shadow: 0 0 14px rgba(30,160,255,.2);
}
.b-icon {
  width: 30px; height: 30px; flex-shrink: 0;
  border-radius: 50%;
  display: flex; align-items: center; justify-content: center;
  background: radial-gradient(circle at 35% 35%, #7dd3fc, #0369a1);
  box-shadow: 0 0 12px rgba(30,200,255,.45);
  position: relative;
}
.b-icon span {
  width: 10px; height: 10px;
  border: 1.5px solid rgba(255,255,255,.85);
  border-radius: 50%;
}
.b-icon.i2 { background: radial-gradient(circle at 35% 35%, #86efac, #047857); }
.b-icon.i3 { background: radial-gradient(circle at 35% 35%, #fde68a, #b45309); }
.b-icon.i4 { background: radial-gradient(circle at 35% 35%, #7dd3c0, #1a6b52); }
.b-txt span { display: block; font-size: 11px; color: #7eb6e8; }
.b-txt strong { font-size: 15px; color: #eef7ff; font-weight: 800; }
.b-txt small { font-size: 10px; color: #6ea4d6; margin-left: 2px; font-weight: 500; }

@media (max-width: 1400px) {
  .digit { width: 30px; height: 42px; }
  .digit b { font-size: 22px; }
  .gallery { grid-template-columns: repeat(2, 1fr); }
}
</style>
