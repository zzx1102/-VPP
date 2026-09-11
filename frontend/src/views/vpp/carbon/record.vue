<template>
<!-- VPP-MODULE: carbon record (style aligned with carbon calc) -->
  <div class="app-container vpp-page carbon-page">
    <div class="carbon-hero-grid">
      <div class="page-hero carbon-hero">
        <div class="eco-badge">
          <span class="leaf" aria-hidden="true">
            <svg viewBox="0 0 24 24" width="16" height="16"><path fill="currentColor" d="M17 8C8 10 5.9 16.17 3.82 21.34L5.71 22.23C8.27 14.93 12.5 12.58 17 12.58V8M17 7A5 5 0 0 0 12 2C12 7.55 15.45 11 21 11A5 5 0 0 0 17 7Z"/></svg>
          </span>
          {{ L.ecoBadge }}
        </div>
        <h3>减排台账</h3>
        <p>{{ L.ledgerSub }}</p>
        <p class="eco-slogan">分户号核对排放、调控减排与绿电抵消明细</p>
        <div class="hero-metrics">
          <div class="hm">
            <div class="hm-k">{{ L.emit }}</div>
            <div class="hm-v">{{ fmt(summary.emitTco2) }} <small>tCO2</small></div>
          </div>
          <div class="hm">
            <div class="hm-k">{{ L.reduce }}</div>
            <div class="hm-v">{{ fmt(summary.reduceTco2) }} <small>tCO2</small></div>
          </div>
          <div class="hm">
            <div class="hm-k">{{ L.green }}</div>
            <div class="hm-v">{{ fmt(summary.greenOffsetTco2) }} <small>tCO2</small></div>
          </div>
        </div>
      </div>

      <div class="balance-panel" v-loading="loading">
        <div class="balance-head">
          <span>{{ L.ledger }}</span>
          <span class="balance-hint">共 {{ byMeter.length }} 户</span>
        </div>
        <div class="type-board">
          <div class="type-card" v-for="item in typeStats" :key="item.key">
            <div class="type-k">{{ item.label }}</div>
            <div class="type-v">{{ item.count }} <small>户</small></div>
            <div class="type-sub">减排 {{ fmt(item.reduce) }} tCO2</div>
          </div>
        </div>
      </div>
    </div>

    <el-form :inline="true" class="query-card">
      <el-form-item label="用户">
        <el-select
          v-model="customerId"
          clearable
          filterable
          placeholder="全部用户"
          style="width: 180px"
          @change="onCustomerChange"
        >
          <el-option
            v-for="c in customerOptions"
            :key="c.customerId"
            :label="c.customerName"
            :value="c.customerId"
          />
        </el-select>
      </el-form-item>
      <el-form-item label="户号">
        <el-select
          v-model="meterId"
          clearable
          filterable
          placeholder="全部户号"
          style="width: 220px"
        >
          <el-option
            v-for="m in filteredMeterOptions"
            :key="m.meterId"
            :label="meterLabel(m)"
            :value="m.meterId"
          />
        </el-select>
      </el-form-item>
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
        <el-button type="primary" icon="Search" :loading="loading" @click="loadData">查询</el-button>
        <el-button icon="Refresh" @click="resetRange">{{ L.near7 }}</el-button>
        <el-button @click="$router.push('/carbon/calc')">碳排核算</el-button>
      </el-form-item>
    </el-form>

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
          <div class="icon-label">户号数</div>
          <div class="icon-value eco-num">{{ byMeter.length }} <span>户</span></div>
        </div>
      </div>
    </div>

    <el-card shadow="never" class="ledger-card" v-loading="loading">
      <template #header>
        <div class="panel-head">
          <span>{{ L.ledger }}</span>
          <span class="panel-sub">{{ L.ledgerSub }}</span>
        </div>
      </template>
      <el-table :data="byMeter" class="data-table" empty-text="暂无分户数据">
        <el-table-column label="用户" prop="customerName" min-width="120" show-overflow-tooltip />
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

<script setup name="VppCarbonRecord">
import { getCarbonSummary } from '@/api/vpp/carbon'
import { carbonLabels, typeLabel } from '@/api/vpp/carbonLabels'
import { customerOptions as fetchCustomerOptions } from '@/api/vpp/customer'
import { meterOptions as fetchMeterOptions } from '@/api/vpp/meter'
import { CircleCheck, Warning, Sunny, TrendCharts, DataAnalysis, Opportunity } from '@element-plus/icons-vue'

const L = carbonLabels
const loading = ref(false)
const summary = ref({})
const byMeter = ref([])
const dateRange = ref([])
const customerId = ref(undefined)
const meterId = ref(undefined)
const customerOptions = ref([])
const meterOptions = ref([])

const filteredMeterOptions = computed(() => {
  if (!customerId.value) return meterOptions.value
  return meterOptions.value.filter(m => Number(m.customerId) === Number(customerId.value))
})

const typeStats = computed(() => {
  const keys = [
    { key: 'LOAD', label: L.load },
    { key: 'STORAGE', label: L.storage },
    { key: 'PV', label: L.pv },
    { key: 'CHARGE', label: L.charge }
  ]
  return keys.map(item => {
    const rows = byMeter.value.filter(r => r.resourceType === item.key)
    const reduce = rows.reduce((s, r) => s + (Number(r.reduceTco2) || 0) + (Number(r.greenOffsetTco2) || 0), 0)
    return { ...item, count: rows.length, reduce }
  }).filter(item => item.count > 0)
})

function meterLabel(m) {
  if (!m) return '-'
  const name = m.meterName || m.meterNo || ('#' + m.meterId)
  const no = m.meterNo && m.meterName ? ' (' + m.meterNo + ')' : ''
  return name + no
}

function onCustomerChange() {
  if (!meterId.value) return
  const ok = filteredMeterOptions.value.some(m => Number(m.meterId) === Number(meterId.value))
  if (!ok) meterId.value = undefined
}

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

function fmt(n, digits = 3) {
  if (n == null || n === '' || Number.isNaN(Number(n))) return '-'
  return Number(n).toFixed(digits)
}

function loadOptions() {
  return Promise.all([
    fetchCustomerOptions().then(res => { customerOptions.value = res.data || res.rows || [] }),
    fetchMeterOptions().then(res => { meterOptions.value = res.data || res.rows || [] })
  ])
}

function resetRange() {
  const end = todayStr()
  dateRange.value = [shiftDay(end, -6), end]
  customerId.value = undefined
  meterId.value = undefined
  loadData()
}

function loadData() {
  if (!dateRange.value || dateRange.value.length !== 2) {
    resetRange()
    return
  }
  loading.value = true
  const params = {
    beginDate: dateRange.value[0],
    endDate: dateRange.value[1]
  }
  if (customerId.value) params.customerId = customerId.value
  if (meterId.value) params.meterId = meterId.value
  getCarbonSummary(params).then(res => {
    const data = res.data || {}
    summary.value = data
    byMeter.value = data.byMeter || []
  }).finally(() => { loading.value = false })
}

onMounted(() => {
  const end = todayStr()
  dateRange.value = [shiftDay(end, -6), end]
  loadOptions().finally(() => loadData())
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
  border-left-color: var(--vpp-mint, #3cb889) !important;
  margin-bottom: 0 !important;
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
  background: rgba(60, 184, 137, 0.16);
  border: 1px solid rgba(60, 184, 137, 0.35);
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
  background: linear-gradient(145deg, rgba(10, 40, 64, 0.72), rgba(8, 24, 40, 0.55));
  min-height: 220px;
}
.balance-head {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 14px;
  font-weight: 600;
  color: var(--vpp-text-strong, #e8f6ff);
}
.balance-hint { font-size: 12px; font-weight: 400; color: var(--vpp-text-muted, #8fb7e6); }
.type-board {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}
.type-card {
  padding: 12px;
  border-radius: 6px;
  background: rgba(6, 21, 37, 0.45);
  border: 1px solid rgba(58, 160, 216, 0.14);
}
.type-k { font-size: 12px; color: var(--vpp-text-muted, #8fb7e6); margin-bottom: 6px; }
.type-v { font-size: 20px; font-weight: 650; color: var(--vpp-text-strong, #e8f6ff); }
.type-v small { font-size: 12px; font-weight: 400; color: var(--vpp-text-muted, #8fb7e6); }
.type-sub { margin-top: 6px; font-size: 12px; color: var(--vpp-mint, #3cb889); }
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
.tone-teal { background: rgba(60, 184, 137, 0.2); color: var(--vpp-mint, #3cb889); }
.tone-forest { background: rgba(58, 160, 216, 0.22); color: var(--vpp-cyan, #3aa0d8); }
.icon-label { font-size: 12px; color: #8fb7e6; margin-bottom: 4px; }
.icon-value { font-size: 18px; font-weight: 600; color: #e8f4ff; }
.icon-value.eco-num { color: var(--vpp-mint, #3cb889); }
.icon-value span { font-size: 12px; font-weight: 400; color: #8fb7e6; margin-left: 2px; }
.ledger-card {
  margin-bottom: 12px;
  background: rgba(10, 28, 48, 0.35);
  border: 1px solid rgba(58, 160, 216, 0.22);
}
.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  font-weight: 600;
}
.panel-sub { font-size: 12px; font-weight: 400; color: var(--vpp-text-muted, #8fb7e6); }
@media (max-width: 1200px) {
  .carbon-hero-grid { grid-template-columns: 1fr; }
  .icon-board { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .hero-metrics { grid-template-columns: 1fr; }
}
@media (max-width: 720px) {
  .icon-board { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .type-board { grid-template-columns: 1fr; }
}
</style>
