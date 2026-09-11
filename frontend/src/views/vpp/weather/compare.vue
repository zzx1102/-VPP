<template>
<!-- VPP-MODULE: forecast vs Energy-Charts official 24h -->
  <div class="app-container vpp-page weather-page">
    <div class="page-hero">
      <div>
        <h3>?????</h3>
        <p>??????????? 24 ????? vs Energy-Charts ???????????��??????��??��??????C?????????????????</p>
      </div>
      <div class="hero-actions">
        <el-button @click="$router.push('/weather/price')">???????</el-button>
        <el-button @click="$router.push('/weather/map')">??????</el-button>
      </div>
    </div>

    <el-alert
      :title="disclaimer || '?��??��???????C????????????Energy-Charts??CC BY 4.0????????????????????? EUR?????????? CNY??'"
      type="warning"
      show-icon
      :closable="false"
      style="margin-bottom: 12px"
    />

    <el-form :inline="true" class="query-card">
      <el-form-item label="??????">
        <el-date-picker
          v-model="tradeDate"
          type="date"
          value-format="YYYY-MM-DD"
          placeholder="???????"
          @change="loadDay"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="loading" @click="loadDay">???</el-button>
        <el-button type="success" :loading="refreshing" @click="doRefresh">?????????</el-button>
      </el-form-item>
    </el-form>

    <div class="kpi-row" v-loading="loading">
      <div class="kpi"><div class="k">??</div><div class="v src">{{ statusText }}</div></div>
      <div class="kpi"><div class="k">MAE</div><div class="v">{{ fmt(compare.mae, 2) }} <small>?</small></div></div>
      <div class="kpi"><div class="k">MAPE</div><div class="v">{{ fmt(compare.mape, 2) }} <small>%</small></div></div>
      <div class="kpi"><div class="k">RMSE</div><div class="v">{{ fmt(compare.rmse, 2) }}</div></div>
      <div class="kpi"><div class="k">??????</div><div class="v">{{ fmt(compare.peakHourErr, 2) }}</div></div>
      <div class="kpi"><div class="k">??����?</div><div class="v">{{ compare.sampleHours ?? '-' }} <small>/ 24</small></div></div>
    </div>

    <el-card shadow="never" class="panel" v-loading="loading">
      <template #header>
        <div class="panel-head">
          <span>{{ tradeDate }} ?? 24 ????? vs ?????CNY/MWh??</span>
          <span class="panel-sub">zone {{ zone }} ?? FX {{ fxEurCny }}</span>
        </div>
      </template>
      <div ref="chartRef" class="chart-box"></div>
      <div v-if="!hasCurve" class="empty-hint">??????????????????????????????????????????????????????????</div>
    </el-card>

    <el-card shadow="never" class="panel" style="margin-top: 12px" v-loading="loading">
      <template #header>
        <div class="panel-head"><span>??????</span></div>
      </template>
      <el-table :data="tableRows" max-height="360" class="data-table">
        <el-table-column label="��?" prop="hour" width="70" align="center" />
        <el-table-column label="???(CNY)" prop="forecast" align="center" />
        <el-table-column label="???(CNY)" prop="actual" align="center" />
        <el-table-column label="???(EUR)" prop="actualEur" align="center" />
        <el-table-column label="???" prop="err" align="center" />
        <el-table-column label="??????" prop="index" align="center" />
      </el-table>
    </el-card>
  </div>
</template>

<script setup name="WeatherPriceCompare">
import * as echarts from 'echarts'
import { getPriceCurve, refreshPriceDay } from '@/api/vpp/priceCompare'

function todayStr() {
  const d = new Date()
  const p = n => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

const tradeDate = ref(todayStr())
const loading = ref(false)
const refreshing = ref(false)
const forecast = ref([])
const actual = ref([])
const compare = ref({})
const zone = ref('DE-LU')
const fxEurCny = ref(7.8)
const disclaimer = ref('')
const chartRef = ref(null)
let chart

const statusText = computed(() => {
  const s = compare.value?.statusCode || compare.value?.status
  if (s === 'OK') return '????'
  if (s === 'PARTIAL') return '????'
  if (s === 'MISSING') return '???'
  return s || '-'
})

const hasCurve = computed(() => forecast.value.length > 0 || actual.value.length > 0)

const tableRows = computed(() => {
  const fMap = Object.fromEntries(forecast.value.map(r => [r.hour, r]))
  const aMap = Object.fromEntries(actual.value.map(r => [r.hour, r]))
  const rows = []
  for (let h = 0; h < 24; h++) {
    const f = fMap[h]
    const a = aMap[h]
    const fv = f?.priceCny
    const av = a?.priceCny
    let err = '-'
    if (fv != null && av != null) err = (Number(fv) - Number(av)).toFixed(2)
    rows.push({
      hour: String(h).padStart(2, '0') + ':00',
      forecast: fv != null ? Number(fv).toFixed(2) : '-',
      actual: av != null ? Number(av).toFixed(2) : '-',
      actualEur: a?.priceSrc != null ? Number(a.priceSrc).toFixed(2) : '-',
      err,
      index: f?.priceIndex != null ? Number(f.priceIndex).toFixed(1) : '-'
    })
  }
  return rows
})

function fmt(n, digits = 1) {
  if (n == null || n === '' || Number.isNaN(Number(n))) return '-'
  return Number(n).toFixed(digits)
}

function ensureChart() {
  if (chartRef.value && !chart) chart = echarts.init(chartRef.value)
}

function renderChart() {
  if (!chart) return
  const labels = Array.from({ length: 24 }, (_, i) => String(i).padStart(2, '0') + ':00')
  const fMap = Object.fromEntries(forecast.value.map(r => [r.hour, Number(r.priceCny)]))
  const aMap = Object.fromEntries(actual.value.map(r => [r.hour, Number(r.priceCny)]))
  const fData = labels.map((_, i) => (fMap[i] != null ? fMap[i] : null))
  const aData = labels.map((_, i) => (aMap[i] != null ? aMap[i] : null))
  chart.setOption({
    backgroundColor: 'transparent',
    tooltip: { trigger: 'axis' },
    legend: { data: ['???', '???'], textStyle: { color: '#8fb7e6' } },
    grid: { left: 52, right: 24, top: 40, bottom: 28 },
    xAxis: {
      type: 'category',
      data: labels,
      axisLabel: { color: '#8fb7e6', fontSize: 10 },
      axisLine: { lineStyle: { color: 'rgba(58,160,216,.35)' } }
    },
    yAxis: {
      type: 'value',
      name: '?/MWh',
      nameTextStyle: { color: '#8fb7e6' },
      axisLabel: { color: '#8fb7e6' },
      splitLine: { lineStyle: { color: 'rgba(58,160,216,.12)' } }
    },
    series: [
      { name: '???', type: 'line', data: fData, smooth: true, connectNulls: false, itemStyle: { color: '#5ec8f0' } },
      { name: '???', type: 'line', data: aData, smooth: true, connectNulls: false, itemStyle: { color: '#d4a84b' } }
    ]
  }, true)
}

function applyPayload(d) {
  forecast.value = d.forecast || []
  actual.value = d.actual || []
  const c = d.compare || {}
  compare.value = {
    statusCode: c.statusCode || d.status || c.status,
    mae: c.mae != null ? c.mae : d.mae,
    mape: c.mape != null ? c.mape : d.mape,
    rmse: c.rmse != null ? c.rmse : d.rmse,
    peakHourErr: c.peakHourErr != null ? c.peakHourErr : d.peakHourErr,
    sampleHours: c.sampleHours != null ? c.sampleHours : d.sampleHours
  }
  zone.value = d.zone || 'DE-LU'
  fxEurCny.value = d.fxEurCny || 7.8
  disclaimer.value = d.disclaimer || ''
}

async function loadDay() {
  loading.value = true
  try {
    const res = await getPriceCurve({ tradeDate: tradeDate.value, city: '??' })
    applyPayload(res.data || {})
    await nextTick()
    ensureChart()
    renderChart()
  } finally {
    loading.value = false
  }
}

async function doRefresh() {
  refreshing.value = true
  try {
    const res = await refreshPriceDay({ tradeDate: tradeDate.value, city: '??' })
    applyPayload(res.data || {})
    if (res.data?.actualError) {
      ElMessage.warning('????????????' + res.data.actualError)
    }
    if (res.data?.forecastError) {
      ElMessage.warning('???????????' + res.data.forecastError)
    }
    if (!res.data?.actualError && !res.data?.forecastError) {
      ElMessage.success('???????????')
    }
    await nextTick()
    ensureChart()
    renderChart()
  } finally {
    refreshing.value = false
  }
}

function onResize() {
  chart && chart.resize()
}

onMounted(() => {
  nextTick(() => {
    ensureChart()
    loadDay()
  })
  window.addEventListener('resize', onResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  if (chart) { chart.dispose(); chart = null }
})
</script>

<style scoped>
.weather-page {
  background:
    radial-gradient(ellipse 70% 40% at 90% 0%, rgba(58, 160, 216, 0.12), transparent 55%),
    radial-gradient(ellipse 50% 30% at 10% 20%, rgba(60, 184, 137, 0.06), transparent 50%);
}
.page-hero {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 14px;
}
.hero-actions { display: flex; gap: 8px; flex-shrink: 0; }
.query-card { margin-bottom: 12px; }
.kpi-row {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 14px;
}
.kpi {
  padding: 12px 14px;
  border-radius: 8px;
  border: 1px solid rgba(58, 160, 216, 0.22);
  background: rgba(10, 28, 48, 0.4);
}
.kpi .k { font-size: 12px; color: #8fb7e6; margin-bottom: 6px; }
.kpi .v { font-size: 18px; font-weight: 650; color: #e8f6ff; }
.kpi .v small { font-size: 12px; font-weight: 400; color: #8fb7e6; }
.kpi .v.src { font-size: 14px; }
.panel {
  background: rgba(10, 28, 48, 0.35);
  border: 1px solid rgba(58, 160, 216, 0.22);
}
.panel-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  color: #e8f6ff;
}
.panel-sub { font-size: 12px; color: #8fb7e6; }
.chart-box { width: 100%; height: 360px; }
.empty-hint {
  text-align: center;
  color: #8fb7e6;
  font-size: 13px;
  padding: 8px 0 4px;
}
@media (max-width: 1100px) {
  .kpi-row { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>
