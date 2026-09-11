<template>
<!-- VPP-MODULE: 多日负荷对比：同户号多日实际曲线叠加；缺日自动 SIM 入库 -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>多日负荷对比</h3>
        <p>按户号叠加多日实际负荷。区间内无数据时会按日期自动生成 SIM 并写入数据库；当天仅显示至当前时刻。</p>
      </div>
    </div>

    <el-form :inline="true" class="query-card">
      <el-form-item label="户号">
        <el-select v-model="query.meterId" filterable clearable placeholder="选择户号" style="width: 220px">
          <el-option v-for="m in meterOptions" :key="m.meterId" :label="meterLabel(m)" :value="m.meterId" />
        </el-select>
      </el-form-item>
      <el-form-item label="日期范围">
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" :loading="loading" @click="handleQuery">查询</el-button>
      </el-form-item>
    </el-form>

    <el-alert
      title="查询时自动补数：所选日期若库中无曲线，将按户号容量生成 96 点 SIM 并入库（已有数据不覆盖）。"
      type="info"
      show-icon
      :closable="false"
      style="margin-bottom: 12px"
    />

    <el-card shadow="never" v-loading="loading">
      <div ref="chartRef" style="width: 100%; height: 440px"></div>
    </el-card>
  </div>
</template>

<script setup name="VppLoadCompare">
/** 多日负荷对比：同户号多日实际曲线叠加 */
import { getCompareLoad } from '@/api/vpp/load'
import { listMeter } from '@/api/vpp/meter'
import * as echarts from 'echarts'

const { proxy } = getCurrentInstance()
const meterOptions = ref([])
const loading = ref(false)
const dateRange = ref([])
const chartRef = ref(null)
let chart = null
const query = reactive({ meterId: undefined })
const palette = ['#3aa0d8', '#3cb889', '#d4a84b', '#5ec8f0', '#e07070', '#2a8f6e', '#9ad27a']

function todayStr() {
  const d = new Date()
  const p = n => String(n).padStart(2, '0')
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate())
}

function addDays(base, delta) {
  const d = new Date(base.getFullYear(), base.getMonth(), base.getDate() + delta)
  const p = n => String(n).padStart(2, '0')
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate())
}

function meterLabel(m) {
  return (m.meterName || m.meterNo) + (m.meterNo ? ' (' + m.meterNo + ')' : '')
}

function pointToLabel(i) {
  const h = Math.floor(i / 4)
  const m = (i % 4) * 15
  return String(h).padStart(2, '0') + ':' + String(m).padStart(2, '0')
}

function formatTradeDate(v) {
  if (!v) return ''
  if (typeof v === 'string') return v.substring(0, 10)
  return v
}

function loadMeters() {
  return listMeter({ pageNum: 1, pageSize: 200 }).then(res => {
    meterOptions.value = res.rows || []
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
  const labels = []
  for (let i = 0; i < 96; i++) labels.push(pointToLabel(i))
  const groups = {}
  ;(list || []).forEach(p => {
    const d = formatTradeDate(p.tradeDate)
    if (!groups[d]) groups[d] = {}
    groups[d][p.pointIndex] = p.actualMw != null ? Number(p.actualMw) : null
  })
  const dates = Object.keys(groups).sort()
  const series = dates.map((d, idx) => {
    const data = []
    for (let i = 0; i < 96; i++) data.push(groups[d][i] != null ? groups[d][i] : null)
    return {
      name: d,
      type: 'line',
      smooth: true,
      showSymbol: false,
      data,
      lineStyle: { width: 2, color: palette[idx % palette.length] },
      itemStyle: { color: palette[idx % palette.length] }
    }
  })
  c.setOption({
    backgroundColor: 'transparent',
    tooltip: { trigger: 'axis' },
    legend: { data: dates, textStyle: { color: '#8fb7e6' } },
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
    series: series.length ? series : []
  }, true)
  if (!series.length) {
    c.setOption({
      title: {
        text: '暂无曲线',
        subtext: '请确认户号与日期后查询（缺日将自动入库）',
        left: 'center',
        top: 'center',
        textStyle: { color: '#8fb7e6', fontSize: 16 },
        subtextStyle: { color: '#6a8fad' }
      }
    })
  }
}

function handleQuery() {
  if (!query.meterId || !dateRange.value || dateRange.value.length !== 2) {
    proxy.$modal.msgWarning('请选择户号和日期范围')
    return
  }
  loading.value = true
  getCompareLoad({
    meterId: query.meterId,
    beginDate: dateRange.value[0],
    endDate: dateRange.value[1]
  })
    .then(res => { renderChart(res.data || []) })
    .finally(() => { loading.value = false })
}

onMounted(async () => {
  const end = new Date()
  dateRange.value = [addDays(end, -6), todayStr()]
  await loadMeters()
  nextTick(() => {
    ensureChart()
    if (query.meterId) handleQuery()
  })
})
onBeforeUnmount(() => {
  if (chart) { chart.dispose(); chart = null }
})
</script>
