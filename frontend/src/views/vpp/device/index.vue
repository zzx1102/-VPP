<template>
<!-- VPP-MODULE: 设备台账：户号一对多设备明细 -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>设备台账</h3>
        <p>一个户号可挂多台/多类设备。调控分摊仍按户号；规则建议可按设备明细给出参数。</p>
      </div>
    </div>

    <section class="gateway-overview" v-loading="gatewayLoading">
      <div class="gateway-overview-header">
        <div>
          <h4>ESP32 网关接入</h4>
          <p>已登记 {{ gatewayList.length }} 台 · 在线 {{ onlineGatewayCount }} 台；每 10 秒刷新一次</p>
        </div>
        <el-button icon="Refresh" @click="loadGateways">刷新状态</el-button>
      </div>
      <el-alert v-if="gatewayError" :title="gatewayError" type="warning" show-icon :closable="false" />
      <el-empty v-else-if="!gatewayList.length && !gatewayLoading" description="还没有登记网关，请先执行三台 ESP32 登记脚本" :image-size="70" />
      <el-row v-else :gutter="12">
        <el-col v-for="gateway in gatewayList" :key="gateway.gatewayCode" :xs="24" :sm="12" :lg="8">
          <el-card class="gateway-card" shadow="never">
            <div class="gateway-card-title">
              <strong>{{ gateway.gatewayName || gateway.gatewayCode }}</strong>
              <el-tag v-if="isDemoCard(gateway)" type="warning" size="small" effect="plain">演示</el-tag>
              <el-tag :type="isOnline(gateway) ? 'success' : 'info'" size="small">
                {{ isOnline(gateway) ? '在线' : gateway.lastHeartbeat ? '离线' : '待上线' }}
              </el-tag>
            </div>
            <div class="gateway-card-line"><span>网关编号</span><b>{{ gateway.gatewayCode }}</b></div>
            <div class="gateway-card-line"><span>绑定设备</span><b>{{ boundDeviceText(gateway) }}</b></div>
            <div class="gateway-card-line"><span>最后心跳</span><b>{{ gateway.lastHeartbeat || '尚未上报' }}</b></div>
            <div class="gateway-card-line"><span>最新数据</span><b>{{ latestMetricText(gateway) }}</b></div>
          </el-card>
        </el-col>
      </el-row>
    </section>

    <el-form :model="queryParams" ref="queryRef" :inline="true" v-show="showSearch" class="query-card">
      <el-form-item label="所属户号" prop="meterId">
        <el-select v-model="queryParams.meterId" clearable filterable style="width: 260px" placeholder="选择户号">
          <el-option v-for="m in meterOptions" :key="m.meterId" :label="meterLabel(m)" :value="m.meterId" />
        </el-select>
      </el-form-item>
      <el-form-item label="设备编码" prop="deviceCode">
        <el-input v-model="queryParams.deviceCode" clearable @keyup.enter="handleQuery" />
      </el-form-item>
      <el-form-item label="资源类型" prop="resourceType">
        <el-select v-model="queryParams.resourceType" clearable style="width: 140px">
          <el-option v-for="item in resourceOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
        <el-button icon="Refresh" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5">
        <el-button type="primary" plain icon="Plus" @click="handleAdd" v-hasPermi="['vpp:device:add']">新增设备</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button type="info" plain icon="Upload" @click="handleImport" v-hasPermi="['vpp:device:add']">导入</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button type="warning" plain icon="Download" @click="handleExport" v-hasPermi="['vpp:device:list']">导出</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button type="success" plain icon="MagicStick" :disabled="!queryParams.meterId" @click="handleSeed" v-hasPermi="['vpp:device:add']">从户号生成首条</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button type="danger" plain icon="Delete" :disabled="multiple" @click="handleDelete" v-hasPermi="['vpp:device:remove']">删除</el-button>
      </el-col>
      <el-col :span="1.5">
        <el-button @click="$router.push('/resource/meter')">返回户号</el-button>
      </el-col>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="getList" />
    </el-row>

    <el-table v-loading="loading" :data="deviceList" @selection-change="handleSelectionChange" class="data-table">
      <el-table-column type="selection" width="55" align="center" />
      <el-table-column label="设备编码" prop="deviceCode" min-width="120" />
      <el-table-column label="设备名称" prop="deviceName" min-width="120" show-overflow-tooltip />
      <el-table-column label="所属户号" min-width="140" show-overflow-tooltip>
        <template #default="scope">{{ scope.row.meterNo }} · {{ scope.row.meterName }}</template>
      </el-table-column>
      <el-table-column label="用户" prop="customerName" min-width="100" show-overflow-tooltip />
      <el-table-column label="资源类型" width="90">
        <template #default="scope">{{ resourceLabel(scope.row.resourceType) }}</template>
      </el-table-column>
      <el-table-column label="细类" width="100">
        <template #default="scope">{{ subtypeLabel(scope.row.deviceSubtype) }}</template>
      </el-table-column>
      <el-table-column label="型号" prop="deviceModel" min-width="100" show-overflow-tooltip />
      <el-table-column label="台数" prop="deviceCount" width="70" align="center" />
      <el-table-column label="额定MW" prop="ratedMw" width="90" align="center" />
      <el-table-column label="运行MW" prop="simPowerMw" width="90" align="center" />
      <el-table-column label="设定℃" prop="setpointDefault" width="80" align="center" />
      <el-table-column label="SOC%" prop="socPct" width="80" align="center" />
      <el-table-column label="运行态" width="90" align="center">
        <template #default="scope">
          <el-tag :type="scope.row.runStatus === 'CTRL' ? 'warning' : 'success'" effect="plain">
            {{ scope.row.runStatus === 'CTRL' ? '调控中' : '待机' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="可下调" prop="maxDownMw" width="90" align="center" />
      <el-table-column label="控制方式" width="90" align="center">
        <template #default="scope">{{ controlLabel(scope.row.controlMode) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="80" align="center">
        <template #default="scope">
          <el-tag :type="scope.row.status === '0' ? 'success' : 'info'">{{ scope.row.status === '0' ? '正常' : '停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="最近说明" prop="remark" min-width="140" show-overflow-tooltip />
      <el-table-column label="操作" width="150" align="center" fixed="right">
        <template #default="scope">
          <el-button link type="primary" @click="handleUpdate(scope.row)" v-hasPermi="['vpp:device:edit']">修改</el-button>
          <el-button link type="danger" @click="handleDelete(scope.row)" v-hasPermi="['vpp:device:remove']">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" @pagination="getList" />

    <el-dialog :title="title" v-model="open" width="720px" append-to-body destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
        <el-form-item label="所属户号" prop="meterId">
          <el-select v-model="form.meterId" filterable style="width: 100%" :disabled="!!form.deviceId">
            <el-option v-for="m in meterOptions" :key="m.meterId" :label="meterLabel(m)" :value="m.meterId" />
          </el-select>
        </el-form-item>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="设备编码" prop="deviceCode"><el-input v-model="form.deviceCode" maxlength="32" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="设备名称" prop="deviceName"><el-input v-model="form.deviceName" maxlength="64" /></el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="资源类型" prop="resourceType">
              <el-select v-model="form.resourceType" style="width: 100%" @change="onResourceChange">
                <el-option v-for="item in resourceOptions" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="设备细类" prop="deviceSubtype">
              <el-select v-model="form.deviceSubtype" clearable style="width: 100%">
                <el-option v-for="s in subtypeOptions" :key="s.value" :label="s.label" :value="s.value" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="设备型号"><el-input v-model="form.deviceModel" maxlength="64" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="同类台数">
              <el-input-number v-model="form.deviceCount" :min="1" :max="9999" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="控制方式" prop="controlMode">
              <el-select v-model="form.controlMode" style="width: 100%">
                <el-option label="远程可控" value="REMOTE" />
                <el-option label="现场手动" value="LOCAL" />
                <el-option label="半自动" value="SEMI" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="安装位置"><el-input v-model="form.locationNote" maxlength="100" /></el-form-item>
          </el-col>
        </el-row>

        <template v-if="form.resourceType === 'LOAD'">
          <el-row :gutter="12">
            <el-col :span="8">
              <el-form-item label="当前设定℃">
                <el-input-number v-model="form.setpointDefault" :precision="1" :min="16" :max="32" controls-position="right" style="width: 100%" />
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="下限℃">
                <el-input-number v-model="form.setpointMin" :precision="1" :min="16" :max="32" controls-position="right" style="width: 100%" />
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="上限℃">
                <el-input-number v-model="form.setpointMax" :precision="1" :min="16" :max="32" controls-position="right" style="width: 100%" />
              </el-form-item>
            </el-col>
          </el-row>
        </template>
        <template v-if="form.resourceType === 'STORAGE'">
          <el-row :gutter="12">
            <el-col :span="12">
              <el-form-item label="容量MWh">
                <el-input-number v-model="form.capacityMwh" :precision="3" :min="0" controls-position="right" style="width: 100%" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="SOC下限%">
                <el-input-number v-model="form.socMinPct" :precision="1" :min="0" :max="100" controls-position="right" style="width: 100%" />
              </el-form-item>
            </el-col>
          </el-row>
        </template>

        <el-row :gutter="12">
          <el-col :span="8">
            <el-form-item label="额定MW">
              <el-input-number v-model="form.ratedMw" :precision="3" :min="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="可上调MW">
              <el-input-number v-model="form.maxUpMw" :precision="3" :min="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="可下调MW">
              <el-input-number v-model="form.maxDownMw" :precision="3" :min="0" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="补充说明">
          <el-input v-model="form.remark" type="textarea" :rows="2" maxlength="500" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio value="0">正常</el-radio>
            <el-radio value="1">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" @click="submitForm">确定</el-button>
        <el-button @click="open = false">取消</el-button>
      </template>
    </el-dialog>

    <excel-import-dialog
      ref="importRef"
      title="设备台账导入"
      action="/vpp/device/importData"
      template-action="/vpp/device/importTemplate"
      template-file-name="device_template"
      update-support-label="是否更新已经存在的设备（按设备编码）"
      @success="getList"
    />
  </div>
</template>

<script setup name="VppDevice">
import { listDevice, getDevice, addDevice, updateDevice, delDevice, seedDeviceFromMeter } from '@/api/vpp/device'
import { listGateways } from '@/api/vpp/gateway'
import { listMeter } from '@/api/vpp/meter'
import ExcelImportDialog from '@/components/ExcelImportDialog'

const { proxy } = getCurrentInstance()
const route = useRoute()

const resourceOptions = [
  { label: '负荷资源', value: 'LOAD' },
  { label: '电源资源', value: 'PV' },
  { label: '储能资源', value: 'STORAGE' },
  { label: '聚合资源', value: 'CHARGE' }
]
const allSubtypes = [
  { value: 'AC_CENTRAL', label: '中央空调', types: ['LOAD'] },
  { value: 'AC_SPLIT', label: '分体空调', types: ['LOAD'] },
  { value: 'LIGHTING', label: '照明负荷', types: ['LOAD'] },
  { value: 'OTHER_LOAD', label: '其他负荷', types: ['LOAD'] },
  { value: 'ESS', label: '电化学储能', types: ['STORAGE'] },
  { value: 'EV_PILE', label: '充电桩', types: ['LOAD'] },
  { value: 'EV_STATION', label: '充电站', types: ['LOAD'] },
  { value: 'PV_ROOF', label: '屋顶光伏', types: ['PV'] },
  { value: 'PV_GROUND', label: '地面光伏', types: ['PV'] },
  { value: 'OTHER', label: '其他', types: ['LOAD', 'PV', 'STORAGE', 'CHARGE'] }
]

const deviceList = ref([])
const meterOptions = ref([])
const open = ref(false)
const loading = ref(true)
const showSearch = ref(true)
const ids = ref([])
const multiple = ref(true)
const total = ref(0)
const title = ref('')
const gatewayList = ref([])
const gatewayLoading = ref(false)
const gatewayError = ref('')
const onlineGatewayCount = computed(() => gatewayList.value.filter(isOnline).length)
let gatewayTimer

const data = reactive({
  form: {},
  queryParams: {
    pageNum: 1,
    pageSize: 10,
    meterId: undefined,
    deviceCode: undefined,
    resourceType: undefined
  },
  rules: {
    meterId: [{ required: true, message: '请选择户号', trigger: 'change' }],
    deviceCode: [{ required: true, message: '设备编码不能为空', trigger: 'blur' }],
    deviceName: [{ required: true, message: '设备名称不能为空', trigger: 'blur' }],
    resourceType: [{ required: true, message: '请选择资源类型', trigger: 'change' }]
  }
})
const { queryParams, form, rules } = toRefs(data)

const subtypeOptions = computed(() => {
  const t = form.value.resourceType
  return allSubtypes.filter(s => !t || s.types.includes(t))
})

function meterLabel(m) {
  return (m.meterNo || '') + ' · ' + (m.meterName || '')
}
function resourceLabel(v) { return resourceOptions.find(i => i.value === v)?.label || v }
function subtypeLabel(v) { return allSubtypes.find(i => i.value === v)?.label || v || '-' }
function controlLabel(v) {
  return ({ REMOTE: '远程', LOCAL: '手动', SEMI: '半自动' })[v] || v || '-'
}
function isDemoCard(gateway) {
  if (gateway.demo) return true
  const text = gateway.metricText || ''
  return text.includes('设定') && text.includes('运行')
}
function isOnline(gateway) {
  return !!gateway.online || isDemoCard(gateway)
}
function boundDeviceText(gateway) {
  if (!gateway.deviceCode) return '未绑定设备'
  const listed = deviceList.value.find(item => item.deviceCode === gateway.deviceCode)
  const name = gateway.deviceName || listed?.deviceName
  return name ? `${gateway.deviceCode} · ${name}` : gateway.deviceCode
}
function latestMetricText(gateway) {
  if (gateway.metricText) return gateway.metricText
  if (!gateway.metricCode || gateway.metricValue == null) return '暂无数据'
  return `${gateway.metricCode}: ${gateway.metricValue}`
}

function loadGateways() {
  if (gatewayLoading.value) return
  gatewayLoading.value = true
  listGateways().then(res => {
    gatewayList.value = res.data || []
    gatewayError.value = ''
  }).catch(() => {
    gatewayError.value = '网关数据读取失败，请确认已执行 backend/sql/vpp_gateway.sql 并启动后端'
  }).finally(() => {
    gatewayLoading.value = false
  })
}

function blankForm() {
  return {
    deviceId: undefined,
    meterId: queryParams.value.meterId,
    deviceCode: undefined,
    deviceName: undefined,
    resourceType: 'LOAD',
    deviceSubtype: 'AC_CENTRAL',
    deviceModel: undefined,
    deviceCount: 1,
    controlMode: 'REMOTE',
    setpointDefault: 26,
    setpointMin: 24,
    setpointMax: 28,
    capacityMwh: undefined,
    socMinPct: 20,
    socPct: 70,
    ratedMw: 0,
    simPowerMw: 0,
    maxUpMw: 0,
    maxDownMw: 0,
    locationNote: undefined,
    remark: undefined,
    status: '0',
    runStatus: 'IDLE'
  }
}

function getList() {
  loading.value = true
  listDevice(queryParams.value).then(res => {
    deviceList.value = res.rows || []
    total.value = res.total || 0
  }).catch(() => {
    // 请求失败时兜底，避免列表残留旧数据
    deviceList.value = []
    total.value = 0
  }).finally(() => {
    loading.value = false
  })
}

function loadMeters() {
  listMeter({ pageNum: 1, pageSize: 500, status: '0' }).then(res => {
    meterOptions.value = res.rows || []
  })
}

function onResourceChange(v) {
  const opts = allSubtypes.filter(s => s.types.includes(v))
  if (opts.length && !opts.some(o => o.value === form.value.deviceSubtype)) {
    form.value.deviceSubtype = opts[0].value
  }
}

function handleQuery() { queryParams.value.pageNum = 1; getList() }
function resetQuery() {
  proxy.resetForm('queryRef')
  const mid = route.query.meterId
  if (mid) queryParams.value.meterId = Number(mid)
  handleQuery()
}
function handleSelectionChange(selection) {
  ids.value = selection.map(i => i.deviceId)
  multiple.value = !selection.length
}
function handleAdd() {
  form.value = blankForm()
  open.value = true
  title.value = '新增设备'
}
function handleUpdate(row) {
  getDevice(row.deviceId).then(res => {
    form.value = { ...blankForm(), ...res.data }
    open.value = true
    title.value = '修改设备'
  })
}
function submitForm() {
  proxy.$refs['formRef'].validate(valid => {
    if (!valid) return
    const req = form.value.deviceId ? updateDevice(form.value) : addDevice(form.value)
    req.then(() => {
      proxy.$modal.msgSuccess('操作成功')
      open.value = false
      getList()
    })
  })
}
function handleDelete(row) {
  const deviceIds = row.deviceId || ids.value
  proxy.$modal.confirm('是否确认删除所选设备？').then(() => delDevice(deviceIds)).then(() => {
    getList()
    proxy.$modal.msgSuccess('删除成功')
  }).catch(() => {})
}
function handleImport() {
  proxy.$refs['importRef'].open()
}
function handleExport() {
  proxy.download('vpp/device/export', { ...queryParams.value }, `device_${new Date().getTime()}.xlsx`)
}
function handleSeed() {
  if (!queryParams.value.meterId) return
  seedDeviceFromMeter(queryParams.value.meterId).then(res => {
    proxy.$modal.msgSuccess(res.msg || '完成')
    getList()
  })
}

const mid = route.query.meterId
if (mid) queryParams.value.meterId = Number(mid)
loadMeters()
getList()
loadGateways()
onMounted(() => {
  gatewayTimer = window.setInterval(() => {
    // 失败后继续重试（loadGateways 内部有防重入与错误兜底），成功即自动清除错误提示
    loadGateways()
  }, 10000)
})
onBeforeUnmount(() => {
  if (gatewayTimer) window.clearInterval(gatewayTimer)
})
</script>

<style scoped>
.gateway-overview {
  margin-bottom: 18px;
  padding: 16px;
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-light);
  border-radius: 8px;
}
.gateway-overview-header,
.gateway-card-title,
.gateway-card-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.gateway-overview-header {
  margin-bottom: 12px;
}
.gateway-overview-header h4 {
  margin: 0 0 4px;
  font-size: 16px;
}
.gateway-overview-header p {
  margin: 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.gateway-card {
  margin-bottom: 12px;
}
.gateway-card-title {
  margin-bottom: 10px;
}
.gateway-card-line {
  padding: 4px 0;
  font-size: 13px;
}
.gateway-card-line span {
  color: var(--el-text-color-secondary);
  flex-shrink: 0;
}
.gateway-card-line b {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-weight: 500;
}
</style>
