<template>
<!-- VPP-MODULE: 户号资源：维护可调资源、设备明细及容量上下限 -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>户号资源</h3>
        <p>户号是调控分摊单元。一户多设备请到「设备台账」维护；本页可保留汇总字段，或从户号一键生成首条设备。</p>
      </div>
    </div>

    <el-form :model="queryParams" ref="queryRef" :inline="true" v-show="showSearch" class="query-card">
      <el-form-item label="所属用户" prop="customerId">
        <el-select v-model="queryParams.customerId" clearable filterable style="width: 200px">
          <el-option v-for="c in customerOptions" :key="c.customerId" :label="c.customerName" :value="c.customerId" />
        </el-select>
      </el-form-item>
      <el-form-item label="户号编码" prop="meterNo">
        <el-input v-model="queryParams.meterNo" clearable @keyup.enter="handleQuery" />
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
      <el-col :span="1.5"><el-button type="primary" plain icon="Plus" @click="handleAdd" v-hasPermi="['vpp:meter:add']">新增</el-button></el-col>
      <el-col :span="1.5"><el-button type="info" plain icon="Upload" @click="handleImport" v-hasPermi="['vpp:meter:add']">导入</el-button></el-col>
      <el-col :span="1.5"><el-button type="warning" plain icon="Download" @click="handleExport" v-hasPermi="['vpp:meter:list']">导出</el-button></el-col>
      <el-col :span="1.5"><el-button type="danger" plain icon="Delete" :disabled="multiple" @click="handleDelete" v-hasPermi="['vpp:meter:remove']">删除</el-button></el-col>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="getList" />
    </el-row>

    <el-table v-loading="loading" :data="meterList" @selection-change="handleSelectionChange" class="data-table">
      <el-table-column type="selection" width="55" align="center" />
      <el-table-column label="户号编码" prop="meterNo" min-width="110" />
      <el-table-column label="户号名称" prop="meterName" min-width="110" />
      <el-table-column label="所属用户" prop="customerName" min-width="100" />
      <el-table-column label="资源类型" prop="resourceType" width="100">
        <template #default="scope">{{ resourceLabel(scope.row.resourceType) }}</template>
      </el-table-column>
      <el-table-column label="设备细类" prop="deviceSubtype" width="110">
        <template #default="scope">{{ subtypeLabel(scope.row.deviceSubtype) }}</template>
      </el-table-column>
      <el-table-column label="台数" prop="deviceCount" width="70" align="center" />
      <el-table-column label="控制方式" prop="controlMode" width="90" align="center">
        <template #default="scope">{{ controlLabel(scope.row.controlMode) }}</template>
      </el-table-column>
      <el-table-column label="设定值" width="100" align="center">
        <template #default="scope">
          <span v-if="scope.row.setpointDefault != null">{{ scope.row.setpointDefault }}℃</span>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="额定功率" prop="ratedMw" width="90" align="center" />
      <el-table-column label="最大可下调" prop="maxDownMw" width="100" align="center" />
      <el-table-column label="状态" prop="status" width="80" align="center">
        <template #default="scope">
          <el-tag :type="scope.row.status === '0' ? 'success' : 'info'">{{ scope.row.status === '0' ? '正常' : '停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="220" align="center" fixed="right">
        <template #default="scope">
          <el-button link type="success" @click="goDevices(scope.row)" v-hasPermi="['vpp:device:list']">设备</el-button>
          <el-button link type="primary" icon="Edit" @click="handleUpdate(scope.row)" v-hasPermi="['vpp:meter:edit']">修改</el-button>
          <el-button link type="primary" icon="Delete" @click="handleDelete(scope.row)" v-hasPermi="['vpp:meter:remove']">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" @pagination="getList" />

    <el-dialog :title="title" v-model="open" width="760px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="120px">
        <el-divider content-position="left">基本信息</el-divider>
        <el-form-item label="所属用户" prop="customerId">
          <el-select v-model="form.customerId" filterable style="width: 100%">
            <el-option v-for="c in customerOptions" :key="c.customerId" :label="c.customerName" :value="c.customerId" />
          </el-select>
        </el-form-item>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="户号编码" prop="meterNo"><el-input v-model="form.meterNo" maxlength="32" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="户号名称" prop="meterName"><el-input v-model="form.meterName" maxlength="32" /></el-form-item>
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
            <el-form-item label="响应级别" prop="responseLevel">
              <el-select v-model="form.responseLevel" style="width: 100%">
                <el-option label="日前" value="DAY_AHEAD" />
                <el-option label="日内" value="INTRA_DAY" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>

        <el-divider content-position="left">设备明细（供调控建议）</el-divider>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="设备细类" prop="deviceSubtype">
              <el-select v-model="form.deviceSubtype" clearable style="width: 100%" placeholder="按资源选择细类">
                <el-option v-for="s in subtypeOptions" :key="s.value" :label="s.label" :value="s.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="设备型号" prop="deviceModel">
              <el-input v-model="form.deviceModel" maxlength="64" placeholder="如 VRF-800 / 充电桩 60kW" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="设备台数" prop="deviceCount">
              <el-input-number v-model="form.deviceCount" :min="1" :max="9999" controls-position="right" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="控制方式" prop="controlMode">
              <el-select v-model="form.controlMode" style="width: 100%">
                <el-option label="远程可控" value="REMOTE" />
                <el-option label="现场手动" value="LOCAL" />
                <el-option label="半自动" value="SEMI" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="安装位置">
          <el-input v-model="form.locationNote" maxlength="100" placeholder="如：主楼3-5层办公区 / 地下室储能仓" />
        </el-form-item>

        <template v-if="form.resourceType === 'LOAD'">
          <el-row :gutter="12">
            <el-col :span="8">
              <el-form-item label="当前设定℃">
                <el-input-number v-model="form.setpointDefault" :precision="1" :min="16" :max="32" controls-position="right" style="width: 100%" />
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="可调下限℃">
                <el-input-number v-model="form.setpointMin" :precision="1" :min="16" :max="32" controls-position="right" style="width: 100%" />
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="可调上限℃">
                <el-input-number v-model="form.setpointMax" :precision="1" :min="16" :max="32" controls-position="right" style="width: 100%" />
              </el-form-item>
            </el-col>
          </el-row>
        </template>

        <template v-if="form.resourceType === 'STORAGE'">
          <el-row :gutter="12">
            <el-col :span="12">
              <el-form-item label="储能容量MWh">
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

        <el-form-item label="补充说明">
          <el-input v-model="form.deviceDetail" type="textarea" :rows="2" maxlength="500" placeholder="舒适度约束、不可控区域、值班联系方式等" />
        </el-form-item>

        <el-divider content-position="left">容量与地址</el-divider>
        <el-row :gutter="12">
          <el-col :span="12"><el-form-item label="额定功率MW" prop="ratedMw"><el-input-number v-model="form.ratedMw" :precision="3" :min="0" controls-position="right" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="聚合容量MW" prop="aggregateMw"><el-input-number v-model="form.aggregateMw" :precision="3" :min="0" controls-position="right" style="width: 100%" /></el-form-item></el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12"><el-form-item label="最大可上调" prop="maxUpMw"><el-input-number v-model="form.maxUpMw" :precision="3" :min="0" controls-position="right" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="最大可下调" prop="maxDownMw"><el-input-number v-model="form.maxDownMw" :precision="3" :min="0" controls-position="right" style="width: 100%" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="地址" prop="address"><el-input v-model="form.address" maxlength="100" /></el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status"><el-radio value="0">正常</el-radio><el-radio value="1">停用</el-radio></el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" @click="submitForm">确定</el-button>
        <el-button @click="cancel">取消</el-button>
      </template>
    </el-dialog>

    <excel-import-dialog
      ref="importRef"
      title="户号资源导入"
      action="/vpp/meter/importData"
      template-action="/vpp/meter/importTemplate"
      template-file-name="meter_template"
      update-support-label="是否更新已经存在的户号（按户号编码）"
      @success="getList"
    />
  </div>
</template>

<script setup name="VppMeter">
/** 户号资源：维护可调资源、设备明细及容量上下限；支持 Excel 导入导出 */
import { listMeter, getMeter, addMeter, updateMeter, delMeter } from '@/api/vpp/meter'
import { customerOptions as fetchCustomers } from '@/api/vpp/customer'
import ExcelImportDialog from '@/components/ExcelImportDialog'
const { proxy } = getCurrentInstance()
const resourceOptions = [
  { label: '负荷资源', value: 'LOAD' },
  { label: '电源资源', value: 'PV' },
  { label: '储能资源', value: 'STORAGE' },
  { label: '复合聚合', value: 'CHARGE' }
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
const meterList = ref([])
const customerOptions = ref([])
const open = ref(false)
const loading = ref(true)
const showSearch = ref(true)
const ids = ref([])
const multiple = ref(true)
const total = ref(0)
const title = ref('')
const data = reactive({
  form: {},
  queryParams: { pageNum: 1, pageSize: 10, customerId: undefined, meterNo: undefined, resourceType: undefined },
  rules: {
    customerId: [{ required: true, message: '请选择用户', trigger: 'change' }],
    meterNo: [{ required: true, message: '户号编码不能为空', trigger: 'blur' }],
    meterName: [{ required: true, message: '户号名称不能为空', trigger: 'blur' }],
    resourceType: [{ required: true, message: '请选择资源类型', trigger: 'change' }]
  }
})
const { queryParams, form, rules } = toRefs(data)

const subtypeOptions = computed(() => {
  const t = form.value.resourceType
  return allSubtypes.filter(s => !t || s.types.includes(t))
})

function resourceLabel(v) { return resourceOptions.find(i => i.value === v)?.label || v }
function subtypeLabel(v) { return allSubtypes.find(i => i.value === v)?.label || v || '-' }
function controlLabel(v) {
  return ({ REMOTE: '远程', LOCAL: '手动', SEMI: '半自动' })[v] || v || '-'
}
function getList() {
  loading.value = true
  listMeter(queryParams.value).then(res => { meterList.value = res.rows; total.value = res.total; loading.value = false })
}
function loadCustomers() { fetchCustomers().then(res => { customerOptions.value = res.data || [] }) }
function cancel() { open.value = false; reset() }
function blankForm() {
  return {
    meterId: undefined,
    customerId: undefined,
    meterNo: undefined,
    meterName: undefined,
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
    locationNote: undefined,
    deviceDetail: undefined,
    ratedMw: 0,
    aggregateMw: 0,
    maxUpMw: 0,
    maxDownMw: 0,
    responseLevel: 'DAY_AHEAD',
    address: undefined,
    status: '0'
  }
}
function reset() {
  form.value = blankForm()
  proxy.resetForm('formRef')
}
function onResourceChange(v) {
  const opts = allSubtypes.filter(s => s.types.includes(v))
  if (opts.length && !opts.some(o => o.value === form.value.deviceSubtype)) {
    form.value.deviceSubtype = opts[0].value
  }
  if (v === 'LOAD' && form.value.setpointDefault == null) {
    form.value.setpointDefault = 26
    form.value.setpointMin = 24
    form.value.setpointMax = 28
  }
  if (v === 'STORAGE' && form.value.socMinPct == null) {
    form.value.socMinPct = 20
  }
}
function handleQuery() { queryParams.value.pageNum = 1; getList() }
function resetQuery() { proxy.resetForm('queryRef'); handleQuery() }
function handleSelectionChange(selection) { ids.value = selection.map(i => i.meterId); multiple.value = !selection.length }
function handleAdd() { reset(); open.value = true; title.value = '新增户号' }
function handleUpdate(row) {
  reset()
  getMeter(row.meterId).then(res => { form.value = { ...blankForm(), ...res.data }; open.value = true; title.value = '修改户号' })
}
function submitForm() {
  proxy.$refs['formRef'].validate(valid => {
    if (!valid) return
    const req = form.value.meterId ? updateMeter(form.value) : addMeter(form.value)
    req.then(() => { proxy.$modal.msgSuccess('操作成功'); open.value = false; getList() })
  })
}
function handleDelete(row) {
  const meterIds = row.meterId || ids.value
  proxy.$modal.confirm('是否确认删除？').then(() => delMeter(meterIds)).then(() => { getList(); proxy.$modal.msgSuccess('删除成功') }).catch(() => {})
}
function handleImport() {
  proxy.$refs['importRef'].open()
}
function handleExport() {
  proxy.download('vpp/meter/export', { ...queryParams.value }, `meter_${new Date().getTime()}.xlsx`)
}
function goDevices(row) {
  proxy.$router.push({ path: '/resource/device', query: { meterId: row.meterId } })
}
loadCustomers()
getList()
</script>
