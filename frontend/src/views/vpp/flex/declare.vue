<template>
<!-- VPP-MODULE: flex declare — 按 15 分钟点申报最大/最小功率 -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>可调能力申报</h3>
        <p>{{ flexTerms.pageDesc }}</p>
      </div>
    </div>

    <el-form :inline="true" class="query-card">
      <el-form-item label="户号">
        <el-select v-model="form.meterId" filterable clearable placeholder="选择户号" style="width: 220px">
          <el-option v-for="m in meterOptions" :key="m.meterId" :label="meterLabel(m)" :value="m.meterId" />
        </el-select>
      </el-form-item>
      <el-form-item label="交易日">
        <el-date-picker v-model="form.tradeDate" type="date" value-format="YYYY-MM-DD" placeholder="选择日期" />
      </el-form-item>
      <el-form-item>
        <el-upload
          ref="uploadRef"
          class="import-upload"
          :action="importUrl"
          :headers="uploadHeaders"
          :show-file-list="false"
          :before-upload="beforeImport"
          :on-success="onImportSuccess"
          :on-error="onImportError"
          accept=".xlsx,.xls"
        >
          <el-button type="info" plain icon="Upload" :disabled="!canEdit">导入 96 点</el-button>
        </el-upload>
        <el-button :disabled="!canEdit" @click="downloadTemplate">下载模板</el-button>
        <el-button type="primary" :loading="saving" :disabled="!canEdit" @click="handleSaveDraft">保存草稿</el-button>
        <el-button type="success" :loading="submitting" :disabled="!canEdit || !declarationId" @click="handleSubmit">提交申报</el-button>
        <el-button @click="reloadDetail">刷新</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="12" style="margin-bottom: 12px">
      <el-col :span="10">
        <el-tag v-if="declarationId">申报单号：{{ declarationId }}</el-tag>
        <el-tag v-if="status" :type="status === 'SUBMITTED' ? 'success' : 'info'" style="margin-left: 8px">{{ statusLabel(status) }}</el-tag>
      </el-col>
      <el-col :span="14" class="meta-right">
        户号额定 {{ ratedCap ?? '-' }} MW
        · 本申报峰值 {{ flexTerms.max }} {{ editPeak.max }} / {{ flexTerms.min }} {{ editPeak.min }} MW
      </el-col>
    </el-row>

    <el-card shadow="never" v-loading="loading">
      <div ref="chartRef" class="flex-chart"></div>

      <div class="alloc-panel" v-if="canEdit">
        <div class="alloc-title">{{ flexTerms.allocTitle }}</div>
        <el-form :inline="true" class="alloc-form">
          <el-form-item label="开始时刻">
            <el-select v-model="alloc.start" filterable style="width: 120px">
              <el-option v-for="p in pointOptions" :key="'s'+p.i" :label="p.label" :value="p.i" />
            </el-select>
          </el-form-item>
          <el-form-item label="结束时刻">
            <el-select v-model="alloc.end" filterable style="width: 120px">
              <el-option v-for="p in pointOptions" :key="'e'+p.i" :label="p.label" :value="p.i" />
            </el-select>
          </el-form-item>
          <el-form-item :label="flexTerms.max + ' MW'">
            <el-input-number
              v-model="alloc.maxMw"
              :min="0"
              :max="powerCap"
              :step="0.01"
              :precision="3"
              controls-position="right"
              @change="onAllocMaxChange"
            />
          </el-form-item>
          <el-form-item :label="flexTerms.min + ' MW'">
            <el-input-number
              v-model="alloc.minMw"
              :min="0"
              :max="powerCap"
              :step="0.01"
              :precision="3"
              controls-position="right"
              @change="onAllocMinChange"
            />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="applyRangeAlloc">分配到所选时段</el-button>
            <el-button @click="clearRangeAlloc">时段清零</el-button>
          </el-form-item>
        </el-form>
        <div class="alloc-hint">当前时段：{{ pointToLabel(alloc.start) }} ~ {{ pointToLabel(alloc.end) }}（共 {{ rangeCount }} 个 15 分钟点）；{{ flexTerms.hintCmp }}。</div>
      </div>

      <el-table :data="previewRows" class="data-table" size="small" max-height="280" border>
        <el-table-column label="点号" prop="pointIndex" width="70" align="center" />
        <el-table-column label="时刻" width="90" align="center">
          <template #default="scope">{{ pointToLabel(scope.row.pointIndex) }}</template>
        </el-table-column>
        <el-table-column :label="flexTerms.max + ' MW'" prop="maxMw" align="center">
          <template #default="scope">{{ fmt(scope.row.maxMw) }}</template>
        </el-table-column>
        <el-table-column :label="flexTerms.min + ' MW'" prop="minMw" align="center">
          <template #default="scope">{{ fmt(scope.row.minMw) }}</template>
        </el-table-column>
      </el-table>
      <div class="table-note">表内只读预览（首尾各 8 点）。完整曲线见上方图表；修改请用「按时段分配」。导入模板列名固定为「最大功率MW / 最小功率MW」。</div>
    </el-card>
  </div>
</template>

<script setup name="VppFlexDeclare">
import { listFlex, getFlex, saveFlex, submitFlex } from '@/api/vpp/flex'
import { listMeter } from '@/api/vpp/meter'
import { getToken } from '@/utils/auth'
import { flexBoundTerms } from '@/utils/vppFlexTerms'
import * as echarts from 'echarts'

const { proxy } = getCurrentInstance()
const meterOptions = ref([])
const loading = ref(false)
const saving = ref(false)
const submitting = ref(false)
const declarationId = ref(undefined)
const status = ref('')
const ratedCap = ref(null)
const items = ref([])
const chartRef = ref(null)
const uploadRef = ref(null)
const alloc = reactive({ start: 72, end: 83, maxMw: 0.5, minMw: 0.2 })

const importUrl = import.meta.env.VITE_APP_BASE_API + '/vpp/flex/parsePoints'
const uploadHeaders = { Authorization: 'Bearer ' + getToken() }

let chart = null

function todayStr() {
  const d = new Date()
  const p = n => String(n).padStart(2, '0')
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate())
}

function pointToLabel(i) {
  const n = Number(i) || 0
  const h = Math.floor(n / 4)
  const m = (n % 4) * 15
  return String(h).padStart(2, '0') + ':' + String(m).padStart(2, '0')
}

const pointOptions = Array.from({ length: 96 }, (_, i) => ({ i, label: pointToLabel(i) }))

const form = reactive({ meterId: undefined, tradeDate: todayStr() })

const isPastTradeDate = computed(() => {
  const d = form.tradeDate
  if (!d) return false
  return String(d).substring(0, 10) < todayStr()
})

const canEdit = computed(() => status.value !== 'SUBMITTED' && !isPastTradeDate.value)

const flexTerms = computed(() => flexBoundTerms(currentMeter()?.resourceType))

const editPeak = computed(() => {
  let max = 0
  let min = 0
  ;(items.value || []).forEach(p => {
    const a = Number(p.maxMw) || 0
    const b = Number(p.minMw) || 0
    if (a > max) max = a
    if (b > min) min = b
  })
  return { max: max.toFixed(3), min: min.toFixed(3) }
})

const rangeCount = computed(() => {
  const a = Math.min(alloc.start, alloc.end)
  const b = Math.max(alloc.start, alloc.end)
  return b - a + 1
})

const powerCap = computed(() => {
  const n = Number(ratedCap.value)
  return Number.isFinite(n) && n > 0 ? n : undefined
})

const previewRows = computed(() => {
  const arr = items.value || []
  if (arr.length <= 16) return arr
  return [...arr.slice(0, 8), ...arr.slice(-8)]
})

function fmt(n) {
  if (n == null || Number.isNaN(Number(n))) return '-'
  return Number(n).toFixed(3)
}

function meterLabel(m) {
  return (m.meterName || m.meterNo) + (m.meterNo ? ' (' + m.meterNo + ')' : '')
}

function statusLabel(s) {
  if (s === 'DRAFT') return '草稿'
  if (s === 'SUBMITTED') return '已提交'
  return s || '未保存'
}

function currentMeter() {
  return (meterOptions.value || []).find(m => m.meterId === form.meterId)
}

function meterRated(m) {
  if (!m) return null
  const r = Number(m.ratedMw)
  if (Number.isFinite(r) && r > 0) return r
  const a = Number(m.aggregateMw)
  if (Number.isFinite(a) && a > 0) return a
  return null
}

function blankItems() {
  const list = []
  for (let i = 0; i < 96; i++) list.push({ pointIndex: i, maxMw: 0, minMw: 0 })
  return list
}

function ensureItems() {
  if (!items.value || items.value.length !== 96) items.value = blankItems()
}

function clampMax(v) {
  let n = Number(v)
  if (Number.isNaN(n) || n < 0) n = 0
  const cap = Number(ratedCap.value)
  if (cap > 0 && n > cap) n = cap
  return Math.round(n * 1000) / 1000
}

function clampMin(v, maxRef) {
  let n = Number(v)
  if (Number.isNaN(n) || n < 0) n = 0
  const max = maxRef != null ? Number(maxRef) : clampMax(alloc.maxMw)
  if (n > max) n = max
  return Math.round(n * 1000) / 1000
}

function onAllocMaxChange(v) {
  alloc.maxMw = clampMax(v)
  if (Number(alloc.minMw) > alloc.maxMw) alloc.minMw = alloc.maxMw
}

function onAllocMinChange(v) {
  alloc.minMw = clampMin(v, alloc.maxMw)
}

watch(ratedCap, () => {
  alloc.maxMw = clampMax(alloc.maxMw)
  alloc.minMw = clampMin(alloc.minMw, alloc.maxMw)
})

function loadMeters() {
  return listMeter({ pageNum: 1, pageSize: 200 }).then(res => {
    meterOptions.value = res.rows || []
    if (!form.meterId && meterOptions.value.length) {
      form.meterId = meterOptions.value[0].meterId
    }
  })
}

function seriesData() {
  const maxArr = []
  const minArr = []
  for (let i = 0; i < 96; i++) {
    const p = items.value[i] || {}
    maxArr.push(p.maxMw != null ? Number(p.maxMw) : 0)
    minArr.push(p.minMw != null ? Number(p.minMw) : 0)
  }
  return { maxArr, minArr }
}

function onResize() {
  if (chart) chart.resize()
}

function ensureChart() {
  if (!chart && chartRef.value) {
    chart = echarts.init(chartRef.value, null, { renderer: 'canvas' })
    window.addEventListener('resize', onResize)
  }
  return chart
}

function renderChart() {
  const c = ensureChart()
  if (!c) return
  ensureItems()
  const labels = []
  for (let i = 0; i < 96; i++) labels.push(pointToLabel(i))
  const { maxArr, minArr } = seriesData()
  const terms = flexTerms.value
  c.setOption({
    animation: false,
    backgroundColor: 'transparent',
    tooltip: { trigger: 'axis' },
    legend: { data: [terms.max, terms.min], textStyle: { color: '#8fb7e6' } },
    grid: { left: 48, right: 24, top: 44, bottom: 36 },
    xAxis: {
      type: 'category',
      data: labels,
      axisLabel: { color: '#8fb7e6', interval: 7 },
      axisLine: { lineStyle: { color: 'rgba(58,160,216,0.35)' } }
    },
    yAxis: {
      type: 'value',
      name: 'MW',
      min: 0,
      nameTextStyle: { color: '#8fb7e6' },
      axisLabel: { color: '#8fb7e6' },
      splitLine: { lineStyle: { color: 'rgba(58,160,216,0.12)' } }
    },
    series: [
      {
        name: terms.max,
        type: 'line',
        smooth: false,
        showSymbol: false,
        sampling: 'lttb',
        data: maxArr,
        lineStyle: { width: 2, color: '#3cb889' },
        itemStyle: { color: '#3cb889' }
      },
      {
        name: terms.min,
        type: 'line',
        smooth: false,
        showSymbol: false,
        sampling: 'lttb',
        data: minArr,
        lineStyle: { width: 2, color: '#d4a84b' },
        itemStyle: { color: '#d4a84b' }
      }
    ]
  }, true)
}

function applyRangeAlloc() {
  if (!canEdit.value) return
  ensureItems()
  const a = Math.min(alloc.start, alloc.end)
  const b = Math.max(alloc.start, alloc.end)
  const rawMax = Number(alloc.maxMw)
  const rawMin = Number(alloc.minMw)
  const max = clampMax(rawMax)
  const min = clampMin(rawMin, max)
  alloc.maxMw = max
  alloc.minMw = min
  for (let i = a; i <= b; i++) {
    items.value[i].maxMw = max
    items.value[i].minMw = min
  }
  renderChart()
  const capped = (Number.isFinite(rawMax) && max < rawMax) || (Number.isFinite(rawMin) && min < rawMin)
  const terms = flexTerms.value
  if (capped) {
    proxy.$modal.msgWarning(
      `已分配 ${pointToLabel(a)} ~ ${pointToLabel(b)}，超限值已夹取为 ${terms.max} ${max} / ${terms.min} ${min} MW`
    )
  } else {
    proxy.$modal.msgSuccess(`已分配 ${pointToLabel(a)} ~ ${pointToLabel(b)}`)
  }
}

function clearRangeAlloc() {
  if (!canEdit.value) return
  ensureItems()
  const a = Math.min(alloc.start, alloc.end)
  const b = Math.max(alloc.start, alloc.end)
  for (let i = a; i <= b; i++) {
    items.value[i].maxMw = 0
    items.value[i].minMw = 0
  }
  renderChart()
}

function beforeImport(file) {
  if (!form.meterId) {
    proxy.$modal.msgWarning('请先选择户号：导入值需要按户号额定功率夹取')
    return false
  }
  if (!canEdit.value) {
    proxy.$modal.msgWarning('当前状态不可修改')
    return false
  }
  const ok = /\.xlsx?$/i.test(file.name)
  if (!ok) proxy.$modal.msgError('请选择后缀为 xls 或 xlsx 的文件')
  return ok
}

function resetUpload() {
  uploadRef.value?.clearFiles()
}

function onImportSuccess(res) {
  resetUpload()
  if (!res || res.code !== 200) {
    proxy.$modal.msgError((res && res.msg) || '导入失败')
    return
  }
  const map = {}
  ;(res.data || []).forEach(p => { map[p.pointIndex] = p })
  let capped = 0
  const list = []
  for (let i = 0; i < 96; i++) {
    const p = map[i] || {}
    const rawMax = Number(p.maxMw) || 0
    const rawMin = Number(p.minMw) || 0
    const max = clampMax(rawMax)
    const min = clampMin(rawMin, max)
    if (max < rawMax || min < rawMin) capped++
    list.push({ pointIndex: i, maxMw: max, minMw: min })
  }
  items.value = list
  renderChart()

  const blank = Number(res.blankCount) || 0
  const notes = []
  if (blank) notes.push(blank + ' 个空值按 0 处理')
  if (capped) notes.push(capped + ' 个点被夹取到户号额定')
  const tail = '请确认曲线后点「保存草稿」'
  if (notes.length) {
    proxy.$modal.msgWarning('已导入 96 点（' + notes.join('，') + '）。' + tail)
  } else {
    proxy.$modal.msgSuccess('已导入 96 点。' + tail)
  }
}

function onImportError() {
  resetUpload()
  proxy.$modal.msgError('导入失败，请检查网络或后端服务')
}

function downloadTemplate() {
  proxy.download('vpp/flex/importTemplate', {}, 'flex_points_template.xlsx')
}

function applyDetail(data) {
  if (!data) {
    declarationId.value = undefined
    status.value = ''
    items.value = blankItems()
    renderChart()
    return
  }
  declarationId.value = data.declarationId
  status.value = data.status
  const fromDecl = Number(data.ratedMw) || Number(data.aggregateMw)
  ratedCap.value = Number.isFinite(fromDecl) && fromDecl > 0 ? fromDecl : meterRated(currentMeter())
  const raw = data.items || []
  if (!raw.length) {
    items.value = blankItems()
  } else {
    const map = {}
    raw.forEach(p => { map[p.pointIndex] = p })
    const list = []
    for (let i = 0; i < 96; i++) {
      const p = map[i] || {}
      list.push({
        pointIndex: i,
        maxMw: p.maxMw != null ? Number(p.maxMw) : 0,
        minMw: p.minMw != null ? Number(p.minMw) : 0
      })
    }
    items.value = list
  }
  renderChart()
}

function findAndLoad() {
  if (!form.meterId || !form.tradeDate) return Promise.resolve()
  loading.value = true
  return listFlex({ pageNum: 1, pageSize: 10, meterId: form.meterId, tradeDate: form.tradeDate })
    .then(res => {
      const row = (res.rows || [])[0]
      if (!row) {
        applyDetail(null)
        ratedCap.value = meterRated(currentMeter())
        return
      }
      return getFlex(row.declarationId).then(r => applyDetail(r.data))
    })
    .finally(() => { loading.value = false })
}

function handleSaveDraft() {
  if (!form.meterId || !form.tradeDate) {
    proxy.$modal.msgWarning('请选择户号和交易日')
    return
  }
  if (isPastTradeDate.value) {
    proxy.$modal.msgWarning('今日之前的交易日不可修改')
    return
  }
  if (status.value === 'SUBMITTED') {
    proxy.$modal.msgWarning('已提交不可再改')
    return
  }
  ensureItems()
  saving.value = true
  saveFlex({
    meterId: form.meterId,
    tradeDate: form.tradeDate,
    status: 'DRAFT',
    items: items.value.map(p => ({
      pointIndex: p.pointIndex,
      maxMw: Number(p.maxMw) || 0,
      minMw: Number(p.minMw) || 0
    }))
  })
    .then(() => {
      proxy.$modal.msgSuccess('草稿已保存')
      return findAndLoad()
    })
    .finally(() => { saving.value = false })
}

function handleSubmit() {
  if (!declarationId.value) {
    proxy.$modal.msgWarning('请先保存草稿')
    return
  }
  if (isPastTradeDate.value) {
    proxy.$modal.msgWarning('今日之前的交易日不可提交')
    return
  }
  proxy.$modal.confirm('提交后不可再修改，确认提交？').then(() => {
    submitting.value = true
    return submitFlex(declarationId.value)
      .then(() => {
        proxy.$modal.msgSuccess('申报已提交')
        return findAndLoad()
      })
      .finally(() => { submitting.value = false })
  }).catch(() => {})
}

function reloadDetail() {
  findAndLoad()
}

let watchTimer = null
watch(() => [form.meterId, form.tradeDate], () => {
  if (watchTimer) clearTimeout(watchTimer)
  watchTimer = setTimeout(() => findAndLoad(), 280)
})

onMounted(async () => {
  await loadMeters()
  nextTick(() => {
    ensureChart()
    if (form.meterId) findAndLoad()
  })
})
onBeforeUnmount(() => {
  if (watchTimer) clearTimeout(watchTimer)
  window.removeEventListener('resize', onResize)
  if (chart) { chart.dispose(); chart = null }
})
</script>

<style scoped>
.meta-right {
  text-align: right;
  color: var(--vpp-text-muted);
  font-size: 13px;
  line-height: 32px;
}
.flex-chart {
  width: 100%;
  height: 300px;
  margin-bottom: 12px;
}
.import-upload {
  display: inline-block;
  margin-left: 8px;
}
.import-upload + .el-button {
  margin-left: 8px;
}
.alloc-panel {
  margin-bottom: 12px;
  padding: 12px 14px;
  border: 1px solid rgba(58, 160, 216, 0.22);
  border-radius: 6px;
  background: rgba(10, 31, 51, 0.45);
}
.alloc-title {
  font-weight: 600;
  color: var(--vpp-text-strong, #e8f6ff);
  margin-bottom: 8px;
}
.alloc-form { margin-bottom: 0; }
.alloc-hint {
  font-size: 12px;
  color: var(--vpp-text-muted);
  margin-top: 4px;
}
.table-note {
  margin-top: 8px;
  font-size: 12px;
  color: var(--vpp-text-muted);
}
</style>
