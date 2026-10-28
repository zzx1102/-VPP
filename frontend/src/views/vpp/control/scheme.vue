<template>
<!-- VPP-MODULE: 调控方案库：维护分摊模式（均衡/工业优先等） -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>调控方案库</h3>
        <p>既有削峰分摊策略。电网需求编制时按方案模式将目标容量分摊到户号。</p>
      </div>
    </div>

    <el-form :model="queryParams" :inline="true" class="query-card">
      <el-form-item label="方案名称">
        <el-input v-model="queryParams.schemeName" clearable @keyup.enter="handleQuery" />
      </el-form-item>
      <el-form-item label="分摊模式">
        <el-select v-model="queryParams.allocMode" clearable style="width: 180px">
          <el-option v-for="o in modeOptions" :key="o.v" :label="o.l" :value="o.v" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
        <el-button type="primary" plain icon="Plus" @click="handleAdd">新增方案</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="list" class="data-table">
      <el-table-column label="方案编码" prop="schemeCode" min-width="140" />
      <el-table-column label="方案名称" prop="schemeName" min-width="160" />
      <el-table-column label="分摊模式" prop="allocMode" width="150" align="center">
        <template #default="scope">{{ modeLabel(scope.row.allocMode) }}</template>
      </el-table-column>
      <el-table-column label="说明" prop="description" min-width="240" show-overflow-tooltip />
      <el-table-column label="状态" prop="status" width="90" align="center">
        <template #default="scope">
          <el-tag :type="scope.row.status === '0' ? 'success' : 'info'" size="small">
            {{ scope.row.status === '0' ? '启用' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="140" align="center" fixed="right">
        <template #default="scope">
          <el-button link type="primary" @click="handleEdit(scope.row)">编辑</el-button>
          <el-button link type="danger" @click="handleDelete(scope.row)">删除</el-button>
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

    <el-dialog :title="form.schemeId ? '编辑方案' : '新增方案'" v-model="open" width="560px" append-to-body destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="方案编码" prop="schemeCode">
          <el-input
            v-model="form.schemeCode"
            maxlength="32"
            :disabled="!!form.schemeId"
            :placeholder="form.schemeId ? '' : '可留空，系统自动生成'"
          />
        </el-form-item>
        <el-form-item label="方案名称" prop="schemeName">
          <el-input v-model="form.schemeName" maxlength="64" placeholder="如：商场晚高峰削峰方案" />
        </el-form-item>
        <el-form-item label="分摊模式" prop="allocMode">
          <el-select v-model="form.allocMode" style="width: 100%">
            <el-option v-for="o in modeOptions" :key="o.v" :label="o.l" :value="o.v" />
          </el-select>
        </el-form-item>
        <el-form-item label="说明" prop="description">
          <el-input v-model="form.description" type="textarea" :rows="3" maxlength="255" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio value="0">启用</el-radio>
            <el-radio value="1">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
        <el-button @click="open = false">取消</el-button>
      </template>
    </el-dialog>
  </div>
</template>


/** 调控方案库：维护分摊模式（均衡/工业优先等） */
<script setup name="VppControlScheme">
import { listScheme, updateScheme, addScheme, delScheme } from '@/api/vpp/gov'

const { proxy } = getCurrentInstance()
const loading = ref(false)
const saving = ref(false)
const open = ref(false)
const list = ref([])
const total = ref(0)
const formRef = ref()
const queryParams = reactive({ pageNum: 1, pageSize: 10, schemeName: undefined, allocMode: undefined })
const form = ref({})
const modeOptions = [
  { v: 'BALANCED', l: '均衡分摊' },
  { v: 'INDUSTRY_FIRST', l: '工业优先' },
  { v: 'STORAGE_FIRST', l: '储能优先' },
  { v: 'CHARGE_FIRST', l: '充电优先' },
  { v: 'PRICE_WEIGHT', l: '按电价加权' },
  { v: 'CONSUME_FIRST', l: '消纳优先' },
  { v: 'AI_PPO', l: 'AI强化学习分摊' }
]
const rules = {
  schemeName: [{ required: true, message: '必填', trigger: 'blur' }],
  allocMode: [{ required: true, message: '必选', trigger: 'change' }]
}

function modeLabel(v) {
  return modeOptions.find(o => o.v === v)?.l || v
}

function getList() {
  loading.value = true
  listScheme(queryParams).then(res => {
    list.value = res.rows || []
    total.value = res.total || 0
  }).finally(() => { loading.value = false })
}

function handleQuery() {
  queryParams.pageNum = 1
  getList()
}

function handleDelete(row) {
  proxy.$modal.confirm(`确认删除方案「${row.schemeName}」？`).then(() => {
    return delScheme(row.schemeId)
  }).then(() => {
    proxy.$modal.msgSuccess('已删除')
    getList()
  }).catch(() => {})
}

function handleAdd() {
  form.value = {
    schemeId: undefined,
    schemeCode: undefined,
    schemeName: undefined,
    allocMode: 'BALANCED',
    description: '',
    status: '0'
  }
  open.value = true
  nextTick(() => formRef.value?.clearValidate())
}

function handleEdit(row) {
  form.value = { ...row }
  open.value = true
  nextTick(() => formRef.value?.clearValidate())
}

function submit() {
  formRef.value.validate(valid => {
    if (!valid) return
    saving.value = true
    const req = form.value.schemeId ? updateScheme(form.value) : addScheme(form.value)
    req.then(() => {
      proxy.$modal.msgSuccess('已保存')
      open.value = false
      getList()
    }).finally(() => { saving.value = false })
  })
}

getList()
</script>
