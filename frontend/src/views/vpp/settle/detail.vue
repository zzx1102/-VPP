<template>
<!-- VPP-MODULE: settle detail -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>结算台账</h3>
        <p>按交易日查询已生成的激励收益、偏差惩罚与净收益明细。</p>
      </div>
    </div>

    <el-form :model="queryParams" :inline="true" class="query-card">
      <el-form-item label="交易日">
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="开始"
          end-placeholder="结束"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
        <el-button icon="Refresh" @click="resetQuery">重置</el-button>
        <el-button @click="$router.push('/settle/sim')">去模拟测算</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="settleList" class="data-table">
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
      <el-table-column label="激励单价" prop="incentivePrice" width="100" align="center" />
      <el-table-column label="惩罚单价" prop="penaltyPrice" width="100" align="center" />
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

<script setup name="VppSettleDetail">
import { listSettle } from '@/api/vpp/settle'

const { proxy } = getCurrentInstance()
const settleList = ref([])
const loading = ref(true)
const total = ref(0)
const dateRange = ref([])
const queryParams = reactive({
  pageNum: 1,
  pageSize: 10,
  params: {}
})

function formatDate(v) {
  if (!v) return '-'
  return typeof v === 'string' ? v.substring(0, 10) : v
}

function getList() {
  loading.value = true
  const q = proxy.addDateRange(queryParams, dateRange.value, 'TradeDate')
  listSettle(q).then(res => {
    settleList.value = res.rows || []
    total.value = res.total || 0
  }).finally(() => { loading.value = false })
}

function handleQuery() {
  queryParams.pageNum = 1
  getList()
}

function resetQuery() {
  dateRange.value = []
  queryParams.params = {}
  handleQuery()
}

getList()
</script>
