<template>
<!-- VPP-MODULE: 单日曲线：按负荷/电源/储能/聚合资源展示各自基线·实际·调控后 -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>{{ pageTitle }}</h3>
        <p>{{ pageDesc }}</p>
      </div>
    </div>

    <el-form :inline="true" class="query-card">
      <el-form-item label="资源类型">
        <el-radio-group v-model="resourceFilter" size="default" @change="onTypeFilterChange">
          <el-radio-button value="ALL">全部</el-radio-button>
          <el-radio-button v-for="t in resourceOptions" :key="t.value" :value="t.value">{{ t.label }}</el-radio-button>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="户号">
        <el-select v-model="query.meterId" filterable clearable placeholder="选择户号" style="width: 280px" @change="handleQuery(true)">
          <el-option-group v-for="g in meterGroups" :key="g.type" :label="g.label">
            <el-option v-for="m in g.meters" :key="m.meterId" :label="meterLabel(m)" :value="m.meterId" />
          </el-option-group>
        </el-select>
      </el-form-item>
      <el-form-item label="交易日">
        <el-date-picker v-model="query.tradeDate" type="date" value-format="YYYY-MM-DD" placeholder="选择日期" />
      </el-form-item>
      <el-form-item label="实时">
        <el-switch v-model="liveRefresh" active-text="自动刷新" inactive-text="手动" />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" :loading="loading" @click="handleQuery(false)">查询</el-button>
      </el-form-item>
    </el-form>

    <el-alert
      :title="effectHint"
      :type="stats.hasControl ? 'success' : 'info'"
      show-icon
      :closable="false"
      style="margin-bottom: 12px"
    />

    <div class="kpi-row" v-if="stats.ready">
      <div class="kpi">
        <div class="kpi-label">{{ labels.kpiActual }}</div>
        <div class="kpi-value">{{ fmt(stats.peakActual) }} <span>MW</span></div>
      </div>
      <div class="kpi">
        <div class="kpi-label">{{ labels.kpiAfter }}</div>
        <div class="kpi-value accent">{{ fmt(stats.peakAfter) }} <span>MW</span></div>
      </div>
      <div class="kpi">
        <div class="kpi-label">{{ labels.kpiCut }}</div>
        <div class="kpi-value">{{ fmt(stats.peakCut) }} <span>MW</span></div>
      </div>
      <div class="kpi">
        <div class="kpi-label">{{ labels.kpiSum }}</div>
        <div class="kpi-value">{{ fmt(stats.sumCut) }} <span>MW·点</span></div>
      </div>
      <div class="kpi muted">
        <div class="kpi-label">资源类型</div>
        <div class="kpi-value small">{{ currentTypeLabel }}</div>
      </div>
    </div>

    <el-card shadow="never" v-loading="loading">
      <div ref="chartRef" style="width: 100%; height: 420px"></div>
    </el-card>
  </div>
</template>

<script setup name="VppLoadDaily">
import { getDailyLoad, generateLoad } from '@/api/vpp/load'
import { meterOptions as fetchMeterOptions } from '@/api/vpp/meter'
import { listFlex, getFlex } from '@/api/vpp/flex'
import { initDemo } from '@/api/vpp/demo'
import * as echarts from 'echarts'
import { useRoute } from 'vue-router'

const { proxy } = getCurrentInstance()
const route = useRoute()
const meterOptions = ref([])
const resourceFilter = ref('ALL')
const loading = ref(false)
const initing = ref(false)
const liveRefresh = ref(false)
const lastRefresh = ref('')
const chartRef = ref(null)
let chart = null
let timer = null
const latestList = ref([])
const flexItems = ref([])
const flexStatus = ref('')

const FLEX_UP = '上调能力'
const FLEX_DOWN = '下调能力'

const resourceOptions = [
  { label: '负荷资源', value: 'LOAD' },
  { label: '电源资源', value: 'PV' },
  { label: '储能资源', value: 'STORAGE' },
  { label: '聚合资源', value: 'CHARGE' }
]

const TYPE_UI = {
  LOAD: {
    title: '单日负荷曲线',
    desc: '负荷资源：96 点基线 / 实际 / 调控后负荷，并叠加可调申报的上调/下调 MW。当天实测仅到当前时刻；可开实时刷新。',
    baseline: '基线负荷',
    actual: '实际负荷',
    after: '调控后负荷',
    kpiActual: '实际峰值',
    kpiAfter: '调控后峰值',
    kpiCut: '削峰量（峰值）',
    kpiSum: '调控时段累计削减',
    controlHint: '绿色「调控后负荷」低于蓝色「实际负荷」'
  },
  PV: {
    title: '单日电源出力曲线',
    desc: '电源资源：96 点基线 / 实际 / 调控后出力（限发），并叠加可调申报的上调/下调 MW。当天实测仅到当前时刻。',
    baseline: '基线出力',
    actual: '实际出力',
    after: '调控后出力',
    kpiActual: '实际峰值出力',
    kpiAfter: '调控后峰值',
    kpiCut: '限发削减（峰值）',
    kpiSum: '调控时段累计限发',
    controlHint: '绿色「调控后出力」低于蓝色「实际出力」表示限发生效'
  },
  STORAGE: {
    title: '单日储能功率曲线',
    desc: '储能资源：96 点基线 / 实际 / 调控后充放电功率，并叠加可调申报的上调/下调 MW。当天实测仅到当前时刻。',
    baseline: '基线功率',
    actual: '实际功率',
    after: '调控后功率',
    kpiActual: '实际峰值功率',
    kpiAfter: '调控后峰值',
    kpiCut: '调控变化（峰值）',
    kpiSum: '调控时段累计变化',
    controlHint: '绿色「调控后功率」相对蓝色「实际功率」反映充放电指令'
  },
  CHARGE: {
    title: '单日聚合资源曲线',
    desc: '聚合资源：多类打包出口的 96 点基线 / 实际 / 调控后功率，并叠加可调申报的上调/下调 MW。当天实测仅到当前时刻。',
    baseline: '基线功率',
    actual: '实际功率',
    after: '调控后功率',
    kpiActual: '实际峰值',
    kpiAfter: '调控后峰值',
    kpiCut: '削峰量（峰值）',
    kpiSum: '调控时段累计削减',
    controlHint: '绿色「调控后功率」低于蓝色「实际功率」'
  }
}

function todayStr() {
  const d = new Date()
  const p = n => String(n).padStart(2, '0')
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate())
}

const query = reactive({
  meterId: undefined,
  tradeDate: todayStr()
})

const selectedMeter = computed(() => meterOptions.value.find(m => m.meterId === query.meterId))

const currentType = computed(() => {
  const t = (selectedMeter.value?.resourceType || 'LOAD').toUpperCase()
  return TYPE_UI[t] ? t : 'LOAD'
})

const labels = computed(() => TYPE_UI[currentType.value])

const pageTitle = computed(() => labels.value.title)
const pageDesc = computed(() => labels.value.desc)
const currentTypeLabel = computed(() => resourceOptions.find(r => r.value === currentType.value)?.label || currentType.value)

const meterGroups = computed(() => {
  const list = meterOptions.value || []
  const filtered = resourceFilter.value === 'ALL'
    ? list
    : list.filter(m => (m.resourceType || 'LOAD').toUpperCase() === resourceFilter.value)
  return resourceOptions
    .map(opt => ({
      type: opt.value,
      label: opt.label,
      meters: filtered.filter(m => (m.resourceType || 'LOAD').toUpperCase() === opt.value)
    }))
    .filter(g => g.meters.length > 0)
})

const stats = computed(() => {
  const list = latestList.value || []
  if (!list.length) {
    return { ready: false, hasControl: false, peakActual: 0, peakAfter: 0, peakCut: 0, sumCut: 0 }
  }
  let peakActual = 0
  let peakAfter = 0
  let sumCut = 0
  let hasControl = false
  list.forEach(p => {
    if (p.actualMw == null && p.actualAfterMw == null) return
    const a = p.actualMw != null ? Number(p.actualMw) : 0
    const after = p.actualAfterMw != null ? Number(p.actualAfterMw) : a
    if (a > peakActual) peakActual = a
    if (after > peakAfter) peakAfter = after
    const cut = a - after
    if (cut > 0.0005) {
      hasControl = true
      sumCut += cut
    }
  })
  return {
    ready: true,
    hasControl,
    peakActual,
    peakAfter,
    peakCut: Math.max(0, peakActual - peakAfter),
    sumCut
  }
})

const hasFlex = computed(() => (flexItems.value || []).length > 0)

const effectHint = computed(() => {
  const isToday = query.tradeDate === todayStr()
  const typeName = currentTypeLabel.value
  const flexHint = hasFlex.value
    ? `曲线已叠加申报「${FLEX_UP} / ${FLEX_DOWN}」` +
      (flexStatus.value === 'SUBMITTED' ? '（已提交）' : flexStatus.value === 'DRAFT' ? '（草稿）' : '') + '。'
    : '该户号当日暂无可调能力申报，仅展示负荷曲线。'
  if (stats.value.hasControl) {
    return (isToday ? '当天实测已截断至当前时刻。' : '') +
      `【${typeName}】已检测到调控效果：${labels.value.controlHint}。` + flexHint
  }
  if (isToday) {
    return `【${typeName}】交易日为今天：基线全天；实际/调控后仅到当前时刻。开启实时刷新可逐步补点。` + flexHint
  }
  return `【${typeName}】无数据时自动按该资源类型生成 SIM 曲线；完成「调控计划 → 模拟下发」后可看调控效果。` + flexHint
})

function fmt(n) {
  if (n == null || Number.isNaN(n)) return '-'
  return Number(n).toFixed(3)
}

function meterLabel(m) {
  const type = resourceOptions.find(r => r.value === (m.resourceType || '').toUpperCase())?.label
  const name = (m.meterName || m.meterNo) + (m.meterNo ? ' (' + m.meterNo + ')' : '')
  return type ? `[${type}] ${name}` : name
}

function pointToLabel(i) {
  const h = Math.floor(i / 4)
  const m = (i % 4) * 15
  return String(h).padStart(2, '0') + ':' + String(m).padStart(2, '0')
}

function nowClock() {
  const d = new Date()
  const p = n => String(n).padStart(2, '0')
  return p(d.getHours()) + ':' + p(d.getMinutes()) + ':' + p(d.getSeconds())
}

function currentPointIndex() {
  const d = new Date()
  return d.getHours() * 4 + Math.floor(d.getMinutes() / 15)
}

function applyRouteQuery() {
  const q = route.query || {}
  if (q.meterId != null && q.meterId !== '') {
    const id = Number(q.meterId)
    if (!Number.isNaN(id)) query.meterId = id
  }
  if (q.tradeDate) {
    query.tradeDate = String(q.tradeDate).substring(0, 10)
  }
  if (q.resourceType) {
    resourceFilter.value = String(q.resourceType).toUpperCase()
  }
  if (q.live === '1' || q.live === 'true') {
    liveRefresh.value = true
  }
}

function onTypeFilterChange() {
  const groups = meterGroups.value
  const ids = groups.flatMap(g => g.meters.map(m => m.meterId))
  if (!ids.includes(query.meterId)) {
    query.meterId = ids[0]
  }
  if (query.meterId) handleQuery(true)
}

function loadMeters() {
  return fetchMeterOptions({ status: '0' }).then(res => {
    meterOptions.value = res.data || res.rows || []
    if (!query.meterId && meterOptions.value.length) {
      query.meterId = meterOptions.value[0].meterId
    }
  })
}

function ensureChart() {
  if (!chart && chartRef.value) {
    chart = echarts.init(chartRef.value)
    window.addEventListener('resize', () => chart && chart.resize())
  }
  return chart
}

function buildFlexSeries() {
  const up = []
  const down = []
  const map = {}
  ;(flexItems.value || []).forEach(p => { map[p.pointIndex] = p })
  for (let i = 0; i < 96; i++) {
    const p = map[i]
    up.push(p && p.upMw != null ? Number(p.upMw) : null)
    down.push(p && p.downMw != null ? Number(p.downMw) : null)
  }
  return { up, down }
}

function fetchFlexItems() {
  if (!query.meterId || !query.tradeDate) {
    flexItems.value = []
    flexStatus.value = ''
    return Promise.resolve()
  }
  return listFlex({ pageNum: 1, pageSize: 10, meterId: query.meterId, tradeDate: query.tradeDate })
    .then(res => {
      const rows = res.rows || []
      if (!rows.length) {
        flexItems.value = []
        flexStatus.value = ''
        return
      }
      const row = rows.find(r => r.status === 'SUBMITTED') || rows[0]
      flexStatus.value = row.status || ''
      return getFlex(row.declarationId).then(r => {
        const detail = r.data || {}
        flexItems.value = detail.items || []
      })
    })
    .catch(() => {
      flexItems.value = []
      flexStatus.value = ''
    })
}

function renderChart(list) {
  const c = ensureChart()
  if (!c) return
  latestList.value = list || []
  const L = labels.value
  const labelsX = []
  const baseline = []
  const actual = []
  const after = []
  for (let i = 0; i < 96; i++) labelsX.push(pointToLabel(i))
  const map = {}
  ;(list || []).forEach(p => { map[p.pointIndex] = p })
  const isToday = query.tradeDate === todayStr()
  const cutIdx = isToday ? currentPointIndex() : 95
  for (let i = 0; i < 96; i++) {
    const p = map[i] || {}
    baseline.push(p.baselineMw != null ? Number(p.baselineMw) : null)
    if (i > cutIdx) {
      actual.push(null)
      after.push(null)
    } else {
      actual.push(p.actualMw != null ? Number(p.actualMw) : null)
      after.push(p.actualAfterMw != null ? Number(p.actualAfterMw) : null)
    }
  }
  const { up, down } = buildFlexSeries()
  const showFlex = hasFlex.value
  const legendData = [L.baseline, L.actual, L.after]
  if (showFlex) legendData.push(FLEX_UP, FLEX_DOWN)
  const nowLabel = isToday ? pointToLabel(cutIdx) : null
  const series = [
    {
      name: L.baseline,
      type: 'line',
      smooth: true,
      showSymbol: false,
      data: baseline,
      lineStyle: { width: 2, color: '#8fb7e6' },
      itemStyle: { color: '#8fb7e6' },
      markLine: nowLabel ? {
        symbol: 'none',
        label: { formatter: '现在 ' + nowLabel, color: '#d4a84b', position: 'insideEndTop' },
        lineStyle: { color: '#d4a84b', type: 'dashed', width: 1.5 },
        data: [{ xAxis: nowLabel }]
      } : undefined
    },
    { name: L.actual, type: 'line', smooth: true, showSymbol: false, data: actual, lineStyle: { width: 2, color: '#3aa0d8' }, itemStyle: { color: '#3aa0d8' } },
    {
      name: L.after,
      type: 'line',
      smooth: true,
      showSymbol: false,
      data: after,
      lineStyle: { width: 2.5, color: '#3cb889' },
      itemStyle: { color: '#3cb889' },
      areaStyle: stats.value.hasControl ? { color: 'rgba(60,184,137,0.12)' } : undefined
    }
  ]
  if (showFlex) {
    series.push(
      {
        name: FLEX_UP,
        type: 'line',
        smooth: false,
        showSymbol: false,
        data: up,
        lineStyle: { width: 2, color: '#e07a5f', type: 'dashed' },
        itemStyle: { color: '#e07a5f' }
      },
      {
        name: FLEX_DOWN,
        type: 'line',
        smooth: false,
        showSymbol: false,
        data: down,
        lineStyle: { width: 2, color: '#d4a84b', type: 'dashed' },
        itemStyle: { color: '#d4a84b' }
      }
    )
  }
  c.setOption({
    backgroundColor: 'transparent',
    tooltip: { trigger: 'axis' },
    legend: {
      data: legendData,
      textStyle: { color: '#8fb7e6' }
    },
    grid: { left: 48, right: 24, top: 48, bottom: 40 },
    xAxis: {
      type: 'category',
      data: labelsX,
      axisLabel: { color: '#8fb7e6', interval: 7 },
      axisLine: { lineStyle: { color: 'rgba(58,160,216,0.35)' } }
    },
    yAxis: {
      type: 'value',
      name: 'MW',
      nameTextStyle: { color: '#8fb7e6' },
      axisLabel: { color: '#8fb7e6' },
      splitLine: { lineStyle: { color: 'rgba(58,160,216,0.12)' } }
    },
    series
  }, true)
}

function handleQuery(autoGen) {
  if (!query.meterId || !query.tradeDate) {
    if (!autoGen) proxy.$modal.msgWarning('请选择户号和交易日')
    return Promise.resolve()
  }
  loading.value = true
  const flexPromise = fetchFlexItems()
  return getDailyLoad({ meterId: query.meterId, tradeDate: query.tradeDate })
    .then(async res => {
      let list = res.data || []
      if ((!list || list.length === 0) && autoGen) {
        await generateLoad({ meterId: query.meterId, tradeDate: query.tradeDate })
        const r2 = await getDailyLoad({ meterId: query.meterId, tradeDate: query.tradeDate })
        list = r2.data || []
      }
      await flexPromise
      renderChart(list)
      lastRefresh.value = nowClock()
    })
    .finally(() => { loading.value = false })
}

function handleInitDemo() {
  initing.value = true
  initDemo(query.tradeDate || todayStr())
    .then(res => {
      const d = res.data || {}
      proxy.$modal.msgSuccess('演示数据已就绪：户号 ' + (d.meterTotal || 0) + '，负荷点 ' + (d.loadPoints || 0))
      return loadMeters().then(() => handleQuery(false))
    })
    .finally(() => { initing.value = false })
}

function stopLive() {
  if (timer) {
    clearInterval(timer)
    timer = null
  }
}

function startLive() {
  stopLive()
  if (!liveRefresh.value) return
  timer = setInterval(() => {
    if (query.meterId && query.tradeDate) {
      handleQuery(false)
    }
  }, 8000)
}

watch(liveRefresh, (on) => {
  if (on) startLive()
  else stopLive()
})

onMounted(async () => {
  applyRouteQuery()
  await loadMeters()
  nextTick(() => ensureChart())
  if (!meterOptions.value.length) {
    await handleInitDemo()
  } else if (query.meterId) {
    await handleQuery(true)
  }
  if (liveRefresh.value) startLive()
})

onActivated(() => {
  applyRouteQuery()
  if (query.meterId && query.tradeDate) handleQuery(false)
  if (liveRefresh.value) startLive()
})

onDeactivated(() => stopLive())
onBeforeUnmount(() => {
  stopLive()
  if (chart) { chart.dispose(); chart = null }
})
</script>

<style scoped>
.kpi-row {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 12px;
}
.kpi {
  padding: 12px 14px;
  border: 1px solid rgba(58, 160, 216, 0.22);
  background: rgba(10, 28, 48, 0.35);
  border-radius: 6px;
}
.kpi.muted { opacity: 0.9; }
.kpi-label {
  font-size: 12px;
  color: #8fb7e6;
  margin-bottom: 6px;
}
.kpi-value {
  font-size: 20px;
  font-weight: 600;
  color: #e8f4ff;
  letter-spacing: 0.02em;
}
.kpi-value.accent { color: #3cb889; }
.kpi-value.small { font-size: 14px; font-weight: 500; }
.kpi-value span {
  font-size: 12px;
  font-weight: 400;
  color: #8fb7e6;
  margin-left: 2px;
}
@media (max-width: 1100px) {
  .kpi-row { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>
