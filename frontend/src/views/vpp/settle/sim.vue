<template>
<!-- VPP-MODULE: settle sim + 调控成绩单 -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>收益模拟测算</h3>
        <p>选择已完成/已下发的调控计划，模拟生成激励、惩罚与净收益，结果写入结算台账；生成后自动出具「调控成绩单」。</p>
      </div>
    </div>

    <el-form :model="queryParams" :inline="true" class="query-card">
      <el-form-item label="调控计划">
        <el-select v-model="selectedPlanId" clearable filterable placeholder="选择计划" style="width: 280px">
          <el-option
            v-for="p in planOptions"
            :key="p.planId"
            :label="planLabel(p)"
            :value="p.planId"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="success" :loading="generating" @click="handleGenerate">生成结算</el-button>
        <el-button
          v-hasPermi="['vpp:plan:query']"
          type="primary"
          plain
          :disabled="!selectedPlanId"
          :loading="reportLoading"
          @click="openReport(selectedPlanId)"
        >查看成绩单</el-button>
        <el-button @click="$router.push('/settle/detail')">查看结算台账</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="previewList" class="data-table">
      <el-table-column label="交易日" prop="tradeDate" width="120" align="center">
        <template #default="scope">{{ formatDate(scope.row.tradeDate) }}</template>
      </el-table-column>
      <el-table-column label="用户" prop="customerName" min-width="120" />
      <el-table-column label="户号" prop="meterName" min-width="120" />
      <el-table-column label="计划" prop="planName" min-width="140" />
      <el-table-column label="目标电量MWh" prop="targetMwh" width="120" align="center" />
      <el-table-column label="执行电量MWh" prop="execMwh" width="120" align="center" />
      <el-table-column label="激励金额" prop="incentiveAmount" width="110" align="center" />
      <el-table-column label="惩罚金额" prop="penaltyAmount" width="110" align="center" />
      <el-table-column label="净收益" prop="netAmount" width="110" align="center" />
      <el-table-column label="操作" width="120" align="center" fixed="right">
        <template #default="scope">
          <el-button
            v-hasPermi="['vpp:plan:query']"
            link
            type="primary"
            :disabled="!scope.row.planId"
            @click="openReport(scope.row.planId)"
          >成绩单</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      title="调控成绩单"
      v-model="reportOpen"
      width="78%"
      top="4vh"
      append-to-body
      destroy-on-close
      class="report-dialog"
      @opened="renderReportChart"
      @closed="disposeReportChart"
    >
      <div id="vpp-plan-report" class="vpp-report-fragment" v-loading="reportLoading">
        <div v-if="report" class="report-body">
          <div class="report-head">
            <div>
              <div class="report-title">调控成绩单</div>
              <div class="report-sub">
                {{ reportPlan.planNo || ('计划#' + (reportPlan.planId != null ? reportPlan.planId : '-')) }}
                · {{ reportPlan.planName || '未命名计划' }}
                · {{ formatDate(reportPlan.tradeDate) }}
              </div>
            </div>
            <div class="report-head-right">
              <div class="report-level">
                <span class="report-level-label">建议力度</span>
                <el-tag v-if="suggestLevel" :class="'lv-' + suggestLevel.tone" size="small">{{ suggestLevel.text }}</el-tag>
                <span v-else class="report-level-empty">-</span>
              </div>
              <div class="report-gen-time">依据目标达成率 · 生成于 {{ generatedAt }}</div>
            </div>
          </div>

          <div class="report-meta">
            <div class="meta-item">
              <div class="meta-label">调控时段</div>
              <div class="meta-value">{{ timeRangeText }}</div>
            </div>
            <div class="meta-item">
              <div class="meta-label">覆盖户号</div>
              <div class="meta-value">{{ fmtNum(reportPlan.meterCount, 0) }} <span>个</span></div>
            </div>
            <div class="meta-item">
              <div class="meta-label">关联需求</div>
              <div class="meta-value" :title="demandText">{{ demandText }}</div>
            </div>
            <div class="meta-item">
              <div class="meta-label">调控方案</div>
              <div class="meta-value" :title="schemeText">{{ schemeText }}</div>
            </div>
          </div>

          <div class="report-section">
            <div class="section-head">
              <span class="section-title">一、计划概况</span>
              <span class="section-sub">本次调控的基本信息与参与规模</span>
            </div>
            <el-descriptions :column="3" border size="small">
              <el-descriptions-item label="计划编号">{{ reportPlan.planNo || '-' }}</el-descriptions-item>
              <el-descriptions-item label="计划名称">{{ reportPlan.planName || '-' }}</el-descriptions-item>
              <el-descriptions-item label="交易日">{{ formatDate(reportPlan.tradeDate) }}</el-descriptions-item>
              <el-descriptions-item label="状态">
                <el-tag size="small" :type="reportPlan.status === 'DONE' || reportPlan.status === 'DISPATCHED' ? 'success' : 'info'">
                  {{ statusLabel(reportPlan.status) }}
                </el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="调控时段">{{ timeRangeText }}</el-descriptions-item>
              <el-descriptions-item label="点位数">{{ fmtNum(reportPointCount, 0) }} <span>个</span></el-descriptions-item>
              <el-descriptions-item label="关联需求">{{ demandText }}</el-descriptions-item>
              <el-descriptions-item label="调控方案">{{ schemeText }}</el-descriptions-item>
              <el-descriptions-item label="覆盖户号">{{ fmtNum(reportPlan.meterCount, 0) }} 个<span v-if="reportPlan.meterNames"> · {{ reportPlan.meterNames }}</span></el-descriptions-item>
            </el-descriptions>
          </div>

          <div class="report-section">
            <div class="section-head">
              <span class="section-title">二、执行达成</span>
              <span class="section-sub">逐点目标下调与实际下调对比</span>
            </div>
            <div ref="reportChartRef" class="report-chart"></div>
            <el-empty v-if="!reportExecutions.length" class="report-inline-empty" description="未下发，暂无执行点位数据" />
            <div class="kpi-row report-kpi-row">
              <div class="kpi">
                <div class="kpi-label">单点目标下调</div>
                <div class="kpi-value">{{ fmtNum(reportSummary.targetMw, 3) }} <span>MW</span></div>
                <div class="kpi-hint">同一时刻总下调目标</div>
              </div>
              <div class="kpi">
                <div class="kpi-label">单点实际下调</div>
                <div class="kpi-value accent">{{ fmtNum(reportSummary.execMw, 3) }} <span>MW</span></div>
                <div class="kpi-hint">同一时刻总下调实际</div>
              </div>
              <div class="kpi">
                <div class="kpi-label">执行电量</div>
                <div class="kpi-value">{{ fmtNum(reportSummary.execMwh, 3) }} <span>MWh</span></div>
                <div class="kpi-hint">逐点下调累加 × 0.25h</div>
              </div>
              <div class="kpi">
                <div class="kpi-label">点位达成率</div>
                <div class="kpi-value accent">{{ pointRateText }} <span>%</span></div>
                <div class="kpi-hint">成功点位 / 总点数 {{ pointRateBasis }}</div>
              </div>
              <div class="kpi">
                <div class="kpi-label">目标达成率</div>
                <div class="kpi-value accent">{{ targetRateText }} <span>%</span></div>
                <div class="kpi-hint">实际下调 / 目标下调 {{ powerRateBasis }}</div>
              </div>
              <div class="kpi">
                <div class="kpi-label">建议力度</div>
                <div class="kpi-value">
                  <el-tag v-if="suggestLevel" :class="'lv-' + suggestLevel.tone" size="small">{{ suggestLevel.text }}</el-tag>
                  <span v-else>-</span>
                </div>
                <div class="kpi-hint">依据目标达成率</div>
              </div>
            </div>
            <div class="report-note">
              口径说明：「点位达成率」按执行记录条数统计（成功点位 / 总点数），「目标达成率」按下调电量统计（Σ实际下调 / Σ目标下调）；两者口径不同、数值不同，属正常。「单点目标/实际下调」为同一时刻的总下调功率（Σ ÷ 点位数），「执行电量」为逐点下调累加折算的电量。<span v-if="hasMeterName">图中曲线已按点号对多户号记录求和。</span>
            </div>
            <el-table :data="reportExecutions" size="small" max-height="240" class="data-table report-table">
              <el-table-column label="点号" prop="pointIndex" width="80" align="center" />
              <el-table-column label="时刻" width="90" align="center">
                <template #default="scope">{{ scope.row.pointTime || pointToLabel(scope.row.pointIndex) }}</template>
              </el-table-column>
              <el-table-column v-if="hasMeterName" label="户号" prop="meterName" min-width="120" show-overflow-tooltip />
              <el-table-column label="目标下调 MW" prop="targetDownMw" width="130" align="center">
                <template #default="scope">{{ fmtNum(scope.row.targetDownMw, 3) }}</template>
              </el-table-column>
              <el-table-column label="实际下调 MW" prop="execDownMw" width="130" align="center">
                <template #default="scope">{{ fmtNum(scope.row.execDownMw, 3) }}</template>
              </el-table-column>
              <el-table-column label="结果" prop="resultTag" width="110" align="center">
                <template #default="scope">
                  <el-tag size="small" :type="scope.row.resultTag === 'SUCCESS' ? 'success' : 'warning'">
                    {{ resultLabel(scope.row.resultTag) }}
                  </el-tag>
                </template>
              </el-table-column>
            </el-table>
          </div>

          <div class="report-section">
            <div class="section-head">
              <span class="section-title">三、结算结果</span>
              <span class="section-sub">本次调控产生的收支</span>
            </div>
            <div class="kpi-row report-kpi-row">
              <div class="kpi">
                <div class="kpi-label">结算目标电量</div>
                <div class="kpi-value">{{ fmtNum(reportSettlement.targetMwh, 3) }} <span>MWh</span></div>
              </div>
              <div class="kpi">
                <div class="kpi-label">结算执行电量</div>
                <div class="kpi-value">{{ fmtNum(reportSettlement.execMwh, 3) }} <span>MWh</span></div>
              </div>
              <div class="kpi">
                <div class="kpi-label">激励金额</div>
                <div class="kpi-value accent">{{ fmtNum(reportSettlement.incentiveAmount, 2) }} <span>元</span></div>
              </div>
              <div class="kpi">
                <div class="kpi-label">惩罚金额</div>
                <div class="kpi-value">{{ fmtNum(reportSettlement.penaltyAmount, 2) }} <span>元</span></div>
              </div>
              <div class="kpi">
                <div class="kpi-label">净额</div>
                <div class="kpi-value accent">{{ fmtNum(reportSettlement.netAmount, 2) }} <span>元</span></div>
              </div>
              <div class="kpi">
                <div class="kpi-label">结算明细</div>
                <div class="kpi-value">{{ fmtNum(reportSettlement.itemCount, 0) }} <span>条</span></div>
              </div>
            </div>
            <el-table
              v-if="settleItems.length"
              :data="settleItems"
              size="small"
              max-height="240"
              class="data-table report-table"
            >
              <el-table-column label="户号" prop="meterName" min-width="130" show-overflow-tooltip />
              <el-table-column label="用户" prop="customerName" min-width="120" show-overflow-tooltip />
              <el-table-column label="目标电量 MWh" width="130" align="center">
                <template #default="scope">{{ fmtNum(scope.row.targetMwh, 3) }}</template>
              </el-table-column>
              <el-table-column label="执行电量 MWh" width="130" align="center">
                <template #default="scope">{{ fmtNum(scope.row.execMwh, 3) }}</template>
              </el-table-column>
              <el-table-column label="执行率" width="100" align="center">
                <template #default="scope">{{ itemRate(scope.row) }}</template>
              </el-table-column>
              <el-table-column label="激励金额" width="120" align="center">
                <template #default="scope">{{ fmtNum(scope.row.incentiveAmount, 2) }}</template>
              </el-table-column>
              <el-table-column label="惩罚金额" width="120" align="center">
                <template #default="scope">{{ fmtNum(scope.row.penaltyAmount, 2) }}</template>
              </el-table-column>
              <el-table-column label="净额" width="120" align="center">
                <template #default="scope">{{ fmtNum(scope.row.netAmount, 2) }}</template>
              </el-table-column>
            </el-table>
            <div v-else class="report-unsettled">尚未结算：该计划还没有结算明细（可先在结算测算页执行「生成结算」）。</div>
          </div>

          <div class="report-section">
            <div class="section-head">
              <span class="section-title">四、碳减排效益</span>
              <span class="section-sub">按本次执行电量折算</span>
            </div>
            <div class="kpi-row report-kpi-row">
              <div class="kpi">
                <div class="kpi-label">减排量</div>
                <div class="kpi-value accent">{{ fmtNum(reportCarbon.reduceTco2, 3) }} <span>tCO₂</span></div>
              </div>
              <div class="kpi">
                <div class="kpi-label">等效植树</div>
                <div class="kpi-value">{{ fmtNum(reportCarbon.treeCount, 0) }} <span>棵</span></div>
              </div>
              <div class="kpi">
                <div class="kpi-label">排放因子</div>
                <div class="kpi-value">{{ fmtNum(reportCarbon.factor, 4) }} <span>tCO₂/MWh</span></div>
              </div>
            </div>
          </div>
        </div>
        <el-empty v-else description="暂无成绩单数据" />
      </div>
      <template #footer>
        <div class="report-footer no-print">
          <span class="form-tip">导出：调用浏览器打印窗口，可选择「另存为 PDF」，或直接对成绩单区域截图。</span>
          <div>
            <el-button type="primary" icon="Printer" :disabled="!report" @click="handlePrint">导出 / 打印</el-button>
            <el-button @click="reportOpen = false">关闭</el-button>
          </div>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="VppSettleSim">
import { listSettle, generateSettle } from '@/api/vpp/settle'
import { listPlan, getPlanReport } from '@/api/vpp/control'
import { Printer } from '@element-plus/icons-vue'
import * as echarts from 'echarts'

const { proxy } = getCurrentInstance()
const previewList = ref([])
const planOptions = ref([])
const loading = ref(false)
const generating = ref(false)
const selectedPlanId = ref(undefined)
const queryParams = reactive({ pageNum: 1, pageSize: 20, params: {} })

// ---- 调控成绩单 ----
const reportOpen = ref(false)
const reportLoading = ref(false)
const report = ref(null)
const reportChartRef = ref()
const settleItems = ref([])
const generatedAt = ref('-')
let reportChart = null
let chartMode = 'screen'

const CHART_STYLE = {
  screen: { text: '#8fb7e6', target: '#d4a84b', exec: '#3cb889', area: 'rgba(60,184,137,0.14)', split: 'rgba(58,160,216,0.12)', axis: 'rgba(58,160,216,0.35)' },
  print: { text: '#33475b', target: '#b07d1a', exec: '#0f8f63', area: 'rgba(15,143,99,0.12)', split: 'rgba(51,71,91,0.12)', axis: 'rgba(51,71,91,0.35)' }
}

const reportPlan = computed(() => report.value?.plan || {})
const reportExecutions = computed(() => report.value?.executions || [])
const reportSummary = computed(() => report.value?.summary || {})
const reportSettlement = computed(() => report.value?.settlement || {})
const reportCarbon = computed(() => report.value?.carbon || {})
const hasMeterName = computed(() => reportExecutions.value.some(i => i.meterName))

const reportPointCount = computed(() => {
  const s = reportSummary.value
  const v = s.pointCount != null ? Number(s.pointCount) : reportExecutions.value.length
  return Number.isNaN(v) ? 0 : v
})

const timeRangeText = computed(() => {
  const p = reportPlan.value
  const st = p.startTime || (p.startPoint != null ? pointToLabel(p.startPoint) : null)
  const et = p.endTime || (p.endPoint != null ? pointToLabel(p.endPoint) : null)
  if (!st && !et) return '-'
  return (st || '-') + ' - ' + (et || '-')
})

const demandText = computed(() => {
  const p = reportPlan.value
  if (p.demandTitle) return p.demandTitle + (p.demandNo ? '（' + p.demandNo + '）' : '')
  return p.demandNo || '手工计划'
})

const schemeText = computed(() => reportPlan.value.schemeName || '-')

// 点位达成率（条数口径）：后端 summary.successRate + okPoints/totalPoints，null 即未下发
const pointRateVal = computed(() => {
  const s = reportSummary.value
  if (s.successRate != null) return Number(s.successRate)
  if (s.totalPoints && s.okPoints != null) return Number(s.okPoints) / Number(s.totalPoints) * 100
  const v = reportPlan.value.successRate
  if (v != null) return Number(v)
  return null
})
const pointRateText = computed(() => {
  const v = pointRateVal.value
  return v == null || Number.isNaN(v) ? '-' : v.toFixed(2)
})
const pointRateBasis = computed(() => {
  const s = reportSummary.value
  const ok = s.okPoints != null ? Number(s.okPoints) : null
  const total = s.totalPoints != null ? Number(s.totalPoints) : null
  if (ok != null && total) return ok + ' / ' + total
  if (total) return '共 ' + total + ' 个记录点'
  return '-'
})

// 目标达成率（电量口径）：后端 summary.achieveRate，缺失时前端自算交叉校验
const targetRateVal = computed(() => {
  const s = reportSummary.value
  const v = s.achieveRate != null ? Number(s.achieveRate) : NaN
  if (!Number.isNaN(v)) return v
  const t = Number(s.targetMw)
  const e = Number(s.execMw)
  if (!Number.isNaN(t) && t > 0 && !Number.isNaN(e)) return e / t * 100
  return null
})
const targetRateText = computed(() => {
  const v = targetRateVal.value
  return v == null || Number.isNaN(v) ? '-' : v.toFixed(1)
})
const powerRateBasis = computed(() => {
  const t = Number(reportSummary.value.targetMw)
  const e = Number(reportSummary.value.execMw)
  if (Number.isNaN(t) || Number.isNaN(e)) return '-'
  return e.toFixed(3) + ' / ' + t.toFixed(3) + ' MW'
})

// 建议力度：依据目标达成率分档
const suggestLevel = computed(() => {
  if (!reportExecutions.value.length && targetRateVal.value == null) return null
  const r = targetRateVal.value
  if (r == null || Number.isNaN(r)) return null
  if (r >= 90) return { text: '达标', tone: 'ok' }
  if (r >= 70) return { text: '基本达标', tone: 'warn' }
  return { text: '未达标', tone: 'bad' }
})

function formatDate(v) {
  if (!v) return '-'
  return String(v).substring(0, 10)
}

function fmtNum(v, digits = 2) {
  if (v == null || v === '') return '-'
  const n = Number(v)
  if (Number.isNaN(n)) return '-'
  return n.toFixed(digits)
}

function statusLabel(s) {
  return ({ DRAFT: '草稿', DONE: '已完成', DISPATCHED: '已下发' })[s] || s || '-'
}

function resultLabel(tag) {
  if (tag === 'SUCCESS') return '成功'
  if (tag === 'PARTIAL') return '部分达成'
  return tag || '-'
}

function pointToLabel(i) {
  if (i == null && i !== 0) return '-'
  const n = Number(i)
  if (Number.isNaN(n)) return '-'
  const h = Math.floor(n / 4)
  const m = (n % 4) * 15
  return String(h).padStart(2, '0') + ':' + String(m).padStart(2, '0')
}

function itemRate(row) {
  const t = Number(row.targetMwh)
  const e = Number(row.execMwh)
  if (!Number.isNaN(t) && t > 0 && !Number.isNaN(e)) return (e / t * 100).toFixed(1) + '%'
  return '-'
}

function planLabel(p) {
  const st = p.status || ''
  return (p.planName || p.planNo) + ' #' + p.planId + (st ? ' [' + st + ']' : '')
}

function nowText() {
  const d = new Date()
  const pad = n => String(n).padStart(2, '0')
  return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()) + ' ' + pad(d.getHours()) + ':' + pad(d.getMinutes())
}

function loadPlans() {
  listPlan({ pageNum: 1, pageSize: 200 }).then(res => {
    planOptions.value = (res.rows || []).filter(p => p.status === 'DONE' || p.status === 'DISPATCHED' || !p.status)
    if (!planOptions.value.length) planOptions.value = res.rows || []
  })
}

function loadPreview() {
  loading.value = true
  listSettle({ pageNum: 1, pageSize: 10 }).then(res => {
    previewList.value = res.rows || []
  }).finally(() => { loading.value = false })
}

function handleGenerate() {
  if (!selectedPlanId.value) {
    proxy.$modal.msgWarning("请选择调控计划")
    return
  }
  generating.value = true
  generateSettle(selectedPlanId.value).then(() => {
    proxy.$modal.msgSuccess("结算已生成")
    loadPreview()
    openReport(selectedPlanId.value, true)
  }).finally(() => { generating.value = false })
}

function openReport(planId, silent) {
  if (planId == null || planId === '') {
    proxy.$modal.msgWarning("请先选择调控计划")
    return
  }
  reportOpen.value = true
  reportLoading.value = true
  report.value = null
  settleItems.value = []
  getPlanReport(planId).then(res => {
    report.value = res.data || null
    generatedAt.value = nowText()
    settleItems.value = reportSettlement.value.items || []
    // 分户明细兜底：report 未带 items 时复用结算台账接口（同源同口径）
    if (!settleItems.value.length && Number(reportSettlement.value.itemCount) > 0) {
      listSettle({ planId, pageNum: 1, pageSize: 100 }).then(r => {
        settleItems.value = r.rows || []
      }).catch(() => {})
    }
    nextTick(() => renderReportChart())
  }).catch(() => {
    if (!silent) reportOpen.value = false
  }).finally(() => { reportLoading.value = false })
}

// 按 pointIndex 聚合：多户号时同一点位会有多行，需先 Σ 再画线，避免同一横坐标多个点导致折线跳动
function buildChartRows() {
  const map = new Map()
  ;(reportExecutions.value || []).forEach(p => {
    const key = p.pointIndex != null ? String(p.pointIndex) : '__null__'
    if (!map.has(key)) {
      map.set(key, { pointIndex: p.pointIndex, pointTime: p.pointTime || '', targetDownMw: null, execDownMw: null })
    }
    const row = map.get(key)
    const t = Number(p.targetDownMw)
    const e = Number(p.execDownMw)
    if (!Number.isNaN(t)) row.targetDownMw = (row.targetDownMw || 0) + t
    if (!Number.isNaN(e)) row.execDownMw = (row.execDownMw || 0) + e
    if (!row.pointTime && p.pointTime) row.pointTime = p.pointTime
  })
  return Array.from(map.values()).sort((a, b) => {
    const va = Number(a.pointIndex)
    const vb = Number(b.pointIndex)
    const na = Number.isNaN(va)
    const nb = Number.isNaN(vb)
    if (na && nb) return 0
    if (na) return 1
    if (nb) return -1
    return va - vb
  })
}

function renderReportChart() {
  if (!reportChartRef.value) return
  if (!reportChart) {
    reportChart = echarts.init(reportChartRef.value)
    window.addEventListener('resize', onReportResize)
  }
  const c = CHART_STYLE[chartMode] || CHART_STYLE.screen
  const list = buildChartRows()
  const xData = []
  const target = []
  const exec = []
  ;(list || []).forEach(p => {
    xData.push(String(p.pointIndex != null ? p.pointIndex : '-'))
    target.push(p.targetDownMw != null ? Number(p.targetDownMw.toFixed(3)) : null)
    exec.push(p.execDownMw != null ? Number(p.execDownMw.toFixed(3)) : null)
  })
  reportChart.setOption({
    backgroundColor: 'transparent',
    tooltip: {
      trigger: 'axis',
      formatter: params => {
        if (!params || !params.length) return ''
        const row = list[params[0].dataIndex] || {}
        let s = '点 ' + params[0].axisValue + '（' + (row.pointTime || pointToLabel(params[0].axisValue)) + '）'
        params.forEach(p => {
          const v = p.value == null ? '-' : Number(p.value).toFixed(3)
          s += '<br/>' + p.marker + p.seriesName + '：' + v + ' MW'
        })
        return s
      }
    },
    legend: {
      data: ['目标下调 MW', '实际下调 MW'],
      textStyle: { color: c.text },
      right: 8
    },
    grid: { left: 60, right: 24, top: 40, bottom: 36 },
    xAxis: {
      type: 'category',
      name: '点索引',
      data: xData,
      axisLabel: { color: c.text },
      axisLine: { lineStyle: { color: c.axis } },
      nameTextStyle: { color: c.text }
    },
    yAxis: {
      type: 'value',
      name: 'MW',
      nameTextStyle: { color: c.text },
      axisLabel: { color: c.text },
      splitLine: { lineStyle: { color: c.split } }
    },
    series: [
      {
        name: '目标下调 MW',
        type: 'line',
        smooth: true,
        symbol: 'circle',
        symbolSize: 5,
        data: target,
        lineStyle: { width: 2, color: c.target, type: 'dashed' },
        itemStyle: { color: c.target }
      },
      {
        name: '实际下调 MW',
        type: 'line',
        smooth: true,
        symbol: 'circle',
        symbolSize: 5,
        data: exec,
        lineStyle: { width: 2.5, color: c.exec },
        itemStyle: { color: c.exec },
        areaStyle: { color: c.area }
      }
    ]
  }, true)
}

function onReportResize() {
  if (reportChart) reportChart.resize()
}

function disposeReportChart() {
  if (reportChart) {
    reportChart.dispose()
    reportChart = null
  }
  chartMode = 'screen'
  window.removeEventListener('resize', onReportResize)
}

function handlePrint() {
  if (!report.value) return
  const restore = () => {
    if (chartMode !== 'print') return
    chartMode = 'screen'
    renderReportChart()
  }
  chartMode = 'print'
  renderReportChart()
  window.addEventListener('afterprint', restore, { once: true })
  window.print()
  restore()
}

onBeforeUnmount(() => disposeReportChart())

loadPlans()
loadPreview()
</script>

<style scoped>
.report-body {
  padding: 2px 2px 6px;
}
.report-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 12px;
  border-bottom: 1px solid var(--vpp-border-soft);
}
.report-title {
  font-size: 20px;
  font-weight: 600;
  color: var(--vpp-text-strong);
  letter-spacing: 0.04em;
}
.report-sub {
  margin-top: 4px;
  font-size: 13px;
  color: var(--vpp-text-muted);
}
.report-head-right {
  text-align: right;
}
.report-level {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
}
.report-level-label,
.report-level-empty {
  font-size: 12px;
  color: var(--vpp-text-muted);
}
.report-gen-time {
  margin-top: 6px;
  font-size: 12px;
  color: var(--vpp-text-muted);
}
.report-meta {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
  margin-top: 12px;
}
.meta-item {
  border: 1px solid var(--vpp-border-soft);
  border-radius: 6px;
  background: rgba(10, 28, 48, 0.45);
  padding: 8px 12px;
  min-width: 0;
}
.meta-label {
  font-size: 12px;
  color: var(--vpp-text-muted);
  margin-bottom: 4px;
}
.meta-value {
  font-size: 15px;
  font-weight: 600;
  color: var(--vpp-text-strong);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.meta-value span {
  font-size: 12px;
  font-weight: 500;
  color: var(--vpp-text-muted);
}
.report-section {
  margin-top: 14px;
}
.section-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 8px;
}
.section-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--vpp-text-strong);
}
.section-sub {
  font-size: 12px;
  color: var(--vpp-text-muted);
}
.report-chart {
  width: 100%;
  height: 260px;
  border: 1px solid var(--vpp-border-soft);
  border-radius: 6px;
  background: rgba(10, 28, 48, 0.45);
}
.report-inline-empty {
  padding: 4px 0 8px;
}
.report-kpi-row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 10px;
  margin-bottom: 0;
}
.report-kpi-row .kpi {
  flex: 1 1 150px;
  min-width: 130px;
  border-radius: 6px;
  border: 1px solid rgba(58, 160, 216, 0.22);
  background: rgba(10, 28, 48, 0.45);
  padding: 10px 12px;
}
.report-kpi-row .kpi-label {
  font-size: 12px;
  color: var(--vpp-text-muted);
  margin-bottom: 6px;
}
.report-kpi-row .kpi-value {
  font-size: 19px;
  font-weight: 600;
  color: var(--vpp-text-strong);
  font-variant-numeric: tabular-nums;
}
.report-kpi-row .kpi-value span {
  font-size: 12px;
  font-weight: 500;
  color: var(--vpp-text-muted);
}
.report-kpi-row .kpi-value.accent {
  color: var(--vpp-mint);
}
.kpi-hint {
  margin-top: 4px;
  font-size: 12px;
  color: var(--vpp-text-muted);
  font-variant-numeric: tabular-nums;
}
.report-note {
  margin-top: 8px;
  font-size: 12px;
  line-height: 1.6;
  color: var(--vpp-text-muted);
}
.report-unsettled {
  margin-top: 10px;
  font-size: 12px;
  color: var(--vpp-text-muted);
}
.report-table {
  margin-top: 10px;
}
.report-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.lv-ok.el-tag,
.el-tag.lv-ok {
  background: rgba(60, 184, 137, 0.16);
  border-color: rgba(60, 184, 137, 0.45);
  color: #6fd4a8;
}
.lv-warn.el-tag,
.el-tag.lv-warn {
  background: rgba(212, 168, 75, 0.16);
  border-color: rgba(212, 168, 75, 0.45);
  color: #e0bc6a;
}
.lv-bad.el-tag,
.el-tag.lv-bad {
  background: rgba(224, 122, 95, 0.16);
  border-color: rgba(224, 122, 95, 0.45);
  color: #f0937a;
}
@media (max-width: 1100px) {
  .report-meta {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>

<style>
/* 打印/导出：仅输出成绩单弹窗主体，打印态强制白底黑字 */
@media print {
  @page {
    size: A4 landscape;
    margin: 10mm;
  }
  html, body {
    height: auto !important;
    overflow: visible !important;
    background: #ffffff !important;
    -webkit-print-color-adjust: exact;
    print-color-adjust: exact;
  }
  body * {
    visibility: hidden !important;
    box-shadow: none !important;
  }
  #vpp-plan-report,
  #vpp-plan-report * {
    visibility: visible !important;
    -webkit-print-color-adjust: exact;
    print-color-adjust: exact;
  }
  #vpp-plan-report {
    position: fixed !important;
    left: 0 !important;
    top: 0 !important;
    width: 100% !important;
    max-height: none !important;
    overflow: visible !important;
    padding: 0 !important;
    margin: 0 !important;
    background: #ffffff !important;
    color: #1f2d3d !important;
  }
  #vpp-plan-report .no-print {
    display: none !important;
  }
  #vpp-plan-report .report-head {
    border-bottom-color: #cbd8e3 !important;
  }
  #vpp-plan-report .report-title,
  #vpp-plan-report .section-title,
  #vpp-plan-report .meta-value,
  #vpp-plan-report .report-kpi-row .kpi-value {
    color: #12263a !important;
  }
  #vpp-plan-report .meta-value span,
  #vpp-plan-report .report-kpi-row .kpi-value span,
  #vpp-plan-report .report-sub,
  #vpp-plan-report .report-gen-time,
  #vpp-plan-report .report-level-label,
  #vpp-plan-report .report-level-empty,
  #vpp-plan-report .meta-label,
  #vpp-plan-report .section-sub,
  #vpp-plan-report .kpi-hint,
  #vpp-plan-report .report-note,
  #vpp-plan-report .report-unsettled,
  #vpp-plan-report .report-kpi-row .kpi-label {
    color: #55697d !important;
  }
  #vpp-plan-report .meta-item,
  #vpp-plan-report .report-kpi-row .kpi {
    background: #ffffff !important;
    border-color: #cbd8e3 !important;
  }
  #vpp-plan-report .report-chart {
    background: #ffffff !important;
    border-color: #cbd8e3 !important;
    break-inside: avoid;
    page-break-inside: avoid;
  }
  #vpp-plan-report .el-descriptions__label,
  #vpp-plan-report .el-descriptions__content {
    background: #ffffff !important;
    color: #1f2d3d !important;
    border-color: #d7e0e8 !important;
  }
  #vpp-plan-report .el-descriptions {
    break-inside: avoid;
    page-break-inside: avoid;
  }
  #vpp-plan-report .report-table.el-table,
  #vpp-plan-report .el-table {
    --el-table-bg-color: #ffffff;
    --el-table-tr-bg-color: #ffffff;
    --el-table-header-bg-color: #f2f6fa;
    --el-table-row-hover-bg-color: #f2f6fa;
    --el-table-border-color: #d7e0e8;
    --el-table-text-color: #1f2d3d;
    --el-table-header-text-color: #33475b;
  }
  #vpp-plan-report .el-table,
  #vpp-plan-report .el-table th.el-table__cell,
  #vpp-plan-report .el-table td.el-table__cell,
  #vpp-plan-report .el-table tr {
    background: #ffffff !important;
    color: #1f2d3d !important;
  }
  #vpp-plan-report .el-table th.el-table__cell {
    background: #f2f6fa !important;
  }
  #vpp-plan-report .el-tag {
    background: #eef3f8 !important;
    border-color: #b9c8d6 !important;
    color: #1f2d3d !important;
  }
  #vpp-plan-report .el-empty__description p,
  #vpp-plan-report .el-empty__image {
    color: #55697d !important;
  }
}
</style>
