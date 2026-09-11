<template>
<!-- VPP-MODULE: 单日负荷：96 点基线/实际/调控后；实时刷新；模拟下发后绿色曲线下降 -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>单日负荷曲线</h3>
        <p>按户号与交易日查看 96 点基线、实际及调控后负荷。当天仅显示至当前时刻的实测；基线为全天预测。模拟下发后「调控后」会下降；可开实时刷新。</p>
      </div>
    </div>

    <el-form :inline="true" class="query-card">
      <el-form-item label="户号">
        <el-select v-model="query.meterId" filterable clearable placeholder="选择户号" style="width: 220px">
          <el-option v-for="m in meterOptions" :key="m.meterId" :label="meterLabel(m)" :value="m.meterId" />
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
        <!-- 临时隐藏：生成模拟数据 / 初始化演示数据
        <el-button type="success" icon="MagicStick" :loading="generating" @click="handleGenerate">生成模拟数据</el-button>
        <el-button type="warning" plain :loading="initing" @click="handleInitDemo">初始化演示数据</el-button>
        -->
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
        <div class="kpi-label">实际峰值</div>
        <div class="kpi-value">{{ fmt(stats.peakActual) }} <span>MW</span></div>
      </div>
      <div class="kpi">
        <div class="kpi-label">调控后峰值</div>
        <div class="kpi-value accent">{{ fmt(stats.peakAfter) }} <span>MW</span></div>
      </div>
      <div class="kpi">
        <div class="kpi-label">削峰量（峰值）</div>
        <div class="kpi-value">{{ fmt(stats.peakCut) }} <span>MW</span></div>
      </div>
      <div class="kpi">
        <div class="kpi-label">调控时段累计削减</div>
        <div class="kpi-value">{{ fmt(stats.sumCut) }} <span>MW·点</span></div>
      </div>
      <div class="kpi muted">
        <div class="kpi-label">最近刷新</div>
        <div class="kpi-value small">{{ lastRefresh || '-' }}</div>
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
import { initDemo } from '@/api/vpp/demo'
import * as echarts from 'echarts'
import { useRoute } from 'vue-router'

const { proxy } = getCurrentInstance()
const route = useRoute()
const meterOptions = ref([])
const loading = ref(false)
const generating = ref(false)
const initing = ref(false)
const liveRefresh = ref(false)
const lastRefresh = ref('')
const chartRef = ref(null)
let chart = null
let timer = null
const latestList = ref([])

function todayStr() {
  const d = new Date()
  const p = n => String(n).padStart(2, '0')
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate())
}

const query = reactive({
  meterId: undefined,
  tradeDate: todayStr()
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

const effectHint = computed(() => {
  const isToday = query.tradeDate === todayStr()
  if (stats.value.hasControl) {
    return (isToday ? '当天实测已截断至当前时刻。' : '') +
      '已检测到调控效果：绿色「调控后负荷」低于蓝色「实际负荷」。勿再点「生成模拟数据」，否则会覆盖效果。'
  }
  if (isToday) {
    return '交易日为今天：基线显示全天预测；实际/调控后仅到当前时刻（之后尚未发生）。开启实时刷新可随时间推进逐步补点。'
  }
  return '无数据时可生成 SIM 曲线。完成「调控计划 → 模拟下发」后刷新本页（或开实时），可看到调控后负荷下降。'
})

function fmt(n) {
  if (n == null || Number.isNaN(n)) return '-'
  return Number(n).toFixed(3)
}

function meterLabel(m) {
  return (m.meterName || m.meterNo) + (m.meterNo ? ' (' + m.meterNo + ')' : '')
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

/** 当前时刻对应 96 点索引：15:55 → 63 */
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
  if (q.live === '1' || q.live === 'true') {
    liveRefresh.value = true
  }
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

function renderChart(list) {
  const c = ensureChart()
  if (!c) return
  latestList.value = list || []
  const labels = []
  const baseline = []
  const actual = []
  const after = []
  for (let i = 0; i < 96; i++) labels.push(pointToLabel(i))
  const map = {}
  ;(list || []).forEach(p => { map[p.pointIndex] = p })
  const isToday = query.tradeDate === todayStr()
  const cutIdx = isToday ? currentPointIndex() : 95
  for (let i = 0; i < 96; i++) {
    const p = map[i] || {}
    baseline.push(p.baselineMw != null ? Number(p.baselineMw) : null)
    // 前端兜底：当天当前时刻之后不画实测（与后端截断一致）
    if (i > cutIdx) {
      actual.push(null)
      after.push(null)
    } else {
      actual.push(p.actualMw != null ? Number(p.actualMw) : null)
      after.push(p.actualAfterMw != null ? Number(p.actualAfterMw) : null)
    }
  }
  const nowLabel = isToday ? pointToLabel(cutIdx) : null
  c.setOption({
    backgroundColor: 'transparent',
    tooltip: { trigger: 'axis' },
    legend: {
      data: ['基线负荷', '实际负荷', '调控后负荷'],
      textStyle: { color: '#8fb7e6' }
    },
    grid: { left: 48, right: 24, top: 48, bottom: 40 },
    xAxis: {
      type: 'category',
      data: labels,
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
    series: [
      {
        name: '基线负荷',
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
      { name: '实际负荷', type: 'line', smooth: true, showSymbol: false, data: actual, lineStyle: { width: 2, color: '#3aa0d8' }, itemStyle: { color: '#3aa0d8' } },
      {
        name: '调控后负荷',
        type: 'line',
        smooth: true,
        showSymbol: false,
        data: after,
        lineStyle: { width: 2.5, color: '#3cb889' },
        itemStyle: { color: '#3cb889' },
        areaStyle: stats.value.hasControl ? { color: 'rgba(60,184,137,0.12)' } : undefined
      }
    ]
  }, true)
}

function handleQuery(autoGen) {
  if (!query.meterId || !query.tradeDate) {
    if (!autoGen) proxy.$modal.msgWarning('请选择户号和交易日')
    return Promise.resolve()
  }
  loading.value = true
  return getDailyLoad({ meterId: query.meterId, tradeDate: query.tradeDate })
    .then(res => {
      const list = res.data || []
      if ((!list || list.length === 0) && autoGen) {
        return generateLoad({ meterId: query.meterId, tradeDate: query.tradeDate }).then(() =>
          getDailyLoad({ meterId: query.meterId, tradeDate: query.tradeDate }).then(r2 => {
            renderChart(r2.data || [])
            lastRefresh.value = nowClock()
          })
        )
      }
      renderChart(list)
      lastRefresh.value = nowClock()
    })
    .finally(() => { loading.value = false })
}

function handleGenerate() {
  if (!query.meterId || !query.tradeDate) {
    proxy.$modal.msgWarning('请选择户号和交易日')
    return
  }
  proxy.$modal.confirm('重新生成会覆盖当日曲线（含已模拟下发的调控后数据），是否继续？').then(() => {
    generating.value = true
    return generateLoad({ meterId: query.meterId, tradeDate: query.tradeDate })
      .then(() => {
        proxy.$modal.msgSuccess('模拟数据已生成')
        handleQuery(false)
      })
      .finally(() => { generating.value = false })
  }).catch(() => {})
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

