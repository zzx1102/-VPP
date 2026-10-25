<template>
<!-- VPP-MODULE: 调控计划：详情/新建/模拟下发/删除；时段时刻选择 + 多设备 -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>调控计划</h3>
        <p>创建削峰调控计划：按时刻选时段，可多选设备（跨户号会按户号拆成多条计划）。</p>
      </div>
    </div>

    <el-form :model="queryParams" :inline="true" class="query-card">
      <el-form-item label="计划编号">
        <el-input v-model="queryParams.planNo" clearable placeholder="计划编号" @keyup.enter="handleQuery" />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="queryParams.status" clearable style="width: 140px">
          <el-option label="草稿" value="DRAFT" />
          <!-- 模拟下发后状态为 DONE；DISPATCHED 仅历史兼容展示，不作为筛选项避免空列表 -->
          <el-option label="已完成/已下发" value="DONE" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
        <el-button type="primary" plain icon="Plus" @click="handleAdd">新建计划</el-button>
      </el-form-item>
    </el-form>

    <!-- 赛事口径边界声明：本系统的调控执行为仿真下发，结果/结算/碳排均为 15 分钟口径仿真测算，
         用于方法验证与对照，避免被误读为现场试运行实测数据 -->
    <el-alert
      type="warning"
      show-icon
      :closable="false"
      class="vpp-alert"
      title="计划执行为仿真下发；执行结果、结算与碳排均为同一套 15 分钟口径的仿真测算，用于方法验证与对照，不代表现场试运行结果。"
      style="margin-bottom: 12px"
    />

    <el-table v-loading="loading" :data="planList" class="data-table">
      <el-table-column label="计划编号" prop="planNo" min-width="150">
        <template #default="scope">
          <el-button link type="primary" @click="handleDetail(scope.row)">{{ scope.row.planNo }}</el-button>
        </template>
      </el-table-column>
      <el-table-column label="计划名称" prop="planName" min-width="160" show-overflow-tooltip />
      <el-table-column label="户号" prop="meterName" min-width="140" show-overflow-tooltip>
        <template #default="scope">{{ scope.row.meterName || '-' }}</template>
      </el-table-column>
      <el-table-column label="交易日" prop="tradeDate" width="120" align="center">
        <template #default="scope">{{ formatDate(scope.row.tradeDate) }}</template>
      </el-table-column>
      <el-table-column label="状态" prop="status" width="110" align="center">
        <template #default="scope">
          <el-tag v-if="scope.row.status === 'DRAFT'" type="info">草稿</el-tag>
          <el-tag v-else-if="scope.row.status === 'DONE'" type="success">已完成</el-tag>
          <el-tag v-else-if="scope.row.status === 'DISPATCHED'" type="success">已下发</el-tag>
          <el-tag v-else>{{ scope.row.status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="成功率" prop="successRate" width="100" align="center">
        <template #default="scope">{{ scope.row.successRate != null ? scope.row.successRate + '%' : '-' }}</template>
      </el-table-column>
      <el-table-column label="操作" width="320" align="center" fixed="right">
        <template #default="scope">
          <el-button link type="primary" @click="handleDetail(scope.row)">详情</el-button>
          <el-button v-hasPermi="['vpp:plan:query']" link type="primary" @click="goReport(scope.row)">成绩单</el-button>
          <el-button link type="primary" :disabled="scope.row.status !== 'DRAFT'" @click="handleDispatch(scope.row)">模拟下发</el-button>
          <el-button v-if="scope.row.status === 'DRAFT'" link type="danger" @click="handleDelete(scope.row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" @pagination="getList" />

    <el-dialog title="新建调控计划" v-model="open" width="640px" append-to-body destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="120px">
        <el-form-item label="选择设备" prop="deviceIds">
          <el-select
            v-model="form.deviceIds"
            multiple
            filterable
            collapse-tags
            collapse-tags-tooltip
            placeholder="可多选，跨户号将生成多条计划"
            style="width: 100%"
            @change="onDevicesChange"
          >
            <el-option
              v-for="d in deviceOptions"
              :key="d.deviceId"
              :label="deviceLabel(d)"
              :value="d.deviceId"
            />
          </el-select>
          <div class="form-tip">{{ deviceHint }}</div>
        </el-form-item>
        <el-form-item label="交易日" prop="tradeDate">
          <el-date-picker v-model="form.tradeDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="计划名称" prop="planName">
          <el-input v-model="form.planName" maxlength="64" placeholder="可选，默认自动生成" />
        </el-form-item>
        <el-form-item label="开始时刻" prop="startPoint">
          <el-select v-model="form.startPoint" filterable style="width: 100%" placeholder="选择开始时刻">
            <el-option v-for="p in pointOptions" :key="'s'+p.value" :label="p.label" :value="p.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="结束时刻" prop="endPoint">
          <el-select v-model="form.endPoint" filterable style="width: 100%" placeholder="选择结束时刻">
            <el-option v-for="p in pointOptions" :key="'e'+p.value" :label="p.label" :value="p.value" />
          </el-select>
          <div class="form-tip">一天 96 点，每 15 分钟一点；当前 {{ pointTime(form.startPoint) }} ~ {{ pointTime(form.endPoint) }}（共 {{ slotCount }} 个点）</div>
        </el-form-item>
        <el-form-item label="目标下调MW" prop="targetDownMw">
          <el-input-number v-model="form.targetDownMw" :precision="3" :min="0" controls-position="right" style="width: 100%" />
          <div class="form-tip">不填则按所选设备可下调能力估算；多户号时按能力占比拆分</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" :loading="saving" @click="submitForm">确定</el-button>
        <el-button @click="open = false">取消</el-button>
      </template>
    </el-dialog>

    <el-dialog title="计划详情" v-model="detailOpen" width="900px" append-to-body destroy-on-close>
      <div v-loading="detailLoading">
        <el-descriptions v-if="detail" :column="2" border size="small">
          <el-descriptions-item label="计划编号">{{ detail.planNo }}</el-descriptions-item>
          <el-descriptions-item label="计划名称">{{ detail.planName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="交易日">{{ formatDate(detail.tradeDate) }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ statusLabel(detail.status) }}</el-descriptions-item>
          <el-descriptions-item label="方向">{{ detail.direction === 'DOWN' ? '下调/削峰' : (detail.direction || '-') }}</el-descriptions-item>
          <el-descriptions-item label="成功率">{{ detail.successRate != null ? detail.successRate + '%' : '-' }}</el-descriptions-item>
          <el-descriptions-item label="关联需求">{{ detail.demandNo || detail.demandId || '手工计划' }}</el-descriptions-item>
          <el-descriptions-item label="点位数">{{ (detail.items || []).length }}</el-descriptions-item>
          <el-descriptions-item label="参与设备" :span="2">{{ detail.participateDevices || detail.remark || '-' }}</el-descriptions-item>
          <el-descriptions-item v-if="detail.buildNote" label="编制说明" :span="2">{{ detail.buildNote }}</el-descriptions-item>
        </el-descriptions>
        <div class="detail-items-head">
          <span>时段点位明细（按设备）</span>
          <span v-if="detailEditable" class="detail-tip">草稿可直接改「目标下调」，保存后生效</span>
        </div>
        <el-table :data="detailItems" max-height="360" size="small" class="data-table">
          <el-table-column label="点号" prop="pointIndex" width="70" align="center" />
          <el-table-column label="时刻" width="90" align="center">
            <template #default="scope">{{ pointTime(scope.row.pointIndex) }}</template>
          </el-table-column>
          <el-table-column label="户号" prop="meterName" min-width="120" show-overflow-tooltip />
          <el-table-column label="设备" min-width="160" show-overflow-tooltip>
            <template #default="scope">{{ deviceCell(scope.row) }}</template>
          </el-table-column>
          <el-table-column label="目标下调 MW" width="160" align="center">
            <template #default="scope">
              <el-input-number
                v-if="detailEditable"
                v-model="scope.row.targetDownMw"
                :min="0"
                :step="0.001"
                :precision="3"
                controls-position="right"
                size="small"
                style="width: 130px"
              />
              <span v-else>{{ scope.row.targetDownMw != null ? Number(scope.row.targetDownMw).toFixed(3) : '-' }}</span>
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!detailLoading && !(detailItems || []).length" description="暂无点位明细" />
      </div>
      <template #footer>
        <el-button v-if="detailEditable" type="success" :loading="savingItems" @click="saveDetailItems">保存目标下调</el-button>
        <el-button v-if="detail" v-hasPermi="['vpp:plan:query']" type="primary" plain @click="goReport(detail)">调控成绩单</el-button>
        <el-button v-if="detail && (detail.status === 'DONE' || detail.status === 'DISPATCHED')" type="primary" @click="goMonitor">查看执行监测</el-button>
        <el-button v-if="detail && detail.status === 'DRAFT'" type="primary" @click="handleDispatch(detail); detailOpen = false">模拟下发</el-button>
        <el-button @click="detailOpen = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="VppControlPlan">
import { listPlan, getPlan, addPlan, updatePlanItems, dispatchPlan, delPlan } from '@/api/vpp/control'
import { listDevice } from '@/api/vpp/device'

const { proxy } = getCurrentInstance()
const deviceOptions = ref([])
const planList = ref([])
const loading = ref(true)
const saving = ref(false)
const savingItems = ref(false)
const open = ref(false)
const detailOpen = ref(false)
const detailLoading = ref(false)
const detail = ref(null)
const total = ref(0)
const detailItems = computed(() => detail.value?.items || [])
const detailEditable = computed(() => detail.value?.status === 'DRAFT')

const pointOptions = Array.from({ length: 96 }, (_, i) => {
  const h = Math.floor(i / 4)
  const m = (i % 4) * 15
  const t = String(h).padStart(2, '0') + ':' + String(m).padStart(2, '0')
  return { value: i, label: t + '（点 ' + i + '）' }
})

const queryParams = reactive({ pageNum: 1, pageSize: 10, planNo: undefined, status: undefined })
const form = reactive({
  deviceIds: [],
  tradeDate: undefined,
  planName: undefined,
  startPoint: 72,
  endPoint: 83,
  targetDownMw: undefined
})
const rules = {
  deviceIds: [{ type: 'array', required: true, min: 1, message: '请至少选择一台设备', trigger: 'change' }],
  tradeDate: [{ required: true, message: '请选择交易日', trigger: 'change' }],
  startPoint: [{ required: true, message: '请选择开始时刻', trigger: 'change' }],
  endPoint: [{ required: true, message: '请选择结束时刻', trigger: 'change' }]
}

const slotCount = computed(() => {
  if (form.endPoint == null || form.startPoint == null) return 0
  return Math.max(0, form.endPoint - form.startPoint + 1)
})

const deviceHint = computed(() => {
  const ids = form.deviceIds || []
  if (!ids.length) return '请选择要参与削峰的设备（可多选）'
  const selected = deviceOptions.value.filter(d => ids.includes(d.deviceId))
  const meters = new Set(selected.map(d => d.meterId))
  const cap = selected.reduce((s, d) => s + (Number(d.maxDownMw) || Number(d.ratedMw) || 0), 0)
  return '已选 ' + selected.length + ' 台，分属 ' + meters.size + ' 个户号' + (meters.size > 1 ? '（将生成 ' + meters.size + ' 条计划）' : '') + '；能力合计约 ' + cap.toFixed(3) + ' MW'
})

function todayStr() {
  const d = new Date()
  const p = n => String(n).padStart(2, '0')
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate())
}
function deviceLabel(d) {
  return (d.deviceName || d.deviceCode) + ' · ' + (d.meterName || d.meterNo || '') + (d.deviceCode ? ' (' + d.deviceCode + ')' : '')
}
function formatDate(v) {
  if (!v) return '-'
  return typeof v === 'string' ? v.substring(0, 10) : v
}
function statusLabel(s) {
  return ({ DRAFT: '草稿', DONE: '已完成', DISPATCHED: '已下发' })[s] || s || '-'
}
function pointTime(idx) {
  if (idx == null || idx === '') return '-'
  const n = Number(idx)
  const h = Math.floor(n / 4)
  const m = (n % 4) * 15
  return String(h).padStart(2, '0') + ':' + String(m).padStart(2, '0')
}
function deviceCell(row) {
  if (!row) return '-'
  const name = row.deviceName || row.deviceCode
  if (name) return row.deviceCode && row.deviceName ? row.deviceName + ' (' + row.deviceCode + ')' : name
  return '（户号合计）'
}
function loadDevices() {
  listDevice({ pageNum: 1, pageSize: 500, status: '0' }).then(res => {
    deviceOptions.value = res.rows || []
  })
}
function onDevicesChange() {
  const ids = form.deviceIds || []
  const selected = deviceOptions.value.filter(d => ids.includes(d.deviceId))
  if (!selected.length) return
  if (form.targetDownMw == null || form.targetDownMw === 0) {
    const cap = selected.reduce((s, d) => s + (Number(d.maxDownMw) || Number(d.ratedMw) || 0), 0)
    if (cap > 0) form.targetDownMw = Number(cap.toFixed(3))
  }
}
function handleDetail(row) {
  detailOpen.value = true
  detailLoading.value = true
  detail.value = null
  getPlan(row.planId).then(res => {
    const d = res.data || null
    if (d && Array.isArray(d.items)) {
      d.items = d.items.map(it => ({
        ...it,
        targetDownMw: it.targetDownMw != null ? Number(it.targetDownMw) : 0
      }))
    }
    detail.value = d
  }).finally(() => { detailLoading.value = false })
}
function saveDetailItems() {
  if (!detail.value?.planId || !detailEditable.value) return
  const items = (detail.value.items || [])
    .filter(it => it.itemId != null)
    .map(it => ({
      itemId: it.itemId,
      targetDownMw: Number(it.targetDownMw) || 0
    }))
  if (!items.length) {
    proxy.$modal.msgWarning('没有可保存的明细')
    return
  }
  savingItems.value = true
  updatePlanItems(detail.value.planId, items)
    .then(() => {
      proxy.$modal.msgSuccess('目标下调已保存')
      return getPlan(detail.value.planId)
    })
    .then(res => {
      const d = res.data || null
      if (d && Array.isArray(d.items)) {
        d.items = d.items.map(it => ({
          ...it,
          targetDownMw: it.targetDownMw != null ? Number(it.targetDownMw) : 0
        }))
      }
      detail.value = d
      getList()
    })
    .finally(() => { savingItems.value = false })
}
function goReport(row) {
  const id = row?.planId ?? detail.value?.planId
  if (id == null) return
  proxy.$router.push({ path: '/control/report', query: { planId: String(id) } })
}
function goMonitor() {
  if (!detail.value?.planId) return
  proxy.$router.push({ path: '/control/monitor', query: { planId: detail.value.planId } })
}
function getList() {
  loading.value = true
  listPlan(queryParams).then(res => {
    planList.value = res.rows || []
    total.value = res.total || 0
  }).finally(() => { loading.value = false })
}
function handleQuery() { queryParams.pageNum = 1; getList() }
function handleAdd() {
  form.deviceIds = []
  form.tradeDate = todayStr()
  form.planName = undefined
  form.startPoint = 72
  form.endPoint = 83
  form.targetDownMw = undefined
  open.value = true
}
function submitForm() {
  proxy.$refs['formRef'].validate(valid => {
    if (!valid) return
    if (form.endPoint < form.startPoint) {
      proxy.$modal.msgWarning('结束时刻不能早于开始时刻')
      return
    }
    saving.value = true
    addPlan({
      deviceIds: form.deviceIds,
      tradeDate: form.tradeDate,
      planName: form.planName,
      startPoint: form.startPoint,
      endPoint: form.endPoint,
      targetDownMw: form.targetDownMw
    }).then(() => {
      proxy.$modal.msgSuccess('创建成功')
      open.value = false
      getList()
    }).finally(() => { saving.value = false })
  })
}
function handleDispatch(row) {
  proxy.$modal.confirm('确认模拟下发计划「' + row.planName + '」？').then(() => dispatchPlan(row.planId)).then(() => {
    return getPlan(row.planId)
  }).then(res => {
    getList()
    const d = res.data || {}
    const items = d.items || []
    const meterId = items[0]?.meterId
    const tradeDate = formatDate(d.tradeDate || row.tradeDate)
    return proxy.$modal.confirm('下发完成：负荷「调控后」曲线与设备运行状态已更新。是否打开单日负荷分析查看？').then(() => {
      proxy.$router.push({
        path: '/load/daily',
        query: {
          ...(meterId != null ? { meterId: String(meterId) } : {}),
          ...(tradeDate ? { tradeDate } : {}),
          live: '1'
        }
      })
    }).catch(() => {})
  }).catch(() => {})
}
function handleDelete(row) {
  proxy.$modal.confirm('确认删除草稿计划？').then(() => delPlan(row.planId)).then(() => {
    proxy.$modal.msgSuccess('删除成功')
    getList()
  }).catch(() => {})
}

loadDevices()
getList()
</script>

<style scoped>
.form-tip {
  margin-top: 4px;
  font-size: 12px;
  color: var(--el-text-color-secondary);
  line-height: 1.4;
}
.detail-items-head {
  margin: 14px 0 8px;
  font-weight: 600;
  display: flex;
  align-items: center;
  gap: 12px;
}
.detail-tip {
  font-weight: 400;
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
</style>
