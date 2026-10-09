<template>
<!-- VPP-MODULE: forecast vs Shanxi 96-point simulated spot -->
  <div class="app-container vpp-page weather-page">
    <div class="page-hero">
      <div>
        <h3>预测对比</h3>
        <p>气象规则模型 96 点估测电价 vs 山西公开日统计模拟现货（实际最多到今天的 D-1；今天及以后只展示预测）</p>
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

    <div class="kpi-row" v-loading="loading">
      <div class="kpi"><div class="k">状态</div><div class="v src">{{ statusText }}</div></div>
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

    <el-card shadow="never" class="panel" v-loading="loading">
      <div ref="chartRef" class="chart-box"></div>
      <div v-if="!hasCurve" class="empty-hint">暂无曲线。请选择交易日后点击「拉取并对比」（今天及以后会自动出预测）。</div>
    </el-card>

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
      <template #header>
        <div class="panel-head"><span>分时明细（96 点）</span></div>
      </template>
      <el-table :data="tableRows" max-height="420" class="data-table">
        <el-table-column label="时点" prop="hour" width="80" align="center" />
        <el-table-column label="预测(CNY)" prop="forecast" align="center" />
        <el-table-column label="实际(CNY)" prop="actual" align="center" />
        <el-table-column label="调优误差" prop="err" align="center" />
        <el-table-column label="电价指数" prop="index" align="center" />
      </el-table>
    </el-card>
  </div>
</template>

<script setup name="WeatherPriceCompare">
import * as echarts from 'echarts'
import { getPriceCurve, refreshPriceDay, reviewPriceDay, chatPriceReview, archivePriceReview } from '@/api/vpp/priceCompare'
import { SHANXI_CITY_NAMES } from '@/api/vpp/weather'

const cityNames = SHANXI_CITY_NAMES
const SLOTS = 96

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

const statusText = computed(() => {
  if (forecastOnly.value) return '仅预测'
  const s = compare.value?.statusCode || compare.value?.status
  if (s === 'OK') return '完整'
  if (s === 'PARTIAL') return '部分'
  if (s === 'MISSING') return '缺失'
  return s || '-'
})

const renewText = computed(() => {
  const r = dayStat.value?.renewableShare
  if (r == null || Number.isNaN(Number(r))) return '-'
  return `${(Number(r) * 100).toFixed(0)}%`
})

const hasCurve = computed(() => forecast.value.length > 0 || actual.value.length > 0)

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

function ensureChart() {
  if (chartRef.value && !chart) chart = echarts.init(chartRef.value)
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
    chatMessages.value.push({ role: 'assistant', content: reply })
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
  .chat-input-row { grid-template-columns: 1fr; }
}
</style>
