<template>
<!-- VPP-MODULE: 执行监测：上方图标概况，下方调控执行明细 -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>执行监测</h3>
        <p>上方为执行概况，下方为调控下发明细数据。</p>
      </div>
    </div>

    <el-form :model="queryParams" :inline="true" class="query-card">
      <el-form-item label="计划">
        <el-select v-model="queryParams.planId" clearable filterable placeholder="全部计划" style="width: 240px">
          <el-option
            v-for="p in planOptions"
            :key="p.planId"
            :label="planOptionLabel(p)"
            :value="p.planId"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">查询</el-button>
        <el-button icon="Refresh" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <div class="icon-board" v-loading="loading">
      <div class="icon-card">
        <div class="icon-badge tone-blue">
          <el-icon :size="28"><List /></el-icon>
        </div>
        <div class="icon-meta">
          <div class="icon-label">执行条数</div>
          <div class="icon-value">{{ total }}</div>
        </div>
      </div>
      <div class="icon-card">
        <div class="icon-badge tone-green">
          <el-icon :size="28"><CircleCheck /></el-icon>
        </div>
        <div class="icon-meta">
          <div class="icon-label">成功</div>
          <div class="icon-value">{{ successCount }}</div>
        </div>
      </div>
      <div class="icon-card">
        <div class="icon-badge tone-amber">
          <el-icon :size="28"><Warning /></el-icon>
        </div>
        <div class="icon-meta">
          <div class="icon-label">部分达成</div>
          <div class="icon-value">{{ partialCount }}</div>
        </div>
      </div>
      <div class="icon-card">
        <div class="icon-badge tone-cyan">
          <el-icon :size="28"><TrendCharts /></el-icon>
        </div>
        <div class="icon-meta">
          <div class="icon-label">目标下调合计</div>
          <div class="icon-value">{{ fmt(sumTarget) }} <span>MW</span></div>
        </div>
      </div>
      <div class="icon-card">
        <div class="icon-badge tone-teal">
          <el-icon :size="28"><Odometer /></el-icon>
        </div>
        <div class="icon-meta">
          <div class="icon-label">实际下调合计</div>
          <div class="icon-value">{{ fmt(sumExec) }} <span>MW</span></div>
        </div>
      </div>
      <div class="icon-card">
        <div class="icon-badge tone-slate">
          <el-icon :size="28"><DataLine /></el-icon>
        </div>
        <div class="icon-meta">
          <div class="icon-label">本页达成率</div>
          <div class="icon-value">{{ achieveRate }} <span>%</span></div>
        </div>
      </div>
    </div>

    <el-card shadow="never" class="data-panel">
      <template #header>
        <div class="panel-head">
          <span>调控执行数据</span>
          <span class="panel-sub">目标 / 实际下调与结果标签</span>
        </div>
      </template>
      <el-table v-loading="loading" :data="execList" class="data-table">
        <el-table-column label="计划名称" prop="planName" min-width="140" show-overflow-tooltip />
        <el-table-column label="户号" prop="meterName" min-width="120" show-overflow-tooltip />
        <el-table-column label="点号" prop="pointIndex" width="80" align="center" />
        <el-table-column label="时刻" width="90" align="center">
          <template #default="scope">{{ pointToLabel(scope.row.pointIndex) }}</template>
        </el-table-column>
        <el-table-column label="目标下调" prop="targetDownMw" width="110" align="center" />
        <el-table-column label="实际下调" prop="execDownMw" width="110" align="center" />
        <el-table-column label="结果" prop="resultTag" width="120" align="center">
          <template #default="scope">
            <el-tag :type="scope.row.resultTag === 'SUCCESS' ? 'success' : 'warning'">
              {{ resultLabel(scope.row.resultTag) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="时间" prop="createTime" min-width="160" />
      </el-table>
      <pagination
        v-show="total > 0"
        :total="total"
        v-model:page="queryParams.pageNum"
        v-model:limit="queryParams.pageSize"
        @pagination="getList"
      />
    </el-card>
  </div>
</template>

<script setup name="VppControlMonitor">
import { listPlan, listExecution } from '@/api/vpp/control'
import { CircleCheck, Warning, TrendCharts, Odometer, DataLine, List } from '@element-plus/icons-vue'

const execList = ref([])
const planOptions = ref([])
const loading = ref(true)
const total = ref(0)
const queryParams = reactive({
  pageNum: 1,
  pageSize: 10,
  planId: undefined
})

const successCount = computed(() =>
  (execList.value || []).filter(i => i.resultTag === 'SUCCESS').length
)
const partialCount = computed(() =>
  (execList.value || []).filter(i => i.resultTag && i.resultTag !== 'SUCCESS').length
)
const sumTarget = computed(() =>
  (execList.value || []).reduce((s, i) => s + (i.targetDownMw != null ? Number(i.targetDownMw) : 0), 0)
)
const sumExec = computed(() =>
  (execList.value || []).reduce((s, i) => s + (i.execDownMw != null ? Number(i.execDownMw) : 0), 0)
)
const achieveRate = computed(() => {
  if (!sumTarget.value) return '0.0'
  return ((sumExec.value / sumTarget.value) * 100).toFixed(1)
})

function fmt(n) {
  if (n == null || Number.isNaN(n)) return '-'
  return Number(n).toFixed(3)
}

function pointToLabel(i) {
  if (i == null && i !== 0) return '-'
  const h = Math.floor(i / 4)
  const m = (i % 4) * 15
  return String(h).padStart(2, '0') + ':' + String(m).padStart(2, '0')
}

function resultLabel(tag) {
  if (tag === 'SUCCESS') return '成功'
  if (tag === 'PARTIAL') return '部分达成'
  return tag || '-'
}

function planOptionLabel(p) {
  return (p.planName || p.planNo) + ' (' + p.planId + ')'
}

function loadPlans() {
  listPlan({ pageNum: 1, pageSize: 200 }).then(res => { planOptions.value = res.rows || [] })
}

function getList() {
  loading.value = true
  listExecution(queryParams).then(res => {
    execList.value = res.rows || []
    total.value = res.total || 0
  }).finally(() => { loading.value = false })
}

function handleQuery() {
  queryParams.pageNum = 1
  getList()
}

function resetQuery() {
  queryParams.planId = undefined
  handleQuery()
}

const route = useRoute()
if (route.query.planId) {
  queryParams.planId = Number(route.query.planId)
}
loadPlans()
getList()
</script>

<style scoped>
.icon-board {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 14px;
}
.icon-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 14px;
  border: 1px solid rgba(58, 160, 216, 0.22);
  background: rgba(10, 28, 48, 0.35);
  border-radius: 8px;
  min-height: 84px;
}
.icon-badge {
  width: 48px;
  height: 48px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  color: #e8f4ff;
}
.tone-blue { background: rgba(58, 160, 216, 0.28); color: #5ec8f0; }
.tone-green { background: rgba(60, 184, 137, 0.28); color: #3cb889; }
.tone-amber { background: rgba(212, 168, 75, 0.28); color: #d4a84b; }
.tone-cyan { background: rgba(94, 200, 240, 0.22); color: #7ad4f5; }
.tone-teal { background: rgba(42, 143, 110, 0.28); color: #4ecf9a; }
.tone-slate { background: rgba(143, 183, 230, 0.18); color: #8fb7e6; }
.icon-label {
  font-size: 12px;
  color: #8fb7e6;
  margin-bottom: 4px;
}
.icon-value {
  font-size: 20px;
  font-weight: 600;
  color: #e8f4ff;
  line-height: 1.2;
}
.icon-value span {
  font-size: 12px;
  font-weight: 400;
  color: #8fb7e6;
  margin-left: 2px;
}
.data-panel {
  margin-top: 0;
}
.panel-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
  font-weight: 600;
}
.panel-sub {
  font-size: 12px;
  font-weight: 400;
  color: var(--vpp-text-muted, #8fb7e6);
}
@media (max-width: 1200px) {
  .icon-board { grid-template-columns: repeat(3, minmax(0, 1fr)); }
}
@media (max-width: 720px) {
  .icon-board { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
</style>

