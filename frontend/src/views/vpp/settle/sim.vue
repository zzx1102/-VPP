<template>
<!-- VPP-MODULE: settle sim -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>收益模拟测算</h3>
        <p>选择已完成/已下发的调控计划，模拟生成激励、惩罚与净收益，结果写入结算台账。</p>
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
        <el-button @click="$router.push('/settle/detail')">查看结算台账</el-button>
      </el-form-item>
    </el-form>

    <el-alert
      title="生成后可在「结算台账」按交易日检索明细；同一计划重复生成会按业务规则覆盖或追加。"
      type="info"
      show-icon
      :closable="false"
      style="margin-bottom: 12px"
    />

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
    </el-table>
  </div>
</template>

<script setup name="VppSettleSim">
import { listSettle, generateSettle } from '@/api/vpp/settle'
import { listPlan } from '@/api/vpp/control'

const { proxy } = getCurrentInstance()
const previewList = ref([])
const planOptions = ref([])
const loading = ref(false)
const generating = ref(false)
const selectedPlanId = ref(undefined)
const queryParams = reactive({ pageNum: 1, pageSize: 20, params: {} })

function formatDate(v) {
  if (!v) return '-'
  return typeof v === 'string' ? v.substring(0, 10) : v
}

function planLabel(p) {
  const st = p.status || ''
  return (p.planName || p.planNo) + ' #' + p.planId + (st ? ' [' + st + ']' : '')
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
  }).finally(() => { generating.value = false })
}

loadPlans()
loadPreview()
</script>
