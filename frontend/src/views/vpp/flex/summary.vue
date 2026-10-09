<template>
<!-- VPP-MODULE: 申报汇总：列表查看、提交草稿、D-1 撤回、删除 -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>申报汇总</h3>
        <p>查看可调能力申报列表（负荷用最大/最小负荷，电源用最大/最小出力，储能与聚合用最大/最小功率）；草稿可提交/删除，已提交在交易日 D-1 及更早可撤回为草稿。</p>
      </div>
    </div>

    <el-form :model="queryParams" ref="queryRef" :inline="true" class="query-card">
      <el-form-item label="户号" prop="meterId">
        <el-select v-model="queryParams.meterId" filterable clearable placeholder="全部户号" style="width: 200px">
          <el-option v-for="m in meterOptions" :key="m.meterId" :label="meterLabel(m)" :value="m.meterId" />
        </el-select>
      </el-form-item>
      <el-form-item label="交易日" prop="tradeDate">
        <el-date-picker v-model="queryParams.tradeDate" type="date" value-format="YYYY-MM-DD" placeholder="选择日期" />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" clearable style="width: 140px">
          <el-option label="草稿" value="DRAFT" />
          <el-option label="已提交" value="SUBMITTED" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
        <el-button icon="Refresh" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="flexList" class="data-table">
      <el-table-column label="申报ID" prop="declarationId" width="90" align="center" />
      <el-table-column label="户号" prop="meterName" min-width="140" />
      <el-table-column label="用户" prop="customerName" min-width="120" />
      <el-table-column label="交易日" prop="tradeDate" width="120" align="center">
        <template #default="scope">{{ formatDate(scope.row.tradeDate) }}</template>
      </el-table-column>
      <el-table-column label="额定功率" prop="ratedMw" width="100" align="center">
        <template #default="scope">{{ scope.row.ratedMw ?? scope.row.aggregateMw ?? '-' }}</template>
      </el-table-column>
      <el-table-column label="状态" prop="status" width="110" align="center">
        <template #default="scope">
          <el-tag v-if="scope.row.status === 'DRAFT'" type="info">草稿</el-tag>
          <el-tag v-else-if="scope.row.status === 'SUBMITTED'" type="success">已提交</el-tag>
          <el-tag v-else>{{ scope.row.status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="200" align="center" fixed="right">
        <template #default="scope">
          <el-button
            v-if="scope.row.status === 'DRAFT'"
            link
            type="primary"
            @click="handleSubmit(scope.row)"
          >提交</el-button>
          <el-button
            v-if="scope.row.status === 'DRAFT'"
            link
            type="danger"
            @click="handleDelete(scope.row)"
          >删除</el-button>
          <el-button
            v-if="canWithdraw(scope.row)"
            link
            type="warning"
            @click="handleWithdraw(scope.row)"
          >撤回</el-button>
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
  </div>
</template>

/** 申报汇总：列表查看、提交草稿、D-1 撤回、删除 */
<script setup name="VppFlexSummary">
import { listFlex, submitFlex, withdrawFlex, delFlex } from '@/api/vpp/flex'
import { listMeter } from '@/api/vpp/meter'

const { proxy } = getCurrentInstance()
const meterOptions = ref([])
const flexList = ref([])
const loading = ref(true)
const total = ref(0)
const queryParams = reactive({
  pageNum: 1,
  pageSize: 10,
  meterId: undefined,
  tradeDate: undefined,
  status: undefined
})

function meterLabel(m) {
  return (m.meterName || m.meterNo) + (m.meterNo ? ' (' + m.meterNo + ')' : '')
}

function formatDate(v) {
  if (!v) return '-'
  return typeof v === 'string' ? v.substring(0, 10) : v
}

/** 今天（本地日历日）YYYY-MM-DD */
function todayStr() {
  const d = new Date()
  const p = n => String(n).padStart(2, '0')
  return d.getFullYear() + '-' + p(d.getMonth() + 1) + '-' + p(d.getDate())
}

/** 已提交且今天早于交易日（D-1 及更早）可撤回 */
function canWithdraw(row) {
  if (!row || row.status !== 'SUBMITTED') return false
  const day = formatDate(row.tradeDate)
  if (!day || day === '-') return false
  return day > todayStr()
}

function loadMeters() {
  listMeter({ pageNum: 1, pageSize: 200 }).then(res => { meterOptions.value = res.rows || [] })
}

function getList() {
  loading.value = true
  listFlex(queryParams).then(res => {
    flexList.value = res.rows || []
    total.value = res.total || 0
  }).finally(() => { loading.value = false })
}

function handleQuery() {
  queryParams.pageNum = 1
  getList()
}

function resetQuery() {
  queryParams.meterId = undefined
  queryParams.tradeDate = undefined
  queryParams.status = undefined
  handleQuery()
}

function handleSubmit(row) {
  proxy.$modal.confirm('确认提交该申报？').then(() => submitFlex(row.declarationId)).then(() => {
    proxy.$modal.msgSuccess('提交成功')
    getList()
  }).catch(() => {})
}

function handleWithdraw(row) {
  if (!canWithdraw(row)) {
    proxy.$modal.msgWarning('仅交易日 D-1 及更早可撤回')
    return
  }
  proxy.$modal.confirm('确认撤回该已提交申报？撤回后将变为草稿，可再编辑提交。').then(() =>
    withdrawFlex(row.declarationId)
  ).then(() => {
    proxy.$modal.msgSuccess('已撤回为草稿')
    getList()
  }).catch(() => {})
}

function handleDelete(row) {
  proxy.$modal.confirm('确认删除该申报？').then(() => delFlex(row.declarationId)).then(() => {
    proxy.$modal.msgSuccess('删除成功')
    getList()
  }).catch(() => {})
}

loadMeters()
getList()
</script>
