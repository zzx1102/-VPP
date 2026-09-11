<template>
<!-- VPP-MODULE: carbon neutrality (labels from carbonLabels.js) -->
  <div class="app-container vpp-page carbon-page">
    <div class="carbon-hero-grid">
      <div class="page-hero carbon-hero">
        <div class="eco-badge">
          <span class="leaf" aria-hidden="true">
            <svg viewBox="0 0 24 24" width="16" height="16"><path fill="currentColor" d="M17 8C8 10 5.9 16.17 3.82 21.34L5.71 22.23C8.27 14.93 12.5 12.58 17 12.58V8M17 7A5 5 0 0 0 12 2C12 7.55 15.45 11 21 11A5 5 0 0 0 17 7Z"/></svg>
          </span>
          {{ L.ecoBadge }}
        </div>
        <h3>{{ L.title }}</h3>
        <p>{{ L.desc }}</p>
        <p class="eco-slogan">{{ L.ecoSlogan }}</p>
        <div class="hero-metrics">
          <div class="hm">
            <div class="hm-k">{{ L.coverRate }}</div>
            <div class="hm-v">{{ fmt(summary.neutralityPct, 1) }}%</div>
          </div>
          <div class="hm">
            <div class="hm-k">{{ L.remainGap }}</div>
            <div class="hm-v">{{ fmt(Math.max(0, Number(summary.netTco2) || 0)) }} <small>tCO2</small></div>
          </div>
          <div class="hm">
            <div class="hm-k">{{ L.trees }}</div>
            <div class="hm-v">{{ summary.treesEquiv ?? '-' }} <small>{{ L.treeUnit }}</small></div>
          </div>
        </div>
      </div>

      <div class="balance-panel" v-loading="loading">
        <div class="balance-head">
          <span>{{ L.balanceTitle }}</span>
          <span class="balance-hint">{{ L.cycleHint }}</span>
        </div>
        <div class="balance-body">
          <div ref="balanceRef" class="balance-chart"></div>
          <div class="balance-side">
            <div class="bs-row emit">
              <span class="bs-dot"></span>
              <div>
                <div class="bs-l">{{ L.emit }}</div>
                <div class="bs-n">{{ fmt(summary.emitTco2) }}</div>
              </div>
            </div>
            <div class="bs-row reduce">
              <span class="bs-dot"></span>
              <div>
                <div class="bs-l">{{ L.reduce }}</div>
                <div class="bs-n">-{{ fmt(summary.reduceTco2) }}</div>
              </div>
            </div>
            <div class="bs-row green">
              <span class="bs-dot"></span>
              <div>
                <div class="bs-l">{{ L.green }}</div>
                <div class="bs-n">-{{ fmt(summary.greenOffsetTco2) }}</div>
              </div>
            </div>
            <div class="bs-row net">
              <span class="bs-dot"></span>
              <div>
                <div class="bs-l">{{ L.net }}</div>
                <div class="bs-n">{{ fmt(summary.netTco2) }}</div>
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <el-form :inline="true" class="query-card">
      <el-form-item :label="L.dateRange">
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          :range-separator="L.to"
          :start-placeholder="L.start"
          :end-placeholder="L.end"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" :loading="loading" @click="loadData">{{ L.calc }}</el-button>
        <el-button icon="Refresh" @click="resetRange">{{ L.near7 }}</el-button>
      </el-form-item>
    </el-form>

    <div class="flow-board" v-loading="loading">
      <div class="flow-title">{{ L.pathGreen }}</div>
      <div class="flow-track">
        <div class="flow-node n-emit">
          <div class="fn-top">{{ L.flowEmit }}</div>
          <div class="fn-val">{{ fmt(summary.emitTco2) }}</div>
          <div class="fn-unit">tCO2</div>
          <div class="fn-bar emit"><i :style="{ width: '100%' }"></i></div>
        </div>
        <div class="flow-arrow" aria-hidden="true">
          <span class="fa-line"></span>
          <span class="fa-chip">-{{ fmt(summary.reduceTco2) }}</span>
        </div>
        <div class="flow-node n-reduce">
          <div class="fn-top">{{ L.flowReduce }}</div>
          <div class="fn-val">{{ fmt(summary.reduceTco2) }}</div>
          <div class="fn-unit">tCO2</div>
          <div class="fn-bar reduce"><i :style="{ width: Math.min(100, reduceShare * 3) + '%' }"></i></div>
        </div>
        <div class="flow-arrow" aria-hidden="true">
          <span class="fa-line green"></span>
          <span class="fa-chip green">-{{ fmt(summary.greenOffsetTco2) }}</span>
        </div>
        <div class="flow-node n-green">
          <div class="fn-top">{{ L.flowGreen }}</div>
          <div class="fn-val">{{ fmt(summary.greenOffsetTco2) }}</div>
          <div class="fn-unit">tCO2</div>
          <div class="fn-bar green"><i :style="{ width: Math.min(100, greenShare * 3) + '%' }"></i></div>
        </div>
        <div class="flow-arrow" aria-hidden="true">
          <span class="fa-line muted"></span>
          <span class="fa-chip muted">=</span>
        </div>
        <div class="flow-node n-net">
          <div class="fn-top">{{ L.flowNet }}</div>
          <div class="fn-val">{{ fmt(summary.netTco2) }}</div>
          <div class="fn-unit">tCO2</div>
          <div class="fn-bar net"><i :style="{ width: netBarPct + '%' }"></i></div>
        </div>
      </div>
      <div class="eco-tips">
        <div class="eco-tip"><span class="tip-ico tip-leaf"></span>{{ L.tipControl }}</div>
        <div class="eco-tip"><span class="tip-ico tip-sun"></span>{{ L.tipPv }}</div>
        <div class="eco-tip"><span class="tip-ico tip-tree"></span>{{ L.tipTree }}</div>
      </div>
    </div>

    <div class="icon-board" v-loading="loading">
      <div class="icon-card">
        <div class="icon-badge tone-amber"><el-icon :size="28"><Warning /></el-icon></div>
        <div class="icon-meta">
          <div class="icon-label">{{ L.emit }}</div>
          <div class="icon-value">{{ fmt(summary.emitTco2) }} <span>tCO2</span></div>
        </div>
      </div>
      <div class="icon-card eco-card">
        <div class="icon-badge tone-green"><el-icon :size="28"><CircleCheck /></el-icon></div>
        <div class="icon-meta">
          <div class="icon-label">{{ L.reduce }}</div>
          <div class="icon-value eco-num">{{ fmt(summary.reduceTco2) }} <span>tCO2</span></div>
        </div>
      </div>
      <div class="icon-card eco-card">
        <div class="icon-badge tone-lime"><el-icon :size="28"><Sunny /></el-icon></div>
        <div class="icon-meta">
          <div class="icon-label">{{ L.green }}</div>
          <div class="icon-value eco-num">{{ fmt(summary.greenOffsetTco2) }} <span>tCO2</span></div>
        </div>
      </div>
      <div class="icon-card">
        <div class="icon-badge tone-teal"><el-icon :size="28"><TrendCharts /></el-icon></div>
        <div class="icon-meta">
          <div class="icon-label">{{ L.net }}</div>
          <div class="icon-value">{{ fmt(summary.netTco2) }} <span>tCO2</span></div>
        </div>
      </div>
      <div class="icon-card eco-card">
        <div class="icon-badge tone-blue"><el-icon :size="28"><DataAnalysis /></el-icon></div>
        <div class="icon-meta">
          <div class="icon-label">{{ L.progress }}</div>
          <div class="icon-value eco-num">{{ fmt(summary.neutralityPct, 1) }} <span>%</span></div>
        </div>
      </div>
      <div class="icon-card eco-card trees-card">
        <div class="icon-badge tone-forest"><el-icon :size="28"><Opportunity /></el-icon></div>
        <div class="icon-meta">
          <div class="icon-label">{{ L.trees }}</div>
          <div class="icon-value eco-num">{{ summary.treesEquiv ?? '-' }} <span>{{ L.treeUnit }}</span></div>
        </div>
      </div>
    </div>

    <el-row :gutter="12" style="margin-bottom: 12px">
      <el-col :xs="24" :md="8">
        <el-card shadow="never" v-loading="loading">
          <template #header>
            <div class="panel-head">
              <span>{{ L.status }}</span>
              <el-tag :type="levelTag" size="small">{{ levelLabel }}</el-tag>
            </div>
          </template>
          <div ref="gaugeRef" style="height: 260px"></div>
          <div class="factor-tip">{{ L.factor }} {{ summary.factor ?? '-' }} {{ summary.factorUnit || 'tCO2/MWh' }}</div>
        </el-card>
      </el-col>
      <el-col :xs="24" :md="16">
        <el-card shadow="never" v-loading="loading">
          <template #header>
            <div class="panel-head"><span>{{ L.daily }}</span></div>
          </template>
          <div ref="trendRef" style="height: 260px"></div>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never">
      <template #header>
        <div class="panel-head">
          <span>{{ L.ledger }}</span>
          <span class="panel-sub">{{ L.ledgerSub }}</span>
        </div>
      </template>
      <el-table :data="byMeter" class="data-table" v-loading="loading">
        <el-table-column :label="L.meter" prop="meterName" min-width="140" show-overflow-tooltip />
        <el-table-column :label="L.code" prop="meterNo" width="120" />
        <el-table-column :label="L.type" prop="resourceType" width="100" align="center">
          <template #default="scope">{{ typeLabel(scope.row.resourceType) }}</template>
        </el-table-column>
        <el-table-column :label="L.mwh" prop="actualMwh" width="130" align="center" />
        <el-table-column :label="L.after" prop="afterMwh" width="120" align="center" />
        <el-table-column :label="L.cut" prop="cutMwh" width="110" align="center" />
        <el-table-column :label="L.emitCol" prop="emitTco2" width="110" align="center" />
        <el-table-column :label="L.reduceCol" prop="reduceTco2" width="110" align="center" />
        <el-table-column :label="L.greenCol" prop="greenOffsetTco2" width="130" align="center" />
      </el-table>
    </el-card>
  </div>
</template>

<script setup name="VppCarbon">
import { getCarbonSummary } from '@/api/vpp/carbon'
import { carbonLabels, levelText, typeLabel } from '@/api/vpp/carbonLabels'
import { CircleCheck, Warning, Sunny, TrendCharts, DataAnalysis, Opportunity } from '@element-plus/icons-vue'
import * as echarts from 'echarts'

const L = carbonLabels
const loading = ref(false)
const summary = ref({})
const byMeter = ref([])
const dateRange = ref([])
const gaugeRef = ref(null)
const trendRef = ref(null)
const balanceRef = ref(null)
let gaugeChart = null
let trendChart = null
let balanceChart = null

function todayStr() {
  const d = new Date()
  const p = n => String(n).padStart(2, '0')
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate())
}

function shiftDay(base, delta) {
  const d = new Date(base + 'T00:00:00')
  d.setDate(d.getDate() + delta)
  const p = n => String(n).padStart(2, '0')
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate())
}

function resetRange() {
  const end = todayStr()
  dateRange.value = [shiftDay(end, -6), end]
  loadData()
}

function fmt(n, digits = 3) {
  if (n == null || n === '' || Number.isNaN(Number(n))) return '-'
  return Number(n).toFixed(digits)
}

/** Prefer levelCode; else derive from % so never show backend Chinese (may be garbled). */
function resolveLevelCode() {
  const code = summary.value.levelCode
  if (code && levelText[code]) return code
  const pct = Number(summary.value.neutralityPct) || 0
  if (pct >= 100) return 'DONE'
  if (pct >= 60) return 'NEAR'
  if (pct >= 30) return 'PUSH'
  return 'NEED'
}

const levelLabel = computed(() => levelText[resolveLevelCode()] || '-')

const levelTag = computed(() => {
  const code = resolveLevelCode()
  if (code === 'DONE') return 'success'
  if (code === 'NEAR') return ''
  if (code === 'PUSH') return 'warning'
  return 'info'
})

const offsetTotal = computed(() => {
  const a = Number(summary.value.reduceTco2) || 0
  const b = Number(summary.value.greenOffsetTco2) || 0
  return a + b
})

const reduceShare = computed(() => {
  const emit = Number(summary.value.emitTco2) || 0
  const r = Number(summary.value.reduceTco2) || 0
  if (emit <= 0) return 0
  return Math.min(100, (r / emit) * 100)
})

const greenShare = computed(() => {
  const emit = Number(summary.value.emitTco2) || 0
  const g = Number(summary.value.greenOffsetTco2) || 0
  if (emit <= 0) return 0
  return Math.min(100 - reduceShare.value, (g / emit) * 100)
})

const netBarPct = computed(() => {
  const emit = Number(summary.value.emitTco2) || 0
  const net = Math.max(0, Number(summary.value.netTco2) || 0)
  if (emit <= 0) return 0
  return Math.min(100, (net / emit) * 100)
})

function ensureCharts() {
  if (gaugeRef.value && !gaugeChart) {
    gaugeChart = echarts.init(gaugeRef.value)
  }
  if (trendRef.value && !trendChart) {
    trendChart = echarts.init(trendRef.value)
  }
  if (balanceRef.value && !balanceChart) {
    balanceChart = echarts.init(balanceRef.value)
  }
  window.addEventListener('resize', resizeCharts)
}

function resizeCharts() {
  gaugeChart && gaugeChart.resize()
  trendChart && trendChart.resize()
  balanceChart && balanceChart.resize()
}

function renderBalance() {
  if (!balanceChart) return
  const reduce = Math.max(0, Number(summary.value.reduceTco2) || 0)
  const green = Math.max(0, Number(summary.value.greenOffsetTco2) || 0)
  const net = Math.max(0, Number(summary.value.netTco2) || 0)
  const pct = Number(summary.value.neutralityPct) || 0
  balanceChart.setOption({
    backgroundColor: 'transparent',
    tooltip: { trigger: 'item', formatter: '{b}: {c} tCO2 ({d}%)' },
    series: [
      {
        type: 'pie',
        radius: ['58%', '78%'],
        center: ['50%', '52%'],
        avoidLabelOverlap: true,
        label: { show: false },
        labelLine: { show: false },
        data: [
          { value: reduce > 0 ? reduce : 0.0001, name: L.reduce, itemStyle: { color: '#3cb889' } },
          { value: green > 0 ? green : 0.0001, name: L.green, itemStyle: { color: '#3aa0d8' } },
          { value: net > 0 ? net : 0.0001, name: L.net, itemStyle: { color: 'rgba(212,168,75,0.55)' } }
        ],
        emphasis: { scale: true, scaleSize: 6 }
      },
      {
        type: 'pie',
        radius: ['0%', '48%'],
        center: ['50%', '52%'],
        silent: true,
        label: {
          show: true,
          position: 'center',
          formatter: () => `{a|${pct.toFixed(1)}%}\n{b|${L.progress}}`,
          rich: {
            a: { fontSize: 24, fontWeight: 700, color: '#e8f6ff', lineHeight: 32 },
            b: { fontSize: 12, color: '#8fb7e6', lineHeight: 18 }
          }
        },
        data: [{ value: 1, itemStyle: { color: 'rgba(10, 31, 51, 0.95)' } }]
      }
    ]
  }, true)
}

function renderGauge(pct) {
  if (!gaugeChart) return
  const v = Math.min(100, Math.max(0, Number(pct) || 0))
  gaugeChart.setOption({
    series: [{
      type: 'gauge',
      min: 0,
      max: 100,
      splitNumber: 5,
      radius: '90%',
      axisLine: {
        lineStyle: {
          width: 14,
          color: [
            [0.3, '#d4a84b'],
            [0.55, '#3aa0d8'],
            [1, '#3cb889']
          ]
        }
      },
      pointer: { width: 4, itemStyle: { color: '#e8f4ff' } },
      axisTick: { show: false },
      splitLine: { length: 10, lineStyle: { color: '#8fb7e6' } },
      axisLabel: { color: '#8fb7e6', distance: 12, fontSize: 10 },
      detail: {
        valueAnimation: true,
        formatter: '{value}%',
        color: '#e8f4ff',
        fontSize: 22,
        offsetCenter: [0, '70%']
      },
      title: { show: false },
      data: [{ value: Number(v.toFixed(1)), name: L.neutral }]
    }]
  }, true)
}

function renderTrend(days) {
  if (!trendChart) return
  const labels = []
  const emit = []
  const reduce = []
  const green = []
  ;(days || []).forEach(d => {
    labels.push(d.tradeDate)
    emit.push(Number(d.emitTco2) || 0)
    reduce.push(Number(d.reduceTco2) || 0)
    green.push(Number(d.greenOffsetTco2) || 0)
  })
  trendChart.setOption({
    backgroundColor: 'transparent',
    tooltip: { trigger: 'axis' },
    legend: { data: [L.emitShort, L.reduce, L.green], textStyle: { color: '#8fb7e6' } },
    grid: { left: 48, right: 20, top: 40, bottom: 32 },
    xAxis: {
      type: 'category',
      data: labels,
      axisLabel: { color: '#8fb7e6' },
      axisLine: { lineStyle: { color: 'rgba(58,160,216,0.35)' } }
    },
    yAxis: {
      type: 'value',
      name: 'tCO2',
      nameTextStyle: { color: '#8fb7e6' },
      axisLabel: { color: '#8fb7e6' },
      splitLine: { lineStyle: { color: 'rgba(58,160,216,0.12)' } }
    },
    series: [
      { name: L.emitShort, type: 'bar', data: emit, itemStyle: { color: '#d4a84b' } },
      { name: L.reduce, type: 'bar', data: reduce, itemStyle: { color: '#3cb889' } },
      { name: L.green, type: 'bar', data: green, itemStyle: { color: '#3aa0d8' } }
    ]
  }, true)
}

function loadData() {
  if (!dateRange.value || dateRange.value.length !== 2) {
    resetRange()
    return
  }
  loading.value = true
  getCarbonSummary({ beginDate: dateRange.value[0], endDate: dateRange.value[1] })
    .then(res => {
      const d = res.data || {}
      summary.value = d
      byMeter.value = d.byMeter || []
      nextTick(() => {
        ensureCharts()
        renderBalance()
        renderGauge(d.neutralityPct)
        renderTrend(d.byDay || [])
      })
    })
    .finally(() => { loading.value = false })
}

onMounted(() => {
  const end = todayStr()
  dateRange.value = [shiftDay(end, -6), end]
  nextTick(() => {
    ensureCharts()
    loadData()
  })
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resizeCharts)
  if (gaugeChart) { gaugeChart.dispose(); gaugeChart = null }
  if (trendChart) { trendChart.dispose(); trendChart = null }
  if (balanceChart) { balanceChart.dispose(); balanceChart = null }
})
</script>

<style scoped>
.carbon-page {
  background:
    radial-gradient(ellipse 70% 40% at 90% 0%, rgba(58, 160, 216, 0.14), transparent 55%),
    radial-gradient(ellipse 50% 30% at 10% 20%, rgba(60, 184, 137, 0.08), transparent 50%);
}
.carbon-hero {
  position: relative;
  overflow: hidden;
  border-left-color: var(--vpp-cyan, #3aa0d8) !important;
}
.eco-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 8px;
  padding: 4px 10px;
  border-radius: 4px;
  font-size: 12px;
  color: var(--vpp-text-strong, #e8f6ff);
  background: rgba(58, 160, 216, 0.16);
  border: 1px solid rgba(58, 160, 216, 0.35);
}
.eco-badge .leaf { display: inline-flex; color: var(--vpp-mint, #3cb889); }
.eco-slogan {
  margin-top: 6px !important;
  color: var(--vpp-text-muted, #8fb7e6) !important;
  font-size: 13px !important;
}

.carbon-hero-grid {
  display: grid;
  grid-template-columns: 1.15fr 0.95fr;
  gap: 14px;
  margin-bottom: 14px;
}
.carbon-hero { margin-bottom: 0 !important; }
.hero-metrics {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
  margin-top: 14px;
}
.hm {
  padding: 10px 12px;
  border-radius: 6px;
  background: rgba(10, 31, 51, 0.55);
  border: 1px solid rgba(58, 160, 216, 0.2);
}
.hm-k { font-size: 12px; color: var(--vpp-text-muted, #8fb7e6); margin-bottom: 4px; }
.hm-v { font-size: 18px; font-weight: 650; color: var(--vpp-text-strong, #e8f6ff); }
.hm-v small { font-size: 11px; font-weight: 400; color: var(--vpp-text-muted, #8fb7e6); margin-left: 2px; }

.balance-panel {
  padding: 14px 16px;
  border-radius: 8px;
  border: 1px solid rgba(58, 160, 216, 0.28);
  background:
    linear-gradient(145deg, rgba(10, 40, 64, 0.72), rgba(8, 24, 40, 0.55));
  min-height: 220px;
}
.balance-head {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 6px;
  font-weight: 600;
  color: var(--vpp-text-strong, #e8f6ff);
}
.balance-hint { font-size: 12px; font-weight: 400; color: var(--vpp-text-muted, #8fb7e6); }
.balance-body {
  display: grid;
  grid-template-columns: 1.1fr 0.9fr;
  gap: 8px;
  align-items: center;
}
.balance-chart { width: 100%; height: 210px; }
.balance-side { display: flex; flex-direction: column; gap: 8px; }
.bs-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 10px;
  border-radius: 6px;
  background: rgba(6, 21, 37, 0.45);
  border: 1px solid rgba(58, 160, 216, 0.14);
}
.bs-dot { width: 8px; height: 8px; border-radius: 50%; flex-shrink: 0; }
.bs-row.emit .bs-dot { background: var(--vpp-amber, #d4a84b); }
.bs-row.reduce .bs-dot { background: var(--vpp-mint, #3cb889); }
.bs-row.green .bs-dot { background: var(--vpp-cyan, #3aa0d8); }
.bs-row.net .bs-dot { background: #c4a35a; }
.bs-l { font-size: 12px; color: var(--vpp-text-muted, #8fb7e6); }
.bs-n { font-size: 15px; font-weight: 650; color: var(--vpp-text-strong, #e8f6ff); }

.flow-board {
  margin-bottom: 14px;
  padding: 16px;
  border-radius: 8px;
  border: 1px solid rgba(58, 160, 216, 0.24);
  background:
    linear-gradient(120deg, rgba(10, 40, 64, 0.55), rgba(10, 28, 48, 0.4));
}
.flow-title {
  font-weight: 600;
  color: var(--vpp-text-strong, #e8f6ff);
  margin-bottom: 14px;
}
.flow-track {
  display: grid;
  grid-template-columns: 1fr auto 1fr auto 1fr auto 1fr;
  gap: 6px;
  align-items: stretch;
}
.flow-node {
  padding: 12px;
  border-radius: 8px;
  background: rgba(10, 31, 51, 0.55);
  border: 1px solid rgba(58, 160, 216, 0.2);
  min-height: 110px;
}
.flow-node.n-emit { border-color: rgba(212, 168, 75, 0.4); }
.flow-node.n-reduce { border-color: rgba(60, 184, 137, 0.45); }
.flow-node.n-green { border-color: rgba(58, 160, 216, 0.45); }
.flow-node.n-net { border-color: rgba(196, 163, 90, 0.4); }
.fn-top { font-size: 12px; color: var(--vpp-text-muted, #8fb7e6); margin-bottom: 6px; }
.fn-val { font-size: 22px; font-weight: 700; color: var(--vpp-text-strong, #e8f6ff); line-height: 1.1; }
.fn-unit { font-size: 11px; color: var(--vpp-text-muted, #8fb7e6); margin: 4px 0 10px; }
.fn-bar {
  height: 6px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.08);
  overflow: hidden;
}
.fn-bar i {
  display: block;
  height: 100%;
  background: linear-gradient(90deg, #2a7aa8, var(--vpp-cyan, #3aa0d8));
  transition: width 0.55s ease;
}
.fn-bar.emit i { background: linear-gradient(90deg, #c4a35a, var(--vpp-amber, #d4a84b)); }
.fn-bar.reduce i { background: linear-gradient(90deg, #2a7a5a, var(--vpp-mint, #3cb889)); }
.fn-bar.green i { background: linear-gradient(90deg, #2a7aa8, var(--vpp-cyan, #3aa0d8)); }
.fn-bar.net i { background: linear-gradient(90deg, #c4a35a, var(--vpp-amber, #d4a84b)); }
.flow-arrow {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-width: 48px;
}
.fa-line {
  width: 28px;
  height: 2px;
  background: linear-gradient(90deg, rgba(60, 184, 137, 0.2), var(--vpp-mint, #3cb889));
  position: relative;
}
.fa-line::after {
  content: '';
  position: absolute;
  right: -1px;
  top: -3px;
  border: 4px solid transparent;
  border-left-color: var(--vpp-mint, #3cb889);
}
.fa-line.green { background: linear-gradient(90deg, rgba(58, 160, 216, 0.2), var(--vpp-cyan, #3aa0d8)); }
.fa-line.green::after { border-left-color: var(--vpp-cyan, #3aa0d8); }
.fa-line.muted { background: linear-gradient(90deg, rgba(143, 183, 230, 0.15), #8fb7e6); }
.fa-line.muted::after { border-left-color: #8fb7e6; }
.fa-chip {
  font-size: 11px;
  padding: 2px 6px;
  border-radius: 4px;
  color: var(--vpp-text-strong, #e8f6ff);
  background: rgba(60, 184, 137, 0.2);
  border: 1px solid rgba(60, 184, 137, 0.35);
  white-space: nowrap;
}
.fa-chip.green { color: var(--vpp-text-strong, #e8f6ff); background: rgba(58, 160, 216, 0.2); border-color: rgba(58, 160, 216, 0.35); }
.fa-chip.muted { color: #c8dced; background: rgba(143, 183, 230, 0.15); border-color: rgba(143, 183, 230, 0.25); }

.eco-tips {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
  margin-top: 12px;
}
.eco-tip {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 8px 10px;
  border-radius: 6px;
  font-size: 12px;
  line-height: 1.45;
  color: var(--vpp-text, #c8dced);
  background: rgba(10, 31, 51, 0.45);
  border: 1px solid rgba(58, 160, 216, 0.16);
}
.tip-ico {
  width: 10px;
  height: 10px;
  margin-top: 4px;
  border-radius: 50%;
  flex-shrink: 0;
}
.tip-leaf { background: var(--vpp-mint, #3cb889); box-shadow: 0 0 8px rgba(60, 184, 137, 0.4); }
.tip-sun { background: var(--vpp-amber, #d4a84b); box-shadow: 0 0 8px rgba(212, 168, 75, 0.4); }
.tip-tree { background: var(--vpp-cyan, #3aa0d8); box-shadow: 0 0 8px rgba(58, 160, 216, 0.4); }

.icon-board {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 14px;
}
.icon-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px;
  border: 1px solid rgba(58, 160, 216, 0.22);
  background: rgba(10, 28, 48, 0.35);
  border-radius: 6px;
  min-height: 84px;
}
.icon-card.eco-card {
  border-color: rgba(58, 160, 216, 0.28);
  background: linear-gradient(160deg, rgba(10, 40, 64, 0.5), rgba(10, 28, 48, 0.35));
}
.icon-card.trees-card {
  box-shadow: inset 0 0 0 1px rgba(58, 160, 216, 0.1);
}
.icon-badge {
  width: 48px;
  height: 48px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.tone-blue { background: rgba(58, 160, 216, 0.28); color: #5ec8f0; }
.tone-green { background: rgba(60, 184, 137, 0.22); color: var(--vpp-mint, #3cb889); }
.tone-lime { background: rgba(58, 160, 216, 0.22); color: #5ec8f0; }
.tone-amber { background: rgba(212, 168, 75, 0.28); color: var(--vpp-amber, #d4a84b); }
.tone-cyan { background: rgba(94, 200, 240, 0.22); color: #7ad4f5; }
.tone-teal { background: rgba(60, 184, 137, 0.2); color: var(--vpp-mint, #3cb889); }
.tone-forest { background: rgba(58, 160, 216, 0.22); color: var(--vpp-cyan, #3aa0d8); }
.tone-slate { background: rgba(143, 183, 230, 0.18); color: #8fb7e6; }
.icon-label { font-size: 12px; color: #8fb7e6; margin-bottom: 4px; }
.icon-value { font-size: 18px; font-weight: 600; color: #e8f4ff; }
.icon-value.eco-num { color: var(--vpp-mint, #3cb889); }
.icon-value span { font-size: 12px; font-weight: 400; color: #8fb7e6; margin-left: 2px; }
.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  font-weight: 600;
}
.panel-sub { font-size: 12px; font-weight: 400; color: var(--vpp-text-muted, #8fb7e6); }
.factor-tip {
  text-align: center;
  font-size: 12px;
  color: #8fb7e6;
  margin-top: -8px;
  padding-bottom: 8px;
}
@media (max-width: 1200px) {
  .carbon-hero-grid { grid-template-columns: 1fr; }
  .flow-track {
    grid-template-columns: 1fr;
  }
  .flow-arrow {
    flex-direction: row;
    min-height: 28px;
  }
  .fa-line { width: 40px; }
  .icon-board { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .eco-tips { grid-template-columns: 1fr; }
  .hero-metrics { grid-template-columns: 1fr; }
}
@media (max-width: 720px) {
  .icon-board { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .balance-body { grid-template-columns: 1fr; }
}
</style>
