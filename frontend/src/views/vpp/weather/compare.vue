<template>
<!-- VPP-MODULE: forecast vs Shanxi 96-point simulated spot -->
  <div class="app-container vpp-page weather-page">
    <div class="page-hero">
      <div>
        <h3>预测对比</h3>
        <p>TCN 残差模型优先，异常时回退气象规则；对比山西公开日统计模拟现货（实际最多到今天的 D-1）</p>
      </div>
    </div>

    <el-form :inline="true" class="query-card">
      <el-form-item label="交易日">
        <el-date-picker
          v-model="tradeDate"
          type="date"
          value-format="YYYY-MM-DD"
          placeholder="选择日期"
          @change="loadDay"
        />
      </el-form-item>
      <el-form-item label="城市">
        <el-select v-model="city" style="width: 120px" @change="onCityChange">
          <el-option v-for="c in cityNames" :key="c" :label="c" :value="c" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="loading" @click="loadDay">查询</el-button>
        <el-button type="success" :loading="refreshing" @click="doRefresh">拉取并对比</el-button>
        <el-button type="warning" :loading="reviewing" @click="doReview">AI 复盘</el-button>
      </el-form-item>
    </el-form>

    <!-- 决策卡：结论前置，不懂电力的人也能 30 秒内判断「该不该调、调哪个时段」 -->
    <el-card shadow="never" class="panel decision-card" v-loading="loading">
      <template #header>
        <div class="panel-head">
          <span>今日决策建议</span>
          <div class="head-right">
            <!-- P0 边界声明 + 报告固定用语：多源融合口径，文案不可改写 -->
            <div class="head-note">时序数据（96 点电价）+ 气象数据 + 文本知识的多源融合；价格形态依据山西电力交易公开日统计生成，非现场出清</div>
            <el-button type="primary" size="small" @click="goDispatch">去执行削峰</el-button>
          </div>
        </div>
      </template>

      <div class="decision-grid">
        <div class="decision-block">
          <div class="db-label">① 今日是否适合削峰</div>
          <div class="db-value" :class="'lv-' + peakDecision.level">{{ peakDecision.text }}</div>
          <div class="db-sub">
            峰谷比 {{ fmt(peakRatio, 2) }} · 最高 {{ fmt(dayStat.maxPrice, 0) }} / 均价 {{ fmt(dayStat.avgPrice, 0) }} 元/MWh
          </div>
          <div v-if="peakDecision.downgraded" class="db-warn">因预测误差较大，建议谨慎（结论已自动降一级）</div>
          <div v-else class="db-note2">按峰谷比判定：≥1.3 适合 / 1.15~1.3 可考虑 / &lt;1.15 暂不建议</div>
        </div>

        <div class="decision-block">
          <div class="db-label">② 建议窗口</div>
          <div class="db-value win">{{ peakWindow.label }}</div>
          <div class="db-sub">
            窗口均价 {{ fmt(peakWindow.avg, 0) }} · 峰值 {{ fmt(peakWindow.peak, 0) }} 元/MWh
            <template v-if="peakWindow.risePct != null">（较日均高 {{ peakWindow.risePct }}%）</template>
          </div>
          <div class="db-note2">依据：{{ windowSourceText }} 96 点曲线中电价最高的连续时段</div>
        </div>

        <div class="decision-block">
          <div class="db-label">③ 预测误差等级</div>
          <div class="db-value" :class="'lv-' + errLevel.level">{{ errLevel.text }}</div>
          <div class="db-sub">
            MAE {{ fmt(compare.mae, 2) }} <small>元/MWh</small> · MAPE
            <template v-if="errLevel.mape != null">{{ fmt(errLevel.mape, 2) }} <small>%</small></template>
            <template v-else>-</template>
          </div>
          <div class="db-note2">等级：{{ errLevel.text }} · {{ errLevel.desc }}</div>
        </div>
      </div>

      <div class="decision-summary">{{ decisionSummary }}</div>
      <div class="decision-note">
        口径声明：以上仅为电价信号，实际能否下调取决于户号当日可调能力申报。本页使用山西日统计模拟电价，不含本地户号负荷，执行前请与「可调能力申报」页核对。
      </div>
    </el-card>

    <div class="kpi-row evidence-row" v-loading="loading">
      <div class="kpi"><div class="k">预测模型</div><div class="v src" :title="predictionNote">{{ modelSourceText }}</div></div>
      <div class="kpi"><div class="k">MAE</div><div class="v">{{ fmt(compare.mae, 2) }} <small>元</small></div></div>
      <div class="kpi"><div class="k">MAPE</div><div class="v">{{ fmt(compare.mape, 2) }} <small>%</small></div></div>
      <div class="kpi"><div class="k">RMSE</div><div class="v">{{ fmt(compare.rmse, 2) }}</div></div>
      <div class="kpi"><div class="k">峰时调优误差</div><div class="v">{{ fmt(compare.peakHourErr, 2) }}</div></div>
      <div class="kpi"><div class="k">有效样本</div><div class="v">{{ compare.sampleHours ?? '-' }} <small>/ 96</small></div></div>
    </div>

    <div class="kpi-row stat-row" v-loading="loading">
      <div class="kpi"><div class="k">日均价</div><div class="v">{{ fmt(dayStat.avgPrice, 2) }}</div></div>
      <div class="kpi"><div class="k">最高电价</div><div class="v">{{ fmt(dayStat.maxPrice, 2) }}</div></div>
      <div class="kpi"><div class="k">最低电价</div><div class="v">{{ fmt(dayStat.minPrice, 2) }}</div></div>
      <div class="kpi"><div class="k">季节</div><div class="v src">{{ dayStat.season || '-' }}</div></div>
      <div class="kpi"><div class="k">新能源出力</div><div class="v">{{ renewText }}</div></div>
      <div class="kpi"><div class="k">口径</div><div class="v src">{{ zone }}</div></div>
    </div>

    <!-- 96 点曲线默认收起：首屏只给结论，曲线作为证据按需展开 -->
    <el-collapse v-model="curveOpen" class="curve-collapse" @change="onCurveToggle">
      <el-collapse-item :title="curveExpanded ? '收起 96 点电价曲线' : '展开 96 点电价曲线'" name="curve">
        <el-card shadow="never" class="panel" v-loading="loading">
          <div ref="chartRef" class="chart-box"></div>
          <div v-if="!hasCurve" class="empty-hint">暂无曲线。请选择交易日后点击「拉取并对比」（今天及以后会自动出预测）。</div>
        </el-card>
      </el-collapse-item>
    </el-collapse>

    <el-card shadow="never" class="panel" style="margin-top: 12px">
      <template #header>
        <div class="panel-head">
          <span>调优误差判断与 DeepSeek 讨论</span>
          <div class="panel-actions">
            <el-button
              link
              type="success"
              :loading="archiving"
              :disabled="!aiReview || archiving || forecastOnly"
              @click="confirmSaveKb"
            >误差调优入库</el-button>
            <el-button link type="primary" @click="clearChat" :disabled="!chatMessages.length">清空对话</el-button>
          </div>
        </div>
      </template>
      <div v-if="aiReview" class="ai-review review-seed">
        <div class="review-label">当日调优误差判断</div>
        {{ aiReview }}
      </div>
      <div v-else class="empty-hint" style="padding-bottom: 12px">点击「拉取并对比」或「AI 复盘」生成调优误差判断后，可在下方讨论原因对错。</div>

      <div ref="chatListRef" class="chat-list">
        <div
          v-for="(m, i) in chatMessages"
          :key="i"
          class="chat-bubble"
          :class="m.role"
        >
          <div class="chat-role">{{ m.role === 'user' ? '我' : 'DeepSeek' }}</div>
          <div class="chat-content">{{ m.content }}</div>
        </div>
      </div>

      <div class="chat-input-row">
        <el-input
          v-model="chatInput"
          type="textarea"
          :rows="2"
          maxlength="800"
          show-word-limit
          placeholder="例如：误差调优 / 晚高峰调优误差大是因为新能源被低估，对不对？"
          @keydown.enter.ctrl="sendChat"
        />
        <el-button type="primary" :loading="chatting" :disabled="!chatInput.trim()" @click="sendChat">
          发送
        </el-button>
      </div>
      <div class="chat-tip">Ctrl + Enter 发送 · 点「误差调优入库」直接写入知识库；对话中说「分析没问题」也可入库（无需 DeepSeek 配置）</div>
    </el-card>

    <el-card shadow="never" class="panel" style="margin-top: 12px" v-loading="loading">
      <!-- 完整 96 点默认折叠：首屏只留结论，明细作为证据按需展开 -->
      <el-collapse v-model="detailOpen" class="detail-collapse">
        <el-collapse-item :title="detailOpen.includes('d96') ? '收起完整 96 点明细' : '展开完整 96 点明细'" name="d96">
          <el-table :data="tableRows" max-height="420" class="data-table">
            <el-table-column label="时点" prop="hour" width="80" align="center" />
            <el-table-column label="预测(CNY)" prop="forecast" align="center" />
            <el-table-column label="实际(CNY)" prop="actual" align="center" />
            <el-table-column label="调优误差" prop="err" align="center" />
            <el-table-column label="电价指数" prop="index" align="center" />
          </el-table>
        </el-collapse-item>
      </el-collapse>
    </el-card>
  </div>
</template>

<script setup name="WeatherPriceCompare">
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import { getPriceCurve, refreshPriceDay, reviewPriceDay, chatPriceReview, archivePriceReview } from '@/api/vpp/priceCompare'
import { SHANXI_CITY_NAMES } from '@/api/vpp/weather'

const cityNames = SHANXI_CITY_NAMES
const SLOTS = 96

const router = useRouter()
/** 96 点明细折叠面板：默认空数组 = 全部收起 */
const detailOpen = ref([])
/** 96 点曲线折叠面板：默认收起（首屏只保留决策卡，收起时决策卡依旧可见） */
const curveOpen = ref([])
const curveExpanded = computed(() => curveOpen.value.includes('curve'))

/** 安全转数字：null / NaN / Infinity 一律返回 null，避免页面出现脏值 */
function toNum(v) {
  if (v == null || v === '') return null
  const n = Number(v)
  return Number.isFinite(n) ? n : null
}

/** offset=0 今天；-1 为今天的 D-1（实际电价默认日） */
function dayStr(offset = 0) {
  const d = new Date()
  d.setDate(d.getDate() + offset)
  const p = n => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`
}

function slotLabel(slot) {
  const h = Math.floor(slot / 4)
  const m = (slot % 4) * 15
  return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`
}

/** 今天及以后：尚无实际，仅预测 */
function isForecastOnlyDate(d) {
  if (!d) return false
  return String(d).substring(0, 10) > dayStr(-1)
}

const tradeDate = ref(dayStr(-1))
const city = ref('太原')
const loading = ref(false)
const refreshing = ref(false)
const reviewing = ref(false)
const forecast = ref([])
const actual = ref([])
const forecastOnly = ref(false)
const compare = ref({})
const dayStat = ref({})
const zone = ref('SX-SPOT')
const marketLabel = ref('山西现货 96 点')
const disclaimer = ref('')
const forecastSource = ref('WEATHER_RULE_FALLBACK')
const dataLabel = ref('SIM')
const predictionNote = ref('')
const aiReview = ref('')
const chatMessages = ref([])
const chatInput = ref('')
const chatting = ref(false)
const archiving = ref(false)
const chatListRef = ref(null)
const chartRef = ref(null)
let chart
let chatKey = ''

function chatSessionKey() {
  return `${tradeDate.value}|${city.value}`
}

const modelSourceText = computed(() => {
  if (String(forecastSource.value || '').startsWith('TCN')) return `TCN 残差模型（${dataLabel.value || 'SIM'}）`
  return '气象规则回退'
})

const renewText = computed(() => {
  const r = dayStat.value?.renewableShare
  if (r == null || Number.isNaN(Number(r))) return '-'
  return `${(Number(r) * 100).toFixed(0)}%`
})

const hasCurve = computed(() => forecast.value.length > 0 || actual.value.length > 0)

/** 峰谷比 = 最高电价 / 日均价，是「值不值得削峰」的判据 */
const peakRatio = computed(() => {
  const max = toNum(dayStat.value?.maxPrice)
  const avg = toNum(dayStat.value?.avgPrice)
  if (max == null || avg == null || max <= 0 || avg <= 0) return null
  return max / avg
})

/** 预测误差等级：按 MAPE(%) 分档，优 <5 / 良 5~15 / 差 >15 */
const errLevel = computed(() => {
  const m = toNum(compare.value?.mape)
  if (m == null) return { text: '数据不足', level: 'na', mape: null, desc: '缺少 MAPE，暂无法评估可靠性' }
  if (m < 5) return { text: '优', level: 'good', mape: m, desc: '预测可信度高，可直接参考' }
  if (m <= 15) return { text: '良', level: 'mid', mape: m, desc: '预测基本可用，执行时留一定余量' }
  return { text: '差', level: 'bad', mape: m, desc: '预测偏差较大，结论仅供参考' }
})

/** 削峰结论：峰谷比定级，误差等级为「差」时强制降一级 */
const peakDecision = computed(() => {
  const r = peakRatio.value
  let level = 'na'
  if (r != null) level = r >= 1.3 ? 'yes' : (r >= 1.15 ? 'maybe' : 'no')
  let downgraded = false
  if (errLevel.value.level === 'bad' && (level === 'yes' || level === 'maybe')) {
    level = level === 'yes' ? 'maybe' : 'no'
    downgraded = true
  }
  const textMap = { yes: '适合削峰', maybe: '可考虑', no: '暂不建议', na: '数据不足' }
  return { level, text: textMap[level], downgraded }
})

/** 建议窗口：取 96 点中电价 >= 峰值*0.9 的最长连续区间；过长则收敛为峰值前后各 1.5h */
const peakWindow = computed(() => {
  const empty = { label: '-', start: null, end: null, avg: null, peak: null, risePct: null }
  const src = (actual.value && actual.value.length ? actual.value : (forecast.value || []))
  const bySlot = new Map()
  let peak = null
  let peakSlot = 0
  for (const r of src) {
    const slot = Number(r?.slot ?? r?.hour)
    const p = toNum(r?.priceCny)
    if (!Number.isInteger(slot) || slot < 0 || slot >= SLOTS || p == null) continue
    bySlot.set(slot, p)
    if (peak == null || p > peak) { peak = p; peakSlot = slot }
  }
  if (!bySlot.size || peak == null) return empty

  const thr = peak * 0.9
  const slots = [...bySlot.keys()].sort((a, b) => a - b)
  let bestStart = peakSlot
  let bestEnd = peakSlot
  let curStart = null
  let curEnd = null
  const closeRun = () => {
    if (curStart == null) return
    if (curEnd - curStart > bestEnd - bestStart) { bestStart = curStart; bestEnd = curEnd }
    curStart = null
    curEnd = null
  }
  for (const s of slots) {
    const v = bySlot.get(s)
    if (v != null && v >= thr) {
      if (curStart == null) { curStart = s; curEnd = s }
      else if (s === curEnd + 1) { curEnd = s }
      else { closeRun(); curStart = s; curEnd = s }
    } else {
      closeRun()
    }
  }
  closeRun()

  let start = bestStart
  let end = bestEnd
  const MAX_SLOTS = 24 // 6 小时
  if (end - start + 1 > MAX_SLOTS) {
    start = Math.max(0, peakSlot - 6)
    end = Math.min(SLOTS - 1, peakSlot + 6)
  }

  const inWin = []
  for (let s = start; s <= end; s++) {
    if (bySlot.has(s)) inWin.push(bySlot.get(s))
  }
  const avg = inWin.length ? inWin.reduce((a, b) => a + b, 0) / inWin.length : null
  const avgDay = toNum(dayStat.value?.avgPrice)
  const risePct = (avg != null && avgDay != null && avgDay > 0) ? Math.round((avg / avgDay - 1) * 100) : null

  return {
    label: `${slotLabel(start)} - ${slotLabel(end + 1)}`,
    start, end, avg, peak, risePct
  }
})

const windowSourceText = computed(() => (actual.value && actual.value.length ? '实际电价' : '预测电价'))

/** 一句人话总结：把三块结论拼成可直接执行的判断 */
const decisionSummary = computed(() => {
  const w = peakWindow.value
  const lv = errLevel.value
  const d = peakDecision.value
  if (d.level === 'na' || w.start == null) {
    return '当日数据不足，暂无法给出削峰建议。请先选择交易日后点击「拉取并对比」。'
  }
  const lvText = lv.level === 'na' ? '未知' : lv.text
  if (d.level === 'no') {
    return `今日峰谷价差较小（峰谷比 ${fmt(peakRatio.value, 2)}），不建议专门削峰；预测误差等级 ${lvText}。`
  }
  const high = w.risePct != null ? `较日均高 ${w.risePct}%` : '为当日高电价时段'
  const mood = d.downgraded ? '（因预测误差较大，结论已自动降一级，请谨慎）' : ''
  return `今日 ${w.label} 电价最高（${high}），建议在该窗口削峰${mood}；预测误差等级 ${lvText}。`
})

/** 带着交易日与建议窗口跳到一键执行页
 *  window 是展示文案（形如 18:00 - 21:00，右端为开区间末端，真实点区间是 startPoint~endPoint）
 *  startPoint / endPoint 是 0~95 的点索引，需求页要预填直接取这两个数，别去反解析文案
 */
function goDispatch() {
  const w = peakWindow.value
  const hasWin = w.start != null && w.end != null
  router.push({
    path: '/control/demand',
    query: {
      from: 'price-compare',
      tradeDate: tradeDate.value || '',
      window: hasWin ? w.label : '',
      startPoint: hasWin ? String(w.start) : '',
      endPoint: hasWin ? String(w.end) : ''
    }
  }).catch(() => {})
}

const tableRows = computed(() => {
  const fMap = Object.fromEntries(forecast.value.map(r => [Number(r.hour ?? r.slot), r]))
  const aMap = forecastOnly.value
    ? {}
    : Object.fromEntries(actual.value.map(r => [Number(r.hour ?? r.slot), r]))
  const rows = []
  for (let h = 0; h < SLOTS; h++) {
    const f = fMap[h]
    const a = aMap[h]
    const fv = f?.priceCny
    const av = forecastOnly.value ? null : a?.priceCny
    let err = '-'
    if (fv != null && av != null) err = (Number(fv) - Number(av)).toFixed(2)
    rows.push({
      hour: slotLabel(h),
      forecast: fv != null ? Number(fv).toFixed(2) : '-',
      actual: av != null ? Number(av).toFixed(2) : '-',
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

/**
 * 曲线图只在折叠面板展开后才初始化：
 * 收起时容器高度为 0，此时 echarts.init 会拿到 0×0 画布，展开后也不会自动补尺寸
 */
function ensureChart() {
  if (!curveExpanded.value) return
  if (chartRef.value && !chart) chart = echarts.init(chartRef.value)
}

/** 展开曲线时补一次初始化 + 重绘 + 尺寸自适应（折叠动画约 300ms，结束后再量一次） */
function onCurveToggle() {
  if (!curveExpanded.value) return
  nextTick(() => {
    ensureChart()
    renderChart()
    // 动画结束前后各 resize 一次，确保拿到最终宽高
    setTimeout(() => { chart && chart.resize() }, 320)
  })
}

function renderChart() {
  if (!chart) return
  const labels = Array.from({ length: SLOTS }, (_, i) => slotLabel(i))
  const fMap = Object.fromEntries(forecast.value.map(r => [Number(r.hour ?? r.slot), Number(r.priceCny)]))
  const aMap = Object.fromEntries(actual.value.map(r => [Number(r.hour ?? r.slot), Number(r.priceCny)]))
  const fData = labels.map((_, i) => (fMap[i] != null && !Number.isNaN(fMap[i]) ? fMap[i] : null))
  const aData = forecastOnly.value
    ? labels.map(() => null)
    : labels.map((_, i) => (aMap[i] != null && !Number.isNaN(aMap[i]) ? aMap[i] : null))
  const legend = forecastOnly.value ? ['预测'] : ['预测', '实际']
  const series = [
    { name: '预测', type: 'line', data: fData, smooth: true, showSymbol: false, connectNulls: false, itemStyle: { color: '#5ec8f0' } }
  ]
  if (!forecastOnly.value) {
    series.push({ name: '实际', type: 'line', data: aData, smooth: true, showSymbol: false, connectNulls: false, itemStyle: { color: '#d4a84b' } })
  }
  chart.setOption({
    backgroundColor: 'transparent',
    tooltip: { trigger: 'axis' },
    legend: { data: legend, textStyle: { color: '#8fb7e6' } },
    grid: { left: 52, right: 24, top: 40, bottom: 36 },
    dataZoom: [
      { type: 'inside', start: 0, end: 100 },
      { type: 'slider', start: 0, end: 100, height: 18, bottom: 4 }
    ],
    xAxis: {
      type: 'category',
      data: labels,
      axisLabel: {
        color: '#8fb7e6',
        fontSize: 10,
        interval: 3
      },
      axisLine: { lineStyle: { color: 'rgba(58,160,216,.35)' } }
    },
    yAxis: {
      type: 'value',
      name: '元/MWh',
      nameTextStyle: { color: '#8fb7e6' },
      axisLabel: { color: '#8fb7e6' },
      splitLine: { lineStyle: { color: 'rgba(58,160,216,.12)' } }
    },
    series
  }, true)
}

function applyPayload(d) {
  const only = d.forecastOnly === true || isForecastOnlyDate(d.tradeDate || tradeDate.value)
  forecastOnly.value = only
  forecast.value = d.forecast || []
  actual.value = only ? [] : (d.actual || [])
  const c = d.compare || {}
  compare.value = only
    ? { statusCode: 'FORECAST_ONLY', mae: null, mape: null, rmse: null, peakHourErr: null, sampleHours: 0 }
    : {
      statusCode: c.statusCode || d.status || c.status,
      mae: c.mae != null ? c.mae : d.mae,
      mape: c.mape != null ? c.mape : d.mape,
      rmse: c.rmse != null ? c.rmse : d.rmse,
      peakHourErr: c.peakHourErr != null ? c.peakHourErr : d.peakHourErr,
      sampleHours: c.sampleHours != null ? c.sampleHours : d.sampleHours
    }
  dayStat.value = d.dayStat || {}
  zone.value = d.zone || 'SX-SPOT'
  marketLabel.value = d.marketLabel || (only ? '仅预测' : '山西现货 96 点')
  disclaimer.value = d.disclaimer || ''
  forecastSource.value = d.forecastSource || d.compare?.forecastSource || forecastSource.value
  dataLabel.value = d.dataLabel || 'SIM'
  predictionNote.value = d.predictionNote || ''
  aiReview.value = stripMd(d.aiReview || c.aiReview || '')
  if (d.city) city.value = d.city
  const key = chatSessionKey()
  if (key !== chatKey) {
    chatKey = key
    chatMessages.value = []
  }
}

function stripMd(text) {
  if (!text) return ''
  return String(text)
    .replace(/\*\*/g, '')
    .replace(/__/g, '')
    .replace(/^#{1,6}\s*/gm, '')
    .replace(/(?<!\*)\*([^*\n]+)\*(?!\*)/g, '$1')
    .trim()
}

function onCityChange() {
  chatMessages.value = []
  chatKey = chatSessionKey()
  loadDay()
}

function clearChat() {
  chatMessages.value = []
}

/** 一键确认：误差调优 → 直接写入电价知识库（不依赖 DeepSeek 对话） */
async function confirmSaveKb() {
  if (!aiReview.value || archiving.value || forecastOnly.value) return
  archiving.value = true
  try {
    const res = await archivePriceReview({
      tradeDate: tradeDate.value,
      city: city.value
    })
    const data = res.data || {}
    if (data.kbSaved) {
      ElMessage.success(data.kbAlreadyExists
        ? `该日复盘已在知识库：${data.kbTitle || ''}`
        : `已写入调控与电价知识库：${data.kbTitle || ''}`)
    } else if (data.kbError) {
      ElMessage.warning(data.kbError)
    } else {
      ElMessage.warning(res.msg || '入库未完成，请确认已生成调优误差判断')
    }
  } catch (e) {
    ElMessage.error(typeof e === 'string' ? e : (e?.message || '入库失败'))
  } finally {
    archiving.value = false
  }
}

async function scrollChat() {
  await nextTick()
  const el = chatListRef.value
  if (el) el.scrollTop = el.scrollHeight
}

async function sendChat() {
  const text = chatInput.value.trim()
  if (!text || chatting.value) return
  chatMessages.value.push({ role: 'user', content: text })
  chatInput.value = ''
  await scrollChat()
  chatting.value = true
  try {
    const history = chatMessages.value.slice(0, -1).map(m => ({ role: m.role, content: m.content }))
    const res = await chatPriceReview({
      tradeDate: tradeDate.value,
      city: city.value,
      message: text,
      history
    })
    const data = res.data || {}
    const reply = stripMd(data.reply || data.message || '（无回复）')
    chatMessages.value.push({ role: 'assistant', content: reply || '（无回复）' })
    if (data.kbSaved) {
      ElMessage.success(data.kbTitle
        ? `已写入调控与电价知识库：${data.kbTitle}`
        : '已写入调控与电价知识库')
    } else if (data.kbError) {
      ElMessage.warning(data.kbError)
    }
    await scrollChat()
  } catch (e) {
    chatMessages.value.pop()
    chatInput.value = text
    ElMessage.error(e?.message || '对话失败')
  } finally {
    chatting.value = false
  }
}

async function loadDay() {
  loading.value = true
  try {
    const res = await getPriceCurve({ tradeDate: tradeDate.value, city: city.value })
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
    const res = await refreshPriceDay({ tradeDate: tradeDate.value, city: city.value })
    applyPayload(res.data || {})
    if (res.data?.actualError) {
      ElMessage.warning('实际电价生成失败：' + res.data.actualError)
    }
    if (res.data?.forecastError) {
      ElMessage.warning('预测拉取失败：' + res.data.forecastError)
    }
    if (!res.data?.actualError && !res.data?.forecastError) {
      const fc = (res.data?.forecast || []).length
      const ac = (res.data?.actual || []).length
      const only = res.data?.forecastOnly === true || forecastOnly.value
      if (fc > 0 && fc < SLOTS) {
        ElMessage.warning(`预测仅 ${fc}/96 点，请再点一次「拉取并对比」刷新曲线`)
      } else if (only) {
        ElMessage.success(`已更新预测（${fc} 点）；今天及以后无实际，仅展示预测`)
      } else if (res.data?.aiSkipped) {
        ElMessage.warning('对比已更新；DeepSeek 未配置，调优误差判断为占位说明')
      } else if (res.data?.aiReview) {
        ElMessage.success(`已更新对比（预测${fc}/实际${ac}点）并生成调优误差判断`)
      } else {
        ElMessage.success('已更新预测与山西 96 点对比')
      }
    }
    await nextTick()
    ensureChart()
    renderChart()
  } finally {
    refreshing.value = false
  }
}

async function doReview() {
  reviewing.value = true
  try {
    const res = await reviewPriceDay({ tradeDate: tradeDate.value, city: city.value })
    applyPayload(res.data || {})
    if (res.data?.aiReview) {
      aiReview.value = stripMd(res.data.aiReview)
    }
    if (res.data?.aiSkipped) {
      ElMessage.warning('DeepSeek 未配置，已写入占位调优误差判断')
    } else {
      ElMessage.success('调优误差判断已更新')
    }
    await nextTick()
    ensureChart()
    renderChart()
  } catch (e) {
    ElMessage.error(e?.message || 'AI 复盘失败')
  } finally {
    reviewing.value = false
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
.stat-row { margin-top: -4px; }
.evidence-row { margin-top: 12px; }

/* ---- 决策卡：结论前置 ---- */
.decision-card {
  margin-bottom: 14px;
  border: 1px solid rgba(94, 200, 240, 0.45);
  background:
    linear-gradient(135deg, rgba(58, 160, 216, 0.16), rgba(10, 28, 48, 0.55));
  box-shadow: 0 0 0 1px rgba(94, 200, 240, 0.08) inset;
}
.decision-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}
.decision-block {
  padding: 14px 16px;
  border-radius: 8px;
  border: 1px solid rgba(58, 160, 216, 0.24);
  background: rgba(8, 22, 40, 0.5);
}
.db-label { font-size: 12px; color: #8fb7e6; margin-bottom: 8px; }
.db-value { font-size: 24px; font-weight: 700; color: #e8f6ff; line-height: 1.2; }
.db-value.win { color: #5ec8f0; letter-spacing: 1px; }
.db-sub { margin-top: 8px; font-size: 12px; color: #d7ebff; }
.db-sub small { color: #8fb7e6; font-weight: 400; }
.db-note2 { margin-top: 6px; font-size: 11px; color: #8fb7e6; line-height: 1.5; }
.db-warn { margin-top: 6px; font-size: 11px; color: #d4a84b; line-height: 1.5; }
.db-value.lv-good { color: #3ecf8e; }
.db-value.lv-mid { color: #5ec8f0; }
.db-value.lv-bad { color: #f2726f; }
.db-value.lv-na { color: #8fb7e6; font-size: 20px; }
.db-value.lv-yes { color: #3ecf8e; }
.db-value.lv-maybe { color: #d4a84b; }
.db-value.lv-no { color: #8fb7e6; font-size: 20px; }
.decision-summary {
  margin-top: 14px;
  padding: 12px 14px;
  border-radius: 8px;
  border-left: 3px solid #5ec8f0;
  background: rgba(58, 160, 216, 0.12);
  color: #e8f6ff;
  font-size: 14px;
  line-height: 1.7;
}
.decision-note {
  margin-top: 10px;
  font-size: 11px;
  color: #8fb7e6;
  line-height: 1.6;
}
.detail-collapse { border-top: none; }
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
.panel-actions { display: flex; gap: 8px; align-items: center; }
/* 决策卡右上角：按钮 + 口径声明小字 */
.head-right {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 6px;
  flex-shrink: 0;
}
.head-note {
  max-width: 620px;
  text-align: right;
  font-size: 11px;
  font-weight: 400;
  line-height: 1.5;
  color: #8fb7e6;
}
.curve-collapse { margin-bottom: 12px; border-top: none; }
.chart-box { width: 100%; height: 380px; }
.empty-hint {
  text-align: center;
  color: #8fb7e6;
  font-size: 13px;
  padding: 8px 0 4px;
}
.ai-review {
  white-space: pre-wrap;
  line-height: 1.7;
  color: #d7ebff;
  font-size: 14px;
}
.review-seed {
  padding: 10px 12px;
  margin-bottom: 12px;
  border-radius: 8px;
  border: 1px solid rgba(58, 160, 216, 0.2);
  background: rgba(8, 22, 40, 0.45);
  max-height: 180px;
  overflow: auto;
}
.review-label {
  font-size: 12px;
  color: #8fb7e6;
  margin-bottom: 6px;
}
.chat-list {
  max-height: 320px;
  overflow: auto;
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-bottom: 12px;
  min-height: 80px;
}
.chat-bubble {
  max-width: 92%;
  padding: 10px 12px;
  border-radius: 10px;
  border: 1px solid rgba(58, 160, 216, 0.18);
}
.chat-bubble.user {
  align-self: flex-end;
  background: rgba(58, 160, 216, 0.18);
}
.chat-bubble.assistant {
  align-self: flex-start;
  background: rgba(10, 28, 48, 0.55);
}
.chat-role {
  font-size: 11px;
  color: #8fb7e6;
  margin-bottom: 4px;
}
.chat-content {
  white-space: pre-wrap;
  line-height: 1.65;
  color: #e8f6ff;
  font-size: 13px;
}
.chat-input-row {
  display: grid;
  grid-template-columns: 1fr auto;
  gap: 10px;
  align-items: end;
}
.chat-tip {
  margin-top: 8px;
  font-size: 12px;
  color: #8fb7e6;
}
@media (max-width: 1100px) {
  .kpi-row { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .decision-grid { grid-template-columns: minmax(0, 1fr); }
  .chat-input-row { grid-template-columns: 1fr; }
  .head-right { align-items: flex-start; }
  .head-note { text-align: left; max-width: 100%; }
}
</style>
