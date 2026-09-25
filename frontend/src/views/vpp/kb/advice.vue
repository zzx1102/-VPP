<template>
<!-- VPP-MODULE: 调控规则建议：规则引擎按需求分摊生成设备侧参数模板 -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>调控规则建议</h3>
        <p>规则引擎（非大模型）：按电网需求分摊与知识库模板，给出空调设定温度、储能放电、有序充电等参数建议。名词/运维问答请用「服务助手」。</p>
      </div>
    </div>

    <el-form :inline="true" class="query-card">
      <el-form-item label="电网需求">
        <el-select v-model="demandId" filterable clearable placeholder="选择需求" style="width: 360px">
          <el-option
            v-for="d in demands"
            :key="d.demandId"
            :label="(d.demandNo || '') + ' · ' + (d.title || '') + ' [' + (d.status || '') + ']'"
            :value="d.demandId"
          />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="loading" :disabled="!demandId" @click="runAdvise">生成规则建议</el-button>
      </el-form-item>
    </el-form>

    <div v-if="meta.demand" class="meta-kpi">
      <div class="kpi">
        <div class="kpi-label">目标下调</div>
        <div class="kpi-value">{{ meta.demand.targetDownMw ?? '-' }} <span>MW</span></div>
      </div>
      <div class="kpi">
        <div class="kpi-label">已分摊</div>
        <div class="kpi-value accent">{{ meta.allocatedMw ?? '-' }} <span>MW</span></div>
      </div>
      <div class="kpi">
        <div class="kpi-label">关联计划</div>
        <div class="kpi-value">{{ meta.planCount }}</div>
      </div>
      <div class="kpi">
        <div class="kpi-label">涉及户号</div>
        <div class="kpi-value">{{ meta.meterCount }}</div>
      </div>
    </div>

    <div v-loading="loading">
      <el-empty v-if="!loading && !adviceList.length" description="请选择需求并生成建议；若尚未编制计划，将按全部在运户号估算" />
      <el-card v-for="(a, idx) in adviceList" :key="idx" shadow="never" class="advice-card">
        <div class="advice-head">
          <div>
            <el-tag size="small" style="margin-right: 8px">{{ typeLabel(a.resourceType) }}</el-tag>
            <strong>{{ a.actionTitle }}</strong>
            <span class="muted"> · {{ a.meterName || '-' }}</span>
          </div>
          <el-tag v-if="a.targetDownMw != null" type="warning" size="small">目标 {{ a.targetDownMw }} MW</el-tag>
        </div>
        <p class="suggest">{{ a.suggestion }}</p>
        <el-collapse>
          <el-collapse-item title="知识库依据与操作细则" :name="String(idx)">
            <pre class="detail">{{ a.detail }}</pre>
            <div class="muted" v-if="a.paramHint">参数提示：{{ a.paramHint }}</div>
          </el-collapse-item>
        </el-collapse>
      </el-card>
    </div>
  </div>
</template>

<script setup name="VppKbAdvice">
/** 调控规则建议：KB-Rule 规则引擎 */
import { listDemand } from '@/api/vpp/gov'
import { adviseDemand } from '@/api/vpp/kb'

const route = useRoute()
const loading = ref(false)
const demandId = ref(undefined)
const demands = ref([])
const adviceList = ref([])
const meta = reactive({ demand: null, planCount: 0, meterCount: 0, allocatedMw: 0 })

const typeMap = { ALL: '通用', LOAD: '负荷资源', STORAGE: '储能资源', PV: '电源资源', CHARGE: '聚合资源', PRICE: '电价' }
function typeLabel(v) { return typeMap[v] || v }

function loadDemands() {
  listDemand({ pageNum: 1, pageSize: 100 }).then(res => {
    demands.value = res.rows || []
    const qid = route.query.demandId ? Number(route.query.demandId) : undefined
    if (qid && demands.value.some(d => d.demandId === qid)) {
      demandId.value = qid
      runAdvise()
    }
  })
}

function runAdvise() {
  if (!demandId.value) return
  loading.value = true
  adviseDemand(demandId.value).then(res => {
    const data = res.data || {}
    adviceList.value = data.adviceList || []
    meta.demand = data.demand
    meta.planCount = data.planCount || 0
    meta.meterCount = data.meterCount || 0
    meta.allocatedMw = data.allocatedMw || 0
  }).finally(() => { loading.value = false })
}

loadDemands()
</script>

<style scoped>
.meta-kpi {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 14px;
}
.meta-kpi .kpi {
  margin: 0;
  min-width: 0;
}
@media (max-width: 960px) {
  .meta-kpi { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
.advice-card { margin-bottom: 12px; }
.advice-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  margin-bottom: 8px;
}
.suggest { margin: 0 0 8px; line-height: 1.6; color: var(--vpp-text, #c8dced); }
.detail {
  white-space: pre-wrap;
  font-family: inherit;
  font-size: 13px;
  line-height: 1.6;
  margin: 0;
  color: var(--vpp-text-muted, #8fb7e6);
}
.muted { color: var(--vpp-text-muted, #8fb7e6); font-size: 12px; }
</style>
