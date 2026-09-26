<template>
<!-- VPP-MODULE: flex declare — light chart + allocate by time range -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>可调能力申报</h3>
        <p>先选时段再分配上下调负荷；上方图表只读预览。确认后保存草稿并提交。</p>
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
        户号上限 上调 {{ maxUpMw ?? '-' }} / 下调 {{ maxDownMw ?? '-' }} MW
        · 峰值 上调 {{ editPeak.up }} / 下调 {{ editPeak.down }} MW
      </el-col>
    </el-row>

    <el-card shadow="never" v-loading="loading">
      <div ref="chartRef" class="flex-chart"></div>

      <!-- allocate by time range first -->
      <div class="alloc-panel" v-if="canEdit">
        <div class="alloc-title">按时段分配负荷</div>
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
          <el-form-item label="上调 MW">
            <el-input-number
              v-model="alloc.upMw"
              :min="0"
              :max="upCap"
              :step="0.01"
              :precision="3"
              controls-position="right"
              @change="onAllocUpChange"
            />
          </el-form-item>
          <el-form-item label="下调 MW">
            <el-input-number
              v-model="alloc.downMw"
              :min="0"
              :max="downCap"
              :step="0.01"
              :precision="3"
              controls-position="right"
              @change="onAllocDownChange"
            />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="applyRangeAlloc">分配到所选时段</el-button>
            <el-button @click="clearRangeAlloc">时段清零</el-button>
          </el-form-item>
        </el-form>
        <div class="alloc-hint">当前时段：{{ pointToLabel(alloc.start) }} ~ {{ pointToLabel(alloc.end) }}（共 {{ rangeCount }} 个点）</div>
      </div>

      <el-table :data="previewRows" class="data-table" size="small" max-height="280" border>
        <el-table-column label="点号" prop="pointIndex" width="70" align="center" />
        <el-table-column label="时刻" width="90" align="center">
          <template #default="scope">{{ pointToLabel(scope.row.pointIndex) }}</template>
        </el-table-column>
        <el-table-column label="上调 MW" prop="upMw" align="center">
          <template #default="scope">{{ fmt(scope.row.upMw) }}</template>
        </el-table-column>
        <el-table-column label="下调 MW" prop="downMw" align="center">
          <template #default="scope">{{ fmt(scope.row.downMw) }}</template>
        </el-table-column>
      </el-table>
      <div class="table-note">表内只读预览（首尾各 8 点）。完整曲线见上方图表；修改请用「按时段分配」。</div>
    </el-card>
  </div>
</template>

<script setup name="VppFlexDeclare">
import { listFlex, getFlex, saveFlex, submitFlex } from '@/api/vpp/flex'
import { listMeter } from '@/api/vpp/meter'
import { getToken } from '@/utils/auth'
import * as echarts from 'echarts'

const { proxy } = getCurrentInstance()
const meterOptions = ref([])
const loading = ref(false)
const saving = ref(false)
const submitting = ref(false)
const declarationId = ref(undefined)
const status = ref('')
const maxUpMw = ref(null)
const maxDownMw = ref(null)
const items = ref([])
const chartRef = ref(null)
const uploadRef = ref(null)
const alloc = reactive({ start: 72, end: 83, upMw: 0.05, downMw: 0.1 })

// 导入直连后端解析接口（与 meter/device 的 Excel 导入一致，不走 api/vpp/flex.js）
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


const editPeak = computed(() => {
  let up = 0
  let down = 0
  ;(items.value || []).forEach(p => {
    const u = Number(p.upMw) || 0
    const d = Number(p.downMw) || 0
    if (u > up) up = u
    if (d > down) down = d
  })
  return { up: up.toFixed(3), down: down.toFixed(3) }
})

const rangeCount = computed(() => {
  const a = Math.min(alloc.start, alloc.end)
  const b = Math.max(alloc.start, alloc.end)
  return b - a + 1
})

/** 输入框上限：跟户号最大可上/下调对齐，未加载时不限 */
const upCap = computed(() => {
  const n = Number(maxUpMw.value)
  return Number.isFinite(n) && n > 0 ? n : undefined
})
const downCap = computed(() => {
  const n = Number(maxDownMw.value)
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

function blankItems() {
  const list = []
  for (let i = 0; i < 96; i++) list.push({ pointIndex: i, upMw: 0, downMw: 0 })
  return list
}

function ensureItems() {
  if (!items.value || items.value.length !== 96) items.value = blankItems()
}

function clampVal(v, kind) {
  let n = Number(v)
  if (Number.isNaN(n) || n < 0) n = 0
  const cap = kind === 'up' ? Number(maxUpMw.value) : Number(maxDownMw.value)
  if (cap > 0 && n > cap) n = cap
  return Math.round(n * 1000) / 1000
}

function onAllocUpChange(v) {
  alloc.upMw = clampVal(v, 'up')
}

function onAllocDownChange(v) {
  alloc.downMw = clampVal(v, 'down')
}

/** 户号上限变化后，把分配框里的超限值立刻压回 */
watch([maxUpMw, maxDownMw], () => {
  alloc.upMw = clampVal(alloc.upMw, 'up')
  alloc.downMw = clampVal(alloc.downMw, 'down')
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
  const up = []
  const down = []
  for (let i = 0; i < 96; i++) {
    const p = items.value[i] || {}
    up.push(p.upMw != null ? Number(p.upMw) : 0)
    down.push(p.downMw != null ? Number(p.downMw) : 0)
  }
  return { up, down }
}




function ensureChart() {
  if (!chart && chartRef.value) {
    chart = echarts.init(chartRef.value, null, { renderer: 'canvas' })
    window.addEventListener('resize', () => chart && chart.resize())
  }
  return chart
}

function renderChart() {
  const c = ensureChart()
  if (!c) return
  ensureItems()
  const labels = []
  for (let i = 0; i < 96; i++) labels.push(pointToLabel(i))
  const { up, down } = seriesData()
  c.setOption({
    animation: false,
    backgroundColor: 'transparent',
    tooltip: { trigger: 'axis' },
    legend: { data: ['上调能力', '下调能力'], textStyle: { color: '#8fb7e6' } },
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
        name: '上调能力',
        type: 'line',
        smooth: false,
        showSymbol: false,
        sampling: 'lttb',
        data: up,
        lineStyle: { width: 2, color: '#3cb889' },
        itemStyle: { color: '#3cb889' }
      },
      {
        name: '下调能力',
        type: 'line',
        smooth: false,
        showSymbol: false,
        sampling: 'lttb',
        data: down,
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
  const rawUp = Number(alloc.upMw)
  const rawDown = Number(alloc.downMw)
  const up = clampVal(rawUp, 'up')
  const down = clampVal(rawDown, 'down')
  // 输入框同步为实际写入值，避免仍显示 18.550 这类超限数
  alloc.upMw = up
  alloc.downMw = down
  for (let i = a; i <= b; i++) {
    items.value[i].upMw = up
    items.value[i].downMw = down
  }
  renderChart()
  const capped = (Number.isFinite(rawUp) && up < rawUp) || (Number.isFinite(rawDown) && down < rawDown)
  if (capped) {
    proxy.$modal.msgWarning(
      `已分配 ${pointToLabel(a)} ~ ${pointToLabel(b)}，超限值已夹取为 上调 ${up} / 下调 ${down} MW`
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
    items.value[i].upMw = 0
    items.value[i].downMw = 0
  }
  renderChart()
}

function beforeImport(file) {
  if (!form.meterId) {
    proxy.$modal.msgWarning('请先选择户号：导入值需要按户号上限夹取')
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

// 清空文件选择，否则连续选同一个文件不会再触发上传
function resetUpload() {
  uploadRef.value?.clearFiles()
}

function onImportSuccess(res) {
  resetUpload()
  // 后端业务错误走 AjaxResult 时 HTTP 仍是 200，必须判 code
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
    const rawUp = Number(p.upMw) || 0
    const rawDown = Number(p.downMw) || 0
    const up = clampVal(rawUp, 'up')
    const down = clampVal(rawDown, 'down')
    if (up < rawUp || down < rawDown) capped++
    list.push({ pointIndex: i, upMw: up, downMw: down })
  }
  items.value = list
  renderChart()

  const blank = Number(res.blankCount) || 0
  const notes = []
  if (blank) notes.push(blank + ' 个空值按 0 处理')
  if (capped) notes.push(capped + ' 个点被夹取到户号上限')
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
  maxUpMw.value = data.maxUpMw
  maxDownMw.value = data.maxDownMw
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
        upMw: p.upMw != null ? Number(p.upMw) : 0,
        downMw: p.downMw != null ? Number(p.downMw) : 0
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
        const m = currentMeter()
        if (m) {
          maxUpMw.value = m.maxUpMw
          maxDownMw.value = m.maxDownMw
        }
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
      upMw: Number(p.upMw) || 0,
      downMw: Number(p.downMw) || 0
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
/* el-upload 会包一层 div，打断按钮间的相邻兄弟间距，这里补回来 */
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
