<template>
<!-- VPP-MODULE: 聚合用户：维护参与方档案（编码/联系人） -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>聚合用户</h3>
        <p>维护虚拟电厂签约电力用户档案，作为负荷、申报与调控的主数据。</p>
      </div>
    </div>

    <el-form :model="queryParams" ref="queryRef" :inline="true" v-show="showSearch" class="query-card">
      <el-form-item label="用户编号" prop="customerCode">
        <el-input v-model="queryParams.customerCode" placeholder="编号" clearable @keyup.enter="handleQuery" />
      </el-form-item>
      <el-form-item label="用户名称" prop="customerName">
        <el-input v-model="queryParams.customerName" placeholder="名称" clearable @keyup.enter="handleQuery" />
      </el-form-item>
      <el-form-item label="状态" prop="status">
        <el-select v-model="queryParams.status" clearable style="width: 120px">
          <el-option label="正常" value="0" />
          <el-option label="停用" value="1" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
        <el-button icon="Refresh" @click="resetQuery">重置</el-button>
      </el-form-item>
    </el-form>

    <el-row :gutter="10" class="mb8">
      <el-col :span="1.5"><el-button type="primary" plain icon="Plus" @click="handleAdd" v-hasPermi="['vpp:customer:add']">新增</el-button></el-col>
      <el-col :span="1.5"><el-button type="danger" plain icon="Delete" :disabled="multiple" @click="handleDelete" v-hasPermi="['vpp:customer:remove']">删除</el-button></el-col>
      <right-toolbar v-model:showSearch="showSearch" @queryTable="getList" />
    </el-row>

    <el-table v-loading="loading" :data="customerList" @selection-change="handleSelectionChange" class="data-table">
      <el-table-column type="selection" width="55" align="center" />
      <el-table-column label="用户编号" prop="customerCode" min-width="120" />
      <el-table-column label="用户名称" prop="customerName" min-width="140" :show-overflow-tooltip="true" />
      <el-table-column label="联系人" prop="contactName" width="100" />
      <el-table-column label="联系电话" prop="contactPhone" width="120" />
      <el-table-column label="户号数" prop="meterCount" width="80" align="center" />
      <el-table-column label="聚合容量(MW)" prop="aggregateMw" width="120" align="center" />
      <el-table-column label="状态" prop="status" width="90" align="center">
        <template #default="scope">
          <el-tag :type="scope.row.status === '0' ? 'success' : 'info'">{{ scope.row.status === '0' ? '正常' : '停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="220" align="center">
        <template #default="scope">
          <el-button link type="success" @click="goMeters(scope.row)" v-hasPermi="['vpp:meter:list']">户号</el-button>
          <el-button link type="primary" icon="Edit" @click="handleUpdate(scope.row)" v-hasPermi="['vpp:customer:edit']">修改</el-button>
          <el-button link type="primary" icon="Delete" @click="handleDelete(scope.row)" v-hasPermi="['vpp:customer:remove']">删除</el-button>
        </template>
      </el-table-column>
    </el-table>
    <pagination v-show="total > 0" :total="total" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" @pagination="getList" />

    <el-dialog :title="title" v-model="open" width="560px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="用户编号" prop="customerCode"><el-input v-model="form.customerCode" maxlength="32" /></el-form-item>
        <el-form-item label="用户名称" prop="customerName"><el-input v-model="form.customerName" maxlength="50" /></el-form-item>
        <el-form-item label="联系人" prop="contactName"><el-input v-model="form.contactName" maxlength="20" /></el-form-item>
        <el-form-item label="联系电话" prop="contactPhone"><el-input v-model="form.contactPhone" maxlength="11" /></el-form-item>
        <el-form-item label="组织编码" prop="orgCode"><el-input v-model="form.orgCode" maxlength="32" /></el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status"><el-radio value="0">正常</el-radio><el-radio value="1">停用</el-radio></el-radio-group>
        </el-form-item>
        <el-form-item label="备注" prop="remark"><el-input v-model="form.remark" type="textarea" maxlength="200" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" @click="submitForm">确定</el-button>
        <el-button @click="cancel">取消</el-button>
      </template>
    </el-dialog>
  </div>
</template>


/** 聚合用户：维护参与方档案（编码/联系人） */
<script setup name="VppCustomer">
import { listCustomer, getCustomer, addCustomer, updateCustomer, delCustomer } from '@/api/vpp/customer'
const { proxy } = getCurrentInstance()
const customerList = ref([])
const open = ref(false)
const loading = ref(true)
const showSearch = ref(true)
const ids = ref([])
const multiple = ref(true)
const total = ref(0)
const title = ref('')
const data = reactive({
  form: {},
  queryParams: { pageNum: 1, pageSize: 10, customerCode: undefined, customerName: undefined, status: undefined },
  rules: {
    customerCode: [{ required: true, message: '用户编号不能为空', trigger: 'blur' }],
    customerName: [{ required: true, message: '用户名称不能为空', trigger: 'blur' }]
  }
})
const { queryParams, form, rules } = toRefs(data)
function getList() {
  loading.value = true
  listCustomer(queryParams.value).then(res => { customerList.value = res.rows; total.value = res.total; loading.value = false })
}
function cancel() { open.value = false; reset() }
function reset() {
  form.value = { customerId: undefined, customerCode: undefined, customerName: undefined, contactName: undefined, contactPhone: undefined, orgCode: undefined, status: '0', remark: undefined }
  proxy.resetForm('formRef')
}
function handleQuery() { queryParams.value.pageNum = 1; getList() }
function resetQuery() { proxy.resetForm('queryRef'); handleQuery() }
function handleSelectionChange(selection) { ids.value = selection.map(i => i.customerId); multiple.value = !selection.length }
function handleAdd() { reset(); open.value = true; title.value = '新增聚合用户' }
function handleUpdate(row) {
  reset()
  getCustomer(row.customerId).then(res => { form.value = res.data; open.value = true; title.value = '修改聚合用户' })
}
function submitForm() {
  proxy.$refs['formRef'].validate(valid => {
    if (!valid) return
    const req = form.value.customerId ? updateCustomer(form.value) : addCustomer(form.value)
    req.then(() => { proxy.$modal.msgSuccess('操作成功'); open.value = false; getList() })
  })
}
function handleDelete(row) {
  const customerIds = row.customerId || ids.value
  proxy.$modal.confirm('是否确认删除？').then(() => delCustomer(customerIds)).then(() => { getList(); proxy.$modal.msgSuccess('删除成功') }).catch(() => {})
}
function goMeters(row) {
  proxy.$router.push({ path: '/resource/meter', query: { customerId: row.customerId } })
}
getList()
</script>

