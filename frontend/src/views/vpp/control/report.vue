<template>
<!-- VPP-MODULE: 调控成绩单：同一 planId 上同时呈现调控前后负荷、结算三项、碳排三项、消纳/限发与月度外推 -->
  <div class="app-container vpp-page">
    <div class="page-hero report-hero">
      <div>
        <h3>调控成绩单</h3>
        <p>一次调控的完整复盘：调控目标 vs 实际执行、结算三项、碳排三项、新能源消纳与月度外推预期效益。</p>
      </div>
      <div class="hero-actions">
        <el-button icon="Back" @click="goBack">返回</el-button>
      </div>
    </div>

    <!-- 计划选择器：URL 未带 planId 时给出 -->
    <el-form v-if="!planId" :inline="true" class="query-card">
      <el-form-item label="调控计划">
        <el-select v-model="selectedPlanId" filterable placeholder="请选择调控计划" style="width: 380px" @change="onPlanChange">
          <el-option v-for="p in planOptions" :key="p.planId" :value="p.planId" :label="planOptionLabel(p)" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" :loading="loading" @click="loadReport">查看成绩单</el-button>
      </el-form-item>
    </el-form>

    <div v-loading="loading">
      <template v-if="report">
        <!-- 计划基本信息条 -->
        <div class="panel-card">
          <div class="panel-head">
            <span>计划基本信息</span>
            <span class="panel-sub">
              计划编号 {{ text(plan.planNo) }} · 状态 {{ statusLabel(plan.status) }}
            </span>
          </div>
          <el-descriptions :column="4" border size="small" class="report-desc">
            <el-descriptions-item label="计划编号">{{ text(plan.planNo) }}</el-descriptions-item>
            <el-descriptions-item label="需求名称">{{ text(plan.demandTitle || plan.demandNo) }}</el-descriptions-item>
            <el-descriptions-item label="交易日">{{ text(plan.tradeDate) }}</el-descriptions-item>
            <el-descriptions-item label="调控时段">{{ timeRange }}</el-descriptions-item>
            <el-descriptions-item label="分摊方案">{{ text(plan.schemeName) }}</el-descriptions-item>
            <el-descriptions-item label="分摊模式">{{ allocModeLabel }}</el-descriptions-item>
            <el-descriptions-item label="参与户号">{{ meterText }}</el-descriptions-item>
            <el-descriptions-item label="点位区间">{{ pointRange }}</el-descriptions-item>
          </el-descriptions>
        </div>

        <!-- 达成率 KPI -->
        <div class="kpi-row">
          <div class="kpi">
            <div class="kpi-label">
              点位达成率
              <el-tooltip content="按执行点位统计：成功点数 ÷ 总点数" placement="top">
                <span class="kpi-tip">?</span>
              </el-tooltip>
            </div>
            <div class="kpi-value">{{ fmtNum(summary.successRate, 1) }}<span>%</span></div>
          </div>
          <div class="kpi">
            <div class="kpi-label">
              目标达成率
              <el-tooltip content="按电量统计：实际下调电量 ÷ 目标下调电量" placement="top">
                <span class="kpi-tip">?</span>
              </el-tooltip>
            </div>
            <div class="kpi-value">{{ fmtNum(summary.achieveRate, 1) }}<span>%</span></div>
          </div>
          <div class="kpi">
            <div class="kpi-label">目标下调</div>
            <div class="kpi-value">{{ fmtNum(summary.targetMw, 3) }}<span>MW</span></div>
          </div>
          <div class="kpi">
            <div class="kpi-label">实际下调</div>
            <div class="kpi-value accent">{{ fmtNum(summary.execMw, 3) }}<span>MW</span></div>
          </div>
          <div class="kpi">
            <div class="kpi-label">实际下调电量</div>
            <div class="kpi-value accent">{{ fmtNum(summary.execMwh, 3) }}<span>MWh</span></div>
          </div>
        </div>

        <!-- 同一需求的策略对照 -->
        <el-card v-if="comparisonRows.length > 1" shadow="never" class="comparison-card">
          <template #header>
            <div class="card-head">
              <span>策略对照实验</span>
              <span class="panel-sub">同一需求、同一窗口；数据与各计划成绩单同源</span>
              <el-button link type="primary" icon="Refresh" :loading="comparisonLoading" @click="loadComparison">刷新</el-button>
            </div>
          </template>
          <el-table :data="comparisonRows" size="small" class="data-table" highlight-current-row>
            <el-table-column label="策略" min-width="170" show-overflow-tooltip>
              <template #default="scope">
                <span :class="{ 'current-plan': Number(scope.row.planId) === Number(plan.planId) }">
                  {{ strategyLabel(scope.row) }}
                </span>
              </template>
            </el-table-column>
            <el-table-column label="目标达成率" width="120" align="right">
              <template #default="scope">{{ fmtNum(scope.row.achieveRate, 1) }}%</template>
            </el-table-column>
            <el-table-column label="执行电量" width="110" align="right">
              <template #default="scope">{{ fmtNum(scope.row.execMwh, 3) }} MWh</template>
            </el-table-column>
            <el-table-column label="净收益" width="110" align="right">
              <template #default="scope">{{ fmtNum(scope.row.netAmount, 2) }} ¥</template>
            </el-table-column>
            <el-table-column label="减排量" width="110" align="right">
              <template #default="scope">{{ fmtNum(scope.row.reduceTco2, 3) }} t</template>
            </el-table-column>
            <el-table-column label="光伏限发" width="110" align="right">
              <template #default="scope">{{ fmtNum(scope.row.curtailMwh, 3) }} MWh</template>
            </el-table-column>
          </el-table>
          <div class="form-tip comparison-tip">当前行以蓝色标记；未下发计划的执行、结算和碳排显示为 0 或 —，不会被当作已完成结果。</div>
        </el-card>

        <!-- 调控前后负荷对比 -->
        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <span>{{ hasCurve ? '调控前后负荷与下调目标（按 15 分钟点）' : '调控目标 vs 实际执行（按 15 分钟点）' }}</span>
              <span v-if="hasCurve" class="panel-sub">左轴「聚合负荷」：灰蓝=调控前、绿色=调控后（带面积）；右轴「下调量」：琥珀虚线=目标下调、亮青=实际下调</span>
              <span v-else class="panel-sub">curve 缺失，降级展示：同一时刻多户号已按点求和；虚线为目标下调，实线为实际下调</span>
            </div>
          </template>
          <div ref="chartRef" class="chart-host"></div>
          <el-empty v-if="!hasCurve && !chartPoints.length" description="暂无执行点位数据" :image-size="60" />
        </el-card>

        <!-- 结算三项 -->
        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <span>结算三项</span>
              <span class="panel-sub">共 {{ fmtNum(settlement.itemCount, 0) }} 条分户结算记录</span>
            </div>
          </template>
          <div class="metric-row">
            <div class="metric">
              <div class="metric-label">激励金额</div>
              <div class="metric-value up">{{ fmtNum(settlement.incentiveAmount, 2) }}<span>¥</span></div>
              <div v-if="settlement.incentivePrice != null" class="metric-sub">激励单价 {{ fmtNum(settlement.incentivePrice, 2) }} ¥/MWh</div>
            </div>
            <div class="metric">
              <div class="metric-label">偏差考核</div>
              <div class="metric-value warn">{{ fmtNum(settlement.penaltyAmount, 2) }}<span>¥</span></div>
              <div v-if="settlement.penaltyPrice != null" class="metric-sub">考核单价 {{ fmtNum(settlement.penaltyPrice, 2) }} ¥/MWh</div>
            </div>
            <div class="metric">
              <div class="metric-label">净收益</div>
              <div class="metric-value" :class="netClass">{{ fmtNum(settlement.netAmount, 2) }}<span>¥</span></div>
              <div class="metric-sub">激励 − 考核</div>
            </div>
            <div class="metric">
              <div class="metric-label">目标 / 实际电量</div>
              <div class="metric-value small">{{ fmtNum(settlement.targetMwh, 3) }} / {{ fmtNum(settlement.execMwh, 3) }}<span>MWh</span></div>
              <div class="metric-sub">结算口径电量</div>
            </div>
          </div>

          <el-table :data="settlementItems" size="small" class="data-table" max-height="320">
            <el-table-column label="户号" prop="meterName" min-width="160" show-overflow-tooltip />
            <el-table-column label="客户" prop="customerName" min-width="140" show-overflow-tooltip />
            <el-table-column label="目标 MWh" width="110" align="right">
              <template #default="scope">{{ fmtNum(scope.row.targetMwh, 3) }}</template>
            </el-table-column>
            <el-table-column label="实际 MWh" width="110" align="right">
              <template #default="scope">{{ fmtNum(scope.row.execMwh, 3) }}</template>
            </el-table-column>
            <el-table-column label="激励 ¥" width="110" align="right">
              <template #default="scope">{{ fmtNum(scope.row.incentiveAmount, 2) }}</template>
            </el-table-column>
            <el-table-column label="考核 ¥" width="110" align="right">
              <template #default="scope">{{ fmtNum(scope.row.penaltyAmount, 2) }}</template>
            </el-table-column>
            <el-table-column label="净额 ¥" width="110" align="right">
              <template #default="scope">
                <span :class="amountClass(scope.row.netAmount)">{{ fmtNum(scope.row.netAmount, 2) }}</span>
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-if="!settlementItems.length" description="暂无分户结算明细" :image-size="60" />
        </el-card>

        <!-- 碳排三项 -->
        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <span>碳排三项</span>
              <span class="panel-sub">调控减排带来的环境效益</span>
            </div>
          </template>
          <div class="metric-row">
            <div class="metric">
              <div class="metric-label">减排量</div>
              <div class="metric-value accent">{{ fmtNum(carbon.reduceTco2, 3) }}<span>tCO₂</span></div>
              <div class="metric-sub">本次调控折算减排</div>
            </div>
            <div class="metric">
              <div class="metric-label">等效植树</div>
              <div class="metric-value">{{ fmtNum(carbon.treeCount, 0) }}<span>棵</span></div>
              <div class="metric-sub">按单棵树年吸收 CO₂ 量折算</div>
            </div>
            <div class="metric">
              <div class="metric-label">排放因子</div>
              <div class="metric-value small">{{ fmtNum(carbon.factor, 4) }}<span>{{ carbon.factorUnit || 'tCO₂/MWh' }}</span></div>
              <div class="metric-sub">{{ text(carbon.factorSource) }}</div>
            </div>
          </div>
        </el-card>

        <!-- 消纳 / 限发 -->
        <el-card v-if="pv.hasPv === true" shadow="never">
          <template #header>
            <div class="card-head">
              <span>新能源消纳</span>
              <span class="panel-sub">参与光伏户号 {{ fmtNum(pv.pvMeterCount, 0) }} 个</span>
            </div>
          </template>
          <div class="metric-row">
            <div class="metric">
              <div class="metric-label">光伏消纳电量</div>
              <div class="metric-value accent">{{ fmtNum(pv.consumeMwh, 3) }}<span>MWh</span></div>
            </div>
            <div class="metric">
              <div class="metric-label">光伏限发电量</div>
              <div class="metric-value warn">{{ fmtNum(pv.curtailMwh, 3) }}<span>MWh</span></div>
            </div>
          </div>
          <div class="form-tip">消纳高、限发低，符合新能源消纳优先策略。</div>
          <div v-if="pv.note" class="form-tip">{{ pv.note }}</div>
        </el-card>

        <!-- 月度外推 -->
        <el-card v-if="monthly" shadow="never">
          <template #header>
            <div class="card-head">
              <span>若坚持做（外推估算）</span>
              <el-tag type="warning" size="small" class="vpp-tag-warn">外推估算 · 非实测</el-tag>
            </div>
          </template>
          <div class="metric-row">
            <div class="metric">
              <div class="metric-label">月度减排量</div>
              <div class="metric-value accent">{{ fmtNum(monthly.monthReduceTco2, 3) }}<span>tCO₂</span></div>
            </div>
            <div class="metric">
              <div class="metric-label">月度净收益</div>
              <div class="metric-value" :class="monthNetClass">{{ fmtNum(monthly.monthNetAmount, 2) }}<span>¥</span></div>
            </div>
            <div class="metric">
              <div class="metric-label">月度等效植树</div>
              <div class="metric-value">{{ fmtNum(monthly.monthTreeCount, 0) }}<span>棵</span></div>
            </div>
          </div>
          <div class="form-tip">按每月 {{ fmtNum(monthly.workdays, 0) }} 个工作日重复执行同一策略推算。</div>
        </el-card>

        <!-- 执行明细 -->
        <el-card shadow="never">
          <template #header>
            <div class="card-head">
              <span>执行明细</span>
              <span class="panel-sub">
                成功 {{ fmtNum(summary.okPoints, 0) }} / 总 {{ fmtNum(summary.totalPoints, 0) }} 点
              </span>
            </div>
          </template>
          <el-table :data="executions" size="small" class="data-table" max-height="360">
            <el-table-column label="点号" prop="pointIndex" width="80" align="center" />
            <el-table-column label="时刻" width="100" align="center">
              <template #default="scope">{{ pointTime(scope.row.pointIndex) }}</template>
            </el-table-column>
            <el-table-column label="户号" prop="meterName" min-width="160" show-overflow-tooltip />
            <el-table-column label="目标下调 MW" width="130" align="right">
              <template #default="scope">{{ fmtNum(scope.row.targetDownMw, 3) }}</template>
            </el-table-column>
            <el-table-column label="实际下调 MW" width="130" align="right">
              <template #default="scope">{{ fmtNum(scope.row.execDownMw, 3) }}</template>
            </el-table-column>
            <el-table-column label="结果" width="110" align="center">
              <template #default="scope">
                <el-tag :type="resultTagType(scope.row.resultTag)" size="small">{{ resultTagLabel(scope.row.resultTag) }}</el-tag>
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-if="!executions.length" description="暂无执行明细" :image-size="60" />
        </el-card>
      </template>

      <el-empty v-else-if="!loading" description="请选择调控计划以查看成绩单">
        <el-button type="primary" @click="goBack">返回调控计划</el-button>
      </el-empty>
    </div>
  </div>
</template>

<script setup name="VppControlReport">
import { getPlanComparison, getPlanReport, listPlan } from '@/api/vpp/control'
import * as echarts from 'echarts'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()

const loading = ref(false)
const comparisonLoading = ref(false)
const report = ref(null)
const comparisonRows = ref([])
const planOptions = ref([])
const selectedPlanId = ref(undefined)
const chartRef = ref(null)
let chart = null

const ALLOC_MODES = {
  BALANCED: '均衡分摊',
  INDUSTRY_FIRST: '工业优先',
  STORAGE_FIRST: '储能优先',
  CHARGE_FIRST: '充电优先',
  PRICE_WEIGHT: '按电价加权',
  CONSUME_FIRST: '消纳优先',
  AI_PPO: 'AI强化学习分摊'
}

const planId = ref(
  route.query.planId != null && route.query.planId !== ''
    ? Number(route.query.planId)
    : undefined
)

// 兜底入参：从需求页跳过来时只有 demandId / tradeDate（一键执行返回体不含 planId）
const demandId = ref(
  route.query.demandId != null && route.query.demandId !== ''
    ? Number(route.query.demandId)
    : undefined
)
const tradeDate = ref(route.query.tradeDate ? String(route.query.tradeDate).substring(0, 10) : undefined)

const plan = computed(() => report.value?.plan || {})
const summary = computed(() => report.value?.summary || {})
const settlement = computed(() => report.value?.settlement || {})
const settlementItems = computed(() => settlement.value.items || [])
const carbon = computed(() => report.value?.carbon || {})
const monthly = computed(() => carbon.value.monthly || null)
const pv = computed(() => report.value?.pv || {})
const executions = computed(() => report.value?.executions || [])

/** 后端按点聚合好的调控前后负荷曲线（已求和），优先用它 */
const curve = computed(() => {
  const c = report.value?.curve
  return Array.isArray(c) && c.length ? c : []
})
const hasCurve = computed(() => curve.value.length > 0)

/** 按点位聚合：同一 pointIndex 可能有多户号记录，必须先按点求和再画 */
const chartPoints = computed(() => {
  const map = new Map()
  ;(executions.value || []).forEach(e => {
    const key = e.pointIndex
    if (key == null) return
    if (!map.has(key)) {
      map.set(key, { pointIndex: Number(key), pointTime: e.pointTime, target: 0, exec: 0 })
    }
    const it = map.get(key)
    it.target += Number(e.targetDownMw) || 0
    it.exec += Number(e.execDownMw) || 0
    if (!it.pointTime && e.pointTime) it.pointTime = e.pointTime
  })
    return Array.from(map.values())
    .sort((a, b) => a.pointIndex - b.pointIndex)
    .map(it => ({
      ...it,
      label: it.pointTime ? String(it.pointTime).substring(0, 5) : pointTime(it.pointIndex)
    }))
})

/** curve 的点位标签，同样按 pointIndex 排序，pointTime 缺失时回退换算 */
const curvePoints = computed(() =>
  curve.value
    .slice()
    .sort((a, b) => Number(a.pointIndex) - Number(b.pointIndex))
    .map(it => ({
      ...it,
      label: it.pointTime ? String(it.pointTime).substring(0, 5) : pointTime(it.pointIndex)
    }))
)

const allocModeLabel = computed(() => ALLOC_MODES[plan.value.allocMode] || plan.value.allocMode || '—')

const timeRange = computed(() => {
  const s = plan.value.startTime || (plan.value.startPoint != null ? pointTime(plan.value.startPoint) : null)
  const e = plan.value.endTime || (plan.value.endPoint != null ? pointTime(plan.value.endPoint) : null)
  if (!s && !e) return '—'
  return (s || '—') + ' – ' + (e || '—')
})

const pointRange = computed(() => {
  const s = plan.value.startPoint
  const e = plan.value.endPoint
  if (s == null && e == null) return '—'
  return (s != null ? s : '—') + ' – ' + (e != null ? e : '—')
})

const meterText = computed(() => {
  const p = plan.value
  if (p.meterNames) return p.meterNames
  if (p.meterCount != null) return p.meterCount + ' 个户号'
  return '—'
})

const netClass = computed(() => amountClass(settlement.value.netAmount))
const monthNetClass = computed(() => amountClass(monthly.value?.monthNetAmount))

function strategyLabel(row) {
  return ALLOC_MODES[row.allocMode] || row.schemeName || row.planName || ('计划 #' + row.planId)
}

/** 空值保护：null / undefined / NaN 统一显示 — */
function fmtNum(v, digits = 2) {
  if (v == null || v === '' || Number.isNaN(Number(v))) return '—'
  return Number(v).toLocaleString('zh-CN', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits
  })
}

function text(v) {
  return v == null || v === '' ? '—' : v
}

function pointTime(idx) {
  if (idx == null || idx === '') return '—'
  const n = Number(idx)
  const h = Math.floor(n / 4)
  const m = (n % 4) * 15
  return String(h).padStart(2, '0') + ':' + String(m).padStart(2, '0')
}

function statusLabel(s) {
  return ({ DRAFT: '草稿', DONE: '已完成', DISPATCHED: '已下发' })[s] || s || '—'
}

/** 中国习惯：收益为正=红，为负=绿 */
function amountClass(v) {
  if (v == null || Number.isNaN(Number(v))) return ''
  return Number(v) >= 0 ? 'up' : 'down'
}

function resultTagLabel(t) {
  if (!t) return '—'
  return ({ SUCCESS: '成功', FAIL: '未达标', PARTIAL: '部分完成' })[t] || t
}

function resultTagType(t) {
  return ({ SUCCESS: 'success', FAIL: 'danger', PARTIAL: 'warning' })[t] || 'info'
}

function planOptionLabel(p) {
  const date = p.tradeDate ? String(p.tradeDate).substring(0, 10) : ''
  return (p.planNo || ('#' + p.planId)) + (date ? ' · ' + date : '') + (p.planName ? ' · ' + p.planName : '')
}

function onResize() {
  if (chart) chart.resize()
}

/** 数值取用：null/undefined 转成 null，让 ECharts 断线而不是画 0 */
function numOrNull(v) {
  if (v == null || v === '' || Number.isNaN(Number(v))) return null
  return Number(Number(v).toFixed(3))
}

function renderChart() {
  if (!chartRef.value) return
  if (!chart) {
    chart = echarts.init(chartRef.value)
    window.addEventListener('resize', onResize)
  }

  // 调控前/后曲线是赛题「效果对照」的核心证据：优先用后端聚合好的 curve 画四条线；
  // curve 缺失时降级为「目标下调 / 实际下调」两条线（由 executions 自行按点求和）。
  const full = hasCurve.value
  const points = full ? curvePoints.value : chartPoints.value
  const titleText = full
    ? '调控前后负荷与下调目标（按 15 分钟点）'
    : '调控目标 vs 实际执行（按 15 分钟点）'

  const legendData = full
    ? ['调控前负荷', '调控后负荷', '目标下调', '实际下调']
    : ['目标下调', '实际下调']

  // 量级差异：before/after 是"所有参与户号负荷求和"（典型 5~8 MW），
  // target/exec 是"下调量"（典型 1 MW 量级），共轴会把下调量压成贴底一条线，
  // 所以四线模式用双 Y 轴：左轴画负荷绝对值，右轴画下调量。
  const series = full
    ? [
        {
          name: '调控前负荷',
          type: 'line',
          yAxisIndex: 0,
          smooth: true,
          showSymbol: false,
          data: points.map(p => numOrNull(p.beforeMw)),
          lineStyle: { width: 2, color: '#8fb7e6' },
          itemStyle: { color: '#8fb7e6' }
        },
        {
          name: '调控后负荷',
          type: 'line',
          yAxisIndex: 0,
          smooth: true,
          showSymbol: false,
          data: points.map(p => numOrNull(p.afterMw)),
          lineStyle: { width: 2.5, color: '#3cb889' },
          itemStyle: { color: '#3cb889' },
          areaStyle: { color: 'rgba(60,184,137,0.12)' }
        },
        {
          name: '目标下调',
          type: 'line',
          yAxisIndex: 1,
          smooth: true,
          showSymbol: false,
          data: points.map(p => numOrNull(p.targetMw)),
          lineStyle: { width: 2, color: '#d4a84b', type: 'dashed' },
          itemStyle: { color: '#d4a84b' }
        },
        {
          name: '实际下调',
          type: 'line',
          yAxisIndex: 1,
          smooth: true,
          showSymbol: false,
          data: points.map(p => numOrNull(p.execMw)),
          lineStyle: { width: 2.5, color: '#5ec8f0' },
          itemStyle: { color: '#5ec8f0' }
        }
      ]
    : [
        {
          name: '目标下调',
          type: 'line',
          smooth: true,
          showSymbol: false,
          data: points.map(p => numOrNull(p.target)),
          lineStyle: { width: 2, color: '#d4a84b', type: 'dashed' },
          itemStyle: { color: '#d4a84b' }
        },
        {
          name: '实际下调',
          type: 'line',
          smooth: true,
          showSymbol: false,
          data: points.map(p => numOrNull(p.exec)),
          lineStyle: { width: 2.5, color: '#5ec8f0' },
          itemStyle: { color: '#5ec8f0' }
        }
      ]

  const axisBase = {
    type: 'value',
    nameTextStyle: { color: '#8fb7e6' },
    axisLabel: { color: '#8fb7e6' },
    splitLine: { lineStyle: { color: 'rgba(58,160,216,0.12)' } }
  }
  const yAxis = full
    ? [
        { ...axisBase, name: '聚合负荷 (MW)', position: 'left' },
        { ...axisBase, name: '下调量 (MW)', position: 'right', splitLine: { show: false } }
      ]
    : { ...axisBase, name: 'MW' }

  chart.setOption({
    backgroundColor: 'transparent',
    title: {
      text: titleText,
      left: 'center',
      top: 4,
      textStyle: { color: '#e8f6ff', fontSize: 14, fontWeight: 600 }
    },
    tooltip: {
      trigger: 'axis',
      valueFormatter: v => (v == null ? '—' : Number(v).toFixed(3) + ' MW')
    },
    legend: {
      data: legendData,
      top: 30,
      textStyle: { color: '#8fb7e6' }
    },
    grid: { left: 56, right: full ? 62 : 24, top: 68, bottom: 40 },
    xAxis: {
      type: 'category',
      data: points.map(p => p.label),
      axisLabel: { color: '#8fb7e6' },
      axisLine: { lineStyle: { color: 'rgba(58,160,216,0.35)' } }
    },
    yAxis,
    series
  }, true)
}

function loadPlanOptions() {
  return listPlan({ pageNum: 1, pageSize: 100 }).then(res => {
    planOptions.value = res.rows || []
    if (!selectedPlanId.value && planOptions.value.length) {
      selectedPlanId.value = planOptions.value[0].planId
    }
  })
}

function loadReport() {
  const id = planId.value || selectedPlanId.value
  if (id == null) return Promise.resolve()
  loading.value = true
  return getPlanReport(id)
    .then(res => {
      report.value = res.data || null
      comparisonRows.value = []
      return loadComparison()
    })
    .then(() => {
      nextTick(() => renderChart())
    })
    .catch(() => { report.value = null })
    .finally(() => { loading.value = false })
}

function loadComparison() {
  const id = report.value?.plan?.planId || planId.value
  if (id == null) return Promise.resolve()
  comparisonLoading.value = true
  return getPlanComparison(id)
    .then(res => { comparisonRows.value = res.data?.rows || [] })
    .catch(() => { comparisonRows.value = [] })
    .finally(() => { comparisonLoading.value = false })
}

function onPlanChange() {
  loadReport()
}

/** 需求维度兜底：按 demandId 查该需求生成的调控计划（列表已按 plan_id desc，取最新一条），
 *  若带了 tradeDate 则优先匹配同交易日的计划 */
function resolvePlanByDemand() {
  if (demandId.value == null) return Promise.resolve()
  return listPlan({ pageNum: 1, pageSize: 100, demandId: demandId.value })
    .then(res => {
      const rows = res.rows || []
      const d = tradeDate.value
      const hit = (d && rows.find(r => String(r.tradeDate || '').substring(0, 10) === d)) || rows[0]
      if (hit?.planId != null) {
        planId.value = Number(hit.planId)
        selectedPlanId.value = planId.value
      }
      planOptions.value = rows
    })
    .catch(() => {})
}

function goBack() {
  router.push('/control/plan')
}

// 成绩单页会被反复跳转（plan 列表 / 需求页结果卡），planId 变化时必须重新拉数据
watch(() => route.query.planId, val => {
  if (val == null || val === '') return
  const id = Number(val)
  if (Number.isNaN(id) || id === planId.value) return
  planId.value = id
  loadReport()
})

onMounted(async () => {
  if (planId.value == null) {
    await resolvePlanByDemand()
    if (planId.value == null) await loadPlanOptions()
  }
  loadReport()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  if (chart) { chart.dispose(); chart = null }
})
</script>

<style scoped>
.report-hero {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}
.hero-actions {
  flex: none;
}
.card-head {
  display: flex;
  align-items: center;
  gap: 10px;
  font-weight: 600;
  color: var(--vpp-text-strong);
}
.report-desc {
  margin-top: 4px;
}
.metric-row {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 12px;
  margin-bottom: 12px;
}
.metric {
  border: 1px solid rgba(58, 160, 216, 0.22);
  background: rgba(10, 28, 48, 0.45);
  border-radius: 6px;
  padding: 12px 14px;
}
.metric-label {
  font-size: 12px;
  color: var(--vpp-text-muted);
  margin-bottom: 6px;
}
.metric-value {
  font-size: 20px;
  font-weight: 600;
  color: var(--vpp-text-strong);
  font-variant-numeric: tabular-nums;
}
.metric-value.small {
  font-size: 16px;
}
.metric-value span {
  font-size: 12px;
  font-weight: 400;
  color: var(--vpp-text-muted);
  margin-left: 3px;
}
.metric-value.up { color: #f56c6c; }
.metric-value.down { color: #3cb889; }
.metric-value.accent { color: #3aa0d8; }
.metric-value.warn { color: #d4a84b; }
.metric-sub {
  margin-top: 6px;
  font-size: 12px;
  color: var(--vpp-text-muted);
  line-height: 1.45;
}
.form-tip {
  font-size: 12px;
  color: var(--vpp-text-muted);
  line-height: 1.5;
}
.comparison-card { margin-bottom: 14px; }
.comparison-tip { margin-top: 8px; }
.current-plan { color: #3aa0d8; font-weight: 600; }
@media (max-width: 1100px) {
  .metric-row { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>
