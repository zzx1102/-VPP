<template>
<!-- VPP-MODULE: 电网调控需求：选方案编制分摊、一键模拟下发 -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>电网调控需求</h3>
        <p>接收削峰目标后，选用既有方案分摊至户号并生成调控计划，支持一键模拟下发。</p>
      </div>
    </div>

    <el-form :model="queryParams" :inline="true" class="query-card">
      <el-form-item label="需求编号">
        <el-input v-model="queryParams.demandNo" clearable @keyup.enter="handleQuery" />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="queryParams.status" clearable style="width: 140px">
          <el-option label="草稿" value="DRAFT" />
          <el-option label="已编制" value="PLANNED" />
          <el-option label="已下发" value="DISPATCHED" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
        <el-button type="primary" plain icon="Plus" @click="handleAdd">新建需求</el-button>
        <el-button type="primary" plain icon="MagicStick" @click="toDraftScheme">生成调控方案</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="list" class="data-table">
      <el-table-column label="需求编号" prop="demandNo" min-width="150" />
      <el-table-column label="标题" prop="title" min-width="160" />
      <el-table-column label="交易日" prop="tradeDate" width="120" align="center">
        <template #default="scope">{{ formatDate(scope.row.tradeDate) }}</template>
      </el-table-column>
      <el-table-column label="时段点" width="110" align="center">
        <template #default="scope">{{ scope.row.startPoint }}–{{ scope.row.endPoint }}</template>
      </el-table-column>
      <el-table-column label="目标MW" prop="targetDownMw" width="100" align="center" />
      <el-table-column label="方案" prop="schemeName" min-width="140" />
      <el-table-column label="状态" prop="status" width="100" align="center">
        <template #default="scope">
          <el-tag v-if="scope.row.status === 'DRAFT'" type="info">草稿</el-tag>
          <el-tag v-else-if="scope.row.status === 'PLANNED'" type="warning">已编制</el-tag>
          <el-tag v-else-if="scope.row.status === 'DISPATCHED'" type="success">已下发</el-tag>
          <el-tag v-else>{{ scope.row.status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="340" align="center" fixed="right">
        <template #default="scope">
          <el-button link type="success" @click="handleAdvise(scope.row)">规则建议</el-button>
          <el-button link type="primary" :disabled="!canPlan(scope.row)" @click="handlePlan(scope.row)">按方案编制</el-button>
          <el-button link type="primary" :disabled="scope.row.status !== 'PLANNED'" @click="handleDispatch(scope.row)">模拟下发</el-button>
          <el-button link type="danger" :disabled="scope.row.status === 'DISPATCHED'" @click="handleDelete(scope.row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <pagination
      v-show="total > 0"
      :total="total"
      v-model:page="queryParams.pageNum"
      v-model:limit="queryParams.pageSize"
      @pagination="getList"
    />

    <el-dialog title="新建电网调控需求" v-model="open" width="580px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="120px">
        <el-form-item label="标题" prop="title">
          <el-input v-model="form.title" maxlength="100" placeholder="如：晚高峰削峰指令" />
        </el-form-item>
        <el-form-item label="交易日" prop="tradeDate">
          <el-date-picker v-model="form.tradeDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="调控方案" prop="schemeId">
          <el-select v-model="form.schemeId" style="width: 100%" placeholder="选择既有方案">
            <el-option v-for="s in schemes" :key="s.schemeId" :label="s.schemeName" :value="s.schemeId" />
          </el-select>
        </el-form-item>
        <el-form-item label="目标下调MW" prop="targetDownMw">
          <el-input-number v-model="form.targetDownMw" :precision="3" :min="0.01" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="起始点" prop="startPoint">
          <el-input-number v-model="form.startPoint" :min="0" :max="95" controls-position="right" />
        </el-form-item>
        <el-form-item label="结束点" prop="endPoint">
          <el-input-number v-model="form.endPoint" :min="0" :max="95" controls-position="right" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" :loading="saving" @click="submitForm">确定</el-button>
        <el-button @click="open = false">取消</el-button>
      </template>
    </el-dialog>
  </div>
</template>


/** 电网调控需求：选方案编制分摊、一键模拟下发 */
<script setup name="VppGovDemand">
import { listDemand, addDemand, delDemand, planDemand, dispatchDemand, listScheme } from '@/api/vpp/gov'

const { proxy } = getCurrentInstance()
const loading = ref(false)
const saving = ref(false)
const open = ref(false)
const list = ref([])
const schemes = ref([])
const total = ref(0)
const formRef = ref()
const queryParams = reactive({ pageNum: 1, pageSize: 10, demandNo: undefined, status: undefined })
const form = reactive({
  title: '',
  tradeDate: undefined,
  schemeId: undefined,
  targetDownMw: 0.5,
  startPoint: 72,
  endPoint: 83,
  remark: ''
})
const rules = {
  title: [{ required: true, message: '必填', trigger: 'blur' }],
  tradeDate: [{ required: true, message: '必选', trigger: 'change' }],
  schemeId: [{ required: true, message: '必选', trigger: 'change' }],
  targetDownMw: [{ required: true, message: '必填', trigger: 'blur' }]
}

function formatDate(v) {
  if (!v) return '-'
  return String(v).slice(0, 10)
}
function canPlan(row) {
  return row.status === 'DRAFT' || row.status === 'PLANNED'
}

function getList() {
  loading.value = true
  listDemand(queryParams).then(res => {
    list.value = res.rows || []
    total.value = res.total || 0
  }).finally(() => { loading.value = false })
}

function loadSchemes() {
  listScheme({ status: '0', pageNum: 1, pageSize: 50 }).then(res => {
    schemes.value = res.rows || []
  })
}

function handleQuery() {
  queryParams.pageNum = 1
  getList()
}

function handleAdd() {
  const today = new Date()
  const ds = `${today.getFullYear()}-${String(today.getMonth()+1).padStart(2,'0')}-${String(today.getDate()).padStart(2,'0')}`
  form.title = '晚高峰削峰调控'
  form.tradeDate = ds
  form.schemeId = schemes.value[0]?.schemeId
  form.targetDownMw = 0.5
  form.startPoint = 72
  form.endPoint = 83
  form.remark = ''
  open.value = true
}

function submitForm() {
  formRef.value.validate(valid => {
    if (!valid) return
    if (form.endPoint < form.startPoint) {
      proxy.$modal.msgWarning('结束点不能小于起始点')
      return
    }
    saving.value = true
    addDemand({ ...form }).then(() => {
      proxy.$modal.msgSuccess('已创建')
      open.value = false
      getList()
    }).finally(() => { saving.value = false })
  })
}

function handleAdvise(row) {
  proxy.$router.push({ path: '/ai/advice', query: { demandId: row.demandId } })
}

function toDraftScheme() {
  proxy.$router.push({ path: '/ai/chat', query: { mode: 'scheme' } })
}

function handlePlan(row) {
  proxy.$modal.confirm('按所选方案分摊目标并生成调控计划？').then(() => {
    return planDemand(row.demandId)
  }).then(res => {
    proxy.$modal.msgSuccess(res.msg || '编制完成')
    getList()
  }).catch(() => {})
}

function handleDispatch(row) {
  proxy.$modal.confirm('模拟下发该需求关联的全部草稿计划？').then(() => {
    return dispatchDemand(row.demandId)
  }).then(res => {
    getList()
    const tradeDate = row.tradeDate ? String(row.tradeDate).substring(0, 10) : undefined
    return proxy.$modal.confirm((res.msg || '已下发') + '。负荷「调控后」曲线已更新，是否打开单日负荷分析？').then(() => {
      proxy.$router.push({
        path: '/load/daily',
        query: { ...(tradeDate ? { tradeDate } : {}), live: '1' }
      })
    }).catch(() => {})
  }).catch(() => {})
}

function handleDelete(row) {
  proxy.$modal.confirm('确认删除该需求及其草稿计划？').then(() => {
    return delDemand(row.demandId)
  }).then(() => {
    proxy.$modal.msgSuccess('已删除')
    getList()
  }).catch(() => {})
}

loadSchemes()
getList()
</script>
