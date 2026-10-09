<template>
<!-- VPP-MODULE: weather forecast + yearly price drivers -->
  <div class="app-container vpp-page weather-page">
    <div class="page-hero">
      <div>
        <h3>预测与电价</h3>
        <p>未来天气预报 + 近一年气象归档，按制冷/采暖负荷与风光出力估算电价压力（基准电价来自系统参数 vpp.base.price）</p>
      </div>
      <div class="hero-actions">
        <el-button @click="$router.push('/weather/compare')">预测对比</el-button>
        <el-button @click="$router.push('/weather/map')">气象地图</el-button>
      </div>
    </div>

    <el-form :inline="true" class="query-card">
      <el-form-item label="城市">
        <el-select v-model="city" style="width: 120px" @change="reloadAll">
          <el-option v-for="c in cityNames" :key="c" :label="c" :value="c" />
        </el-select>
      </el-form-item>
      <el-form-item label="预报天数">
        <el-select v-model="forecastDays" style="width: 100px" @change="loadForecast">
          <el-option :value="7" label="7 天" />
          <el-option :value="10" label="10 天" />
          <el-option :value="14" label="14 天" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="loadingFc || loadingHi" @click="reloadAll">刷新</el-button>
      </el-form-item>
    </el-form>

    <div class="driver-tips" v-if="driverTips.length">
      <div class="tip" v-for="(t, i) in driverTips" :key="i">{{ t }}</div>
    </div>

    <div class="kpi-row" v-loading="loadingFc">
      <div class="kpi"><div class="k">预报均价指数</div><div class="v">{{ fmt(fcSummary.avgPriceIndex, 1) }}</div></div>
      <div class="kpi"><div class="k">预报估测均价</div><div class="v">{{ fmt(fcSummary.avgEstPrice, 1) }} <small>元/MWh</small></div></div>
      <div class="kpi"><div class="k">近一年均价指数</div><div class="v">{{ fmt(hiSummary.avgPriceIndex, 1) }}</div></div>
      <div class="kpi"><div class="k">近一年紧缺日</div><div class="v">{{ hiSummary.tightDays ?? '-' }} <small>天</small></div></div>
      <div class="kpi"><div class="k">高温日 / 严寒日</div><div class="v">{{ (hiSummary.hotDays ?? '-') + ' / ' + (hiSummary.coldDays ?? '-') }}</div></div>
      <div class="kpi"><div class="k">峰值电价日</div><div class="v src">{{ hiSummary.peakPriceDate || '-' }}</div></div>
    </div>

    <el-row :gutter="12" style="margin-bottom: 12px">
      <el-col :xs="24" :md="12">
        <el-card shadow="never" class="panel" v-loading="loadingFc">
          <template #header>
            <div class="panel-head">
              <span>{{ city }} · 未来 {{ forecastDays }} 日预测</span>
              <span class="panel-sub">{{ fcSource }}</span>
            </div>
          </template>
          <div ref="fcChartRef" class="chart-box"></div>
        </el-card>
      </el-col>
      <el-col :xs="24" :md="12">
        <el-card shadow="never" class="panel" v-loading="loadingHi">
          <template #header>
            <div class="panel-head">
              <span>{{ city }} · 近一年电价指数</span>
              <span class="panel-sub">{{ hiRange }}</span>
            </div>
          </template>
          <div ref="hiChartRef" class="chart-box"></div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="12" style="margin-bottom: 12px">
      <el-col :xs="24" :md="12">
        <el-card shadow="never" class="panel" v-loading="loadingHi">
          <template #header>
            <div class="panel-head"><span>近一年：气温与度日（影响负荷电价）</span></div>
          </template>
          <div ref="tempChartRef" class="chart-box"></div>
        </el-card>
      </el-col>
      <el-col :xs="24" :md="12">
        <el-card shadow="never" class="panel" v-loading="loadingHi">
          <template #header>
            <div class="panel-head"><span>近一年：日照 / 风速（影响绿电供给）</span></div>
          </template>
          <div ref="renewChartRef" class="chart-box"></div>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never" class="panel" v-loading="loadingFc">
      <template #header>
        <div class="panel-head"><span>预报明细（含电价影响说明）</span></div>
      </template>
      <el-table :data="fcDays" class="data-table" max-height="360">
        <el-table-column label="日期" prop="date" width="110" align="center" />
        <el-table-column label="天气" prop="sky" width="90" align="center" />
        <el-table-column label="最高℃" prop="tempMax" width="80" align="center" />
        <el-table-column label="最低℃" prop="tempMin" width="80" align="center" />
        <el-table-column label="HDD" prop="hdd" width="70" align="center" />
        <el-table-column label="CDD" prop="cdd" width="70" align="center" />
        <el-table-column label="日照 MJ" prop="radiation" width="90" align="center" />
        <el-table-column label="风速" prop="windMax" width="80" align="center" />
        <el-table-column label="电价指数" prop="priceIndex" width="90" align="center" />
        <el-table-column label="估测电价" prop="estPrice" width="100" align="center" />
        <el-table-column label="状态" prop="priceLevel" width="80" align="center" />
        <el-table-column label="影响说明" prop="reason" min-width="160" show-overflow-tooltip />
      </el-table>
    </el-card>
  </div>
</template>

<script setup name="VppWeatherPrice">
import * as echarts from 'echarts'
import {
  getWeatherForecast,
  getWeatherHistory,
  SHANXI_CITY_NAMES,
  normalizeWeatherDays,
  pickDriverTips
} from '@/api/vpp/weather'

const cityNames = SHANXI_CITY_NAMES
const city = ref('太原')
const forecastDays = ref(7)
const loadingFc = ref(false)
const loadingHi = ref(false)
const fcDays = ref([])
const fcSummary = ref({})
const fcSource = ref('')
const hiDays = ref([])
const hiSummary = ref({})
const hiRange = ref('')
const drivers = ref({})

const driverTips = computed(() => pickDriverTips(drivers.value))

const fcChartRef = ref(null)
const hiChartRef = ref(null)
const tempChartRef = ref(null)
const renewChartRef = ref(null)
let fcChart, hiChart, tempChart, renewChart

function fmt(n, digits = 1) {
  if (n == null || n === '' || Number.isNaN(Number(n))) return '-'
  return Number(n).toFixed(digits)
}

function axis() {
  return {
    axisLabel: { color: '#8fb7e6', fontSize: 10 },
    axisLine: { lineStyle: { color: 'rgba(58,160,216,.35)' } },
    splitLine: { lineStyle: { color: 'rgba(58,160,216,.12)' } }
  }
}

function ensureCharts() {
  if (fcChartRef.value && !fcChart) fcChart = echarts.init(fcChartRef.value)
  if (hiChartRef.value && !hiChart) hiChart = echarts.init(hiChartRef.value)
  if (tempChartRef.value && !tempChart) tempChart = echarts.init(tempChartRef.value)
  if (renewChartRef.value && !renewChart) renewChart = echarts.init(renewChartRef.value)
}

function renderForecast() {
  if (!fcChart) return
  const labels = fcDays.value.map(d => d.date)
  fcChart.setOption({
    backgroundColor: 'transparent',
    animation: false,
    tooltip: { trigger: 'axis' },
    legend: { data: ['最高温', '最低温', '估测电价'], textStyle: { color: '#8fb7e6' } },
    grid: { left: 48, right: 48, top: 40, bottom: 28 },
    xAxis: { type: 'category', data: labels, ...axis() },
    yAxis: [
      { type: 'value', name: '℃', nameTextStyle: { color: '#8fb7e6' }, ...axis() },
      { type: 'value', name: '元/MWh', nameTextStyle: { color: '#8fb7e6' }, ...axis() }
    ],
    series: [
      { name: '最高温', type: 'line', data: fcDays.value.map(d => d.tempMax), itemStyle: { color: '#e07040' }, smooth: true },
      { name: '最低温', type: 'line', data: fcDays.value.map(d => d.tempMin), itemStyle: { color: '#3aa0d8' }, smooth: true },
      { name: '估测电价', type: 'bar', yAxisIndex: 1, data: fcDays.value.map(d => d.estPrice), itemStyle: { color: 'rgba(212,168,75,.75)' } }
    ]
  }, true)
}

function renderHistory() {
  if (!hiChart || !tempChart || !renewChart) return
  // 近一年点太多，图表降采样减少卡顿（KPI 仍用全量汇总）
  const days = downsampleDays(hiDays.value, 90)
  const labels = days.map(d => d.date)
  const index = days.map(d => d.priceIndex)
  const price = days.map(d => d.estPrice)

  hiChart.setOption({
    backgroundColor: 'transparent',
    animation: false,
    tooltip: { trigger: 'axis' },
    legend: { data: ['电价指数', '估测电价'], textStyle: { color: '#8fb7e6' } },
    grid: { left: 48, right: 48, top: 40, bottom: 28 },
    dataZoom: [{ type: 'inside' }, { type: 'slider', height: 18, bottom: 4, textStyle: { color: '#8fb7e6' } }],
    xAxis: { type: 'category', data: labels, ...axis() },
    yAxis: [
      { type: 'value', name: '指数', nameTextStyle: { color: '#8fb7e6' }, ...axis() },
      { type: 'value', name: '元', nameTextStyle: { color: '#8fb7e6' }, ...axis() }
    ],
    series: [
      { name: '电价指数', type: 'line', showSymbol: false, sampling: 'lttb', data: index, itemStyle: { color: '#d4a84b' }, areaStyle: { color: 'rgba(212,168,75,.12)' } },
      { name: '估测电价', type: 'line', yAxisIndex: 1, showSymbol: false, sampling: 'lttb', data: price, itemStyle: { color: '#3cb889' } }
    ]
  }, true)

  tempChart.setOption({
    backgroundColor: 'transparent',
    animation: false,
    tooltip: { trigger: 'axis' },
    legend: { data: ['日均温', 'HDD', 'CDD'], textStyle: { color: '#8fb7e6' } },
    grid: { left: 48, right: 20, top: 40, bottom: 28 },
    dataZoom: [{ type: 'inside' }, { type: 'slider', height: 18, bottom: 4 }],
    xAxis: { type: 'category', data: labels, ...axis() },
    yAxis: { type: 'value', ...axis() },
    series: [
      { name: '日均温', type: 'line', showSymbol: false, sampling: 'lttb', data: days.map(d => d.tempMean), itemStyle: { color: '#5ec8f0' } },
      { name: 'HDD', type: 'line', showSymbol: false, sampling: 'lttb', data: days.map(d => d.hdd), itemStyle: { color: 'rgba(58,160,216,.85)' } },
      { name: 'CDD', type: 'line', showSymbol: false, sampling: 'lttb', data: days.map(d => d.cdd), itemStyle: { color: 'rgba(224,112,64,.85)' } }
    ]
  }, true)

  renewChart.setOption({
    backgroundColor: 'transparent',
    animation: false,
    tooltip: { trigger: 'axis' },
    legend: { data: ['日照 MJ/m²', '风速 km/h'], textStyle: { color: '#8fb7e6' } },
    grid: { left: 48, right: 48, top: 40, bottom: 28 },
    dataZoom: [{ type: 'inside' }, { type: 'slider', height: 18, bottom: 4 }],
    xAxis: { type: 'category', data: labels, ...axis() },
    yAxis: [
      { type: 'value', name: '日照', nameTextStyle: { color: '#8fb7e6' }, ...axis() },
      { type: 'value', name: '风速', nameTextStyle: { color: '#8fb7e6' }, ...axis() }
    ],
    series: [
      { name: '日照 MJ/m²', type: 'line', showSymbol: false, sampling: 'lttb', data: days.map(d => d.radiation), itemStyle: { color: '#d4a84b' }, areaStyle: { color: 'rgba(212,168,75,.1)' } },
      { name: '风速 km/h', type: 'line', yAxisIndex: 1, showSymbol: false, sampling: 'lttb', data: days.map(d => d.windMax), itemStyle: { color: '#3aa0d8' } }
    ]
  }, true)
}

function downsampleDays(list, maxPoints) {
  const arr = list || []
  if (arr.length <= maxPoints) return arr
  const step = Math.ceil(arr.length / maxPoints)
  const out = []
  for (let i = 0; i < arr.length; i += step) out.push(arr[i])
  const last = arr[arr.length - 1]
  if (out[out.length - 1] !== last) out.push(last)
  return out
}

async function loadForecast() {
  loadingFc.value = true
  try {
    const res = await getWeatherForecast({ city: city.value, days: forecastDays.value })
    const d = res.data || {}
    fcDays.value = normalizeWeatherDays(d.days || [])
    fcSummary.value = d.summary || {}
    fcSource.value = d.source || ''
    await nextTick()
    ensureCharts()
    renderForecast()
  } finally {
    loadingFc.value = false
  }
}

async function loadHistory() {
  loadingHi.value = true
  try {
    const res = await getWeatherHistory({ city: city.value })
    const d = res.data || {}
    hiDays.value = normalizeWeatherDays(d.days || [])
    hiSummary.value = d.summary || {}
    hiRange.value = (d.beginDate || '') + ' ~ ' + (d.endDate || '')
    drivers.value = d.drivers || {}
    await nextTick()
    ensureCharts()
    renderHistory()
  } catch (e) {
    hiDays.value = []
    hiSummary.value = {}
    hiRange.value = ''
    ElMessage.warning('近一年气象归档加载较慢或失败，请稍后点「刷新」重试')
  } finally {
    loadingHi.value = false
  }
}

function reloadAll() {
  loadForecast()
  loadHistory()
}

function onResize() {
  fcChart && fcChart.resize()
  hiChart && hiChart.resize()
  tempChart && tempChart.resize()
  renewChart && renewChart.resize()
}

onMounted(() => {
  nextTick(() => {
    ensureCharts()
    reloadAll()
  })
  window.addEventListener('resize', onResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  ;[fcChart, hiChart, tempChart, renewChart].forEach(c => { try { c && c.dispose() } catch (e) { /* ignore */ } })
  fcChart = hiChart = tempChart = renewChart = null
})
</script>

<style scoped>
.weather-page {
  background:
    radial-gradient(ellipse 70% 40% at 90% 0%, rgba(58, 160, 216, 0.12), transparent 55%),
    radial-gradient(ellipse 50% 30% at 10% 20%, rgba(212, 168, 75, 0.06), transparent 50%);
}
.page-hero {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 14px;
}
.kpi-row {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 10px;
  margin-bottom: 14px;
}
.kpi {
  padding: 12px;
  border-radius: 8px;
  border: 1px solid rgba(58, 160, 216, 0.22);
  background: rgba(10, 28, 48, 0.4);
}
.kpi .k { font-size: 12px; color: #8fb7e6; margin-bottom: 6px; }
.kpi .v { font-size: 18px; font-weight: 650; color: #e8f6ff; }
.kpi .v small { font-size: 11px; font-weight: 400; color: #8fb7e6; }
.kpi .v.src { font-size: 13px; }
.panel {
  background: rgba(10, 28, 48, 0.35);
  border: 1px solid rgba(58, 160, 216, 0.22);
  margin-bottom: 0;
}
.panel-head {
  display: flex;
  justify-content: space-between;
  gap: 10px;
  font-weight: 600;
}
.panel-sub { font-size: 12px; font-weight: 400; color: #8fb7e6; }
.chart-box { height: 280px; width: 100%; }
.driver-tips {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  margin-bottom: 14px;
}
.driver-tips .tip {
  padding: 8px 10px;
  border-radius: 6px;
  font-size: 12px;
  line-height: 1.45;
  color: #c8dced;
  background: rgba(10, 31, 51, 0.45);
  border: 1px solid rgba(58, 160, 216, 0.16);
}
@media (max-width: 1200px) {
  .kpi-row { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .driver-tips { grid-template-columns: 1fr; }
}
@media (max-width: 720px) {
  .kpi-row { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>
