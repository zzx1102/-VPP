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
        <el-button @click="$router.push('/ai/chat')">服务助手</el-button>
        <el-button @click="$router.push('/ai/kb')">维护知识库</el-button>
        <el-button @click="$router.push('/control/demand')">电网调控需求</el-button>
      </el-form-item>
    </el-form>

    <el-alert
      v-if="meta.note"
      :title="meta.note"
      type="info"
      show-icon
      :closable="false"
      style="margin-bottom: 12px"
    />

    <el-row :gutter="12" v-if="meta.demand" class="kpi-row">
      <el-col :span="6"><div class="kpi"><label>目标下调</label><b>{{ meta.demand.targetDownMw }} MW</b></div></el-col>
      <el-col :span="6"><div class="kpi"><label>已分摊</label><b>{{ meta.allocatedMw }} MW</b></div></el-col>
      <el-col :span="6"><div class="kpi"><label>关联计划</label><b>{{ meta.planCount }}</b></div></el-col>
      <el-col :span="6"><div class="kpi"><label>涉及户号</label><b>{{ meta.meterCount }}</b></div></el-col>
    </el-row>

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
const meta = reactive({ demand: null, planCount: 0, meterCount: 0, allocatedMw: 0, note: '' })

const typeMap = { ALL: '通用', LOAD: '负荷', STORAGE: '储能', PV: '光伏', CHARGE: '充电' }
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
    meta.note = (data.engine || '') + '：' + (data.note || '')
  }).finally(() => { loading.value = false })
}

loadDemands()
</script>

<style scoped>
.kpi-row { margin-bottom: 12px; }
.kpi {
  background: rgba(8, 28, 48, 0.55);
  border: 1px solid rgba(58, 160, 216, 0.22);
  border-radius: 8px;
  padding: 12px 14px;
  margin-bottom: 8px;
}
.kpi label { display: block; font-size: 12px; color: var(--vpp-text-muted, #8fb7e6); }
.kpi b { font-size: 18px; color: var(--vpp-text-strong, #e8f6ff); }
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
