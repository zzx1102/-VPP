<template>
<!-- VPP-MODULE: 调控知识库：维护空调/储能/充电等调控经验条目 -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>调控知识库</h3>
        <p>沉淀企业侧设备如何响应电网削峰的经验（空调调温、储能放电、有序充电等），供服务助手问答与规则建议检索。</p>
      </div>
    </div>

    <el-form :model="queryParams" :inline="true" class="query-card">
      <el-form-item label="标题">
        <el-input v-model="queryParams.title" clearable @keyup.enter="handleQuery" />
      </el-form-item>
      <el-form-item label="资源类型">
        <el-select v-model="queryParams.resourceType" clearable style="width: 140px">
          <el-option v-for="t in typeOptions" :key="t.v" :label="t.l" :value="t.v" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
        <el-button type="primary" plain icon="Plus" @click="handleAdd">新增条目</el-button>
        <el-button type="success" plain @click="$router.push('/ai/chat')">打开服务助手</el-button>
        <el-button plain @click="$router.push('/ai/advice')">调控规则建议</el-button>
      </el-form-item>
    </el-form>

    <el-table v-loading="loading" :data="list" class="data-table">
      <el-table-column label="标题" prop="title" min-width="160" />
      <el-table-column label="资源" prop="resourceType" width="100" align="center">
        <template #default="scope">{{ typeLabel(scope.row.resourceType) }}</template>
      </el-table-column>
      <el-table-column label="动作码" prop="actionCode" width="130" />
      <el-table-column label="摘要" prop="summary" min-width="200" show-overflow-tooltip />
      <el-table-column label="优先级" prop="priority" width="80" align="center" />
      <el-table-column label="状态" width="90" align="center">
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
    <pagination v-show="total > 0" :total="total" v-model:page="queryParams.pageNum" v-model:limit="queryParams.pageSize" @pagination="getList" />

    <el-dialog :title="form.articleId ? '编辑知识条目' : '新增知识条目'" v-model="open" width="720px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="标题" prop="title"><el-input v-model="form.title" maxlength="100" /></el-form-item>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="资源类型" prop="resourceType">
              <el-select v-model="form.resourceType" style="width:100%">
                <el-option v-for="t in typeOptions" :key="t.v" :label="t.l" :value="t.v" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="场景" prop="scenario">
              <el-select v-model="form.scenario" style="width:100%">
                <el-option label="削峰下调" value="PEAK_DOWN" />
                <el-option label="填谷上调" value="VALLEY_UP" />
                <el-option label="紧急" value="EMERGENCY" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="动作码"><el-input v-model="form.actionCode" placeholder="如 AC_TEMP / ESS_DISCHARGE" /></el-form-item>
        <el-form-item label="关键词"><el-input v-model="form.keywords" placeholder="逗号分隔" /></el-form-item>
        <el-form-item label="参数提示"><el-input v-model="form.paramHint" placeholder="如 deltaTempC=1~3" /></el-form-item>
        <el-form-item label="摘要" prop="summary"><el-input v-model="form.summary" maxlength="255" /></el-form-item>
        <el-form-item label="正文" prop="content"><el-input v-model="form.content" type="textarea" :rows="6" /></el-form-item>
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="优先级"><el-input-number v-model="form.priority" :min="1" :max="999" /></el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态">
              <el-radio-group v-model="form.status">
                <el-radio value="0">启用</el-radio>
                <el-radio value="1">停用</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
        <el-button @click="open = false">取消</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup name="VppKbIndex">
/** 调控知识库：维护空调/储能/充电等调控经验条目 */
import { listKb, addKb, updateKb, delKb } from '@/api/vpp/kb'

const { proxy } = getCurrentInstance()
const loading = ref(false)
const saving = ref(false)
const open = ref(false)
const list = ref([])
const total = ref(0)
const formRef = ref()
const queryParams = reactive({ pageNum: 1, pageSize: 10, title: undefined, resourceType: undefined })
const form = reactive({})
const typeOptions = [
  { v: 'ALL', l: '通用' },
  { v: 'LOAD', l: '负荷' },
  { v: 'STORAGE', l: '储能' },
  { v: 'PV', l: '光伏' },
  { v: 'CHARGE', l: '充电' }
]
const rules = {
  title: [{ required: true, message: '必填', trigger: 'blur' }],
  resourceType: [{ required: true, message: '必选', trigger: 'change' }],
  summary: [{ required: true, message: '必填', trigger: 'blur' }],
  content: [{ required: true, message: '必填', trigger: 'blur' }]
}

function typeLabel(v) {
  return typeOptions.find(t => t.v === v)?.l || v
}

function getList() {
  loading.value = true
  listKb(queryParams).then(res => {
    list.value = res.rows || []
    total.value = res.total || 0
  }).finally(() => { loading.value = false })
}

function handleQuery() {
  queryParams.pageNum = 1
  getList()
}

function resetForm() {
  Object.assign(form, {
    articleId: undefined,
    title: '',
    resourceType: 'LOAD',
    scenario: 'PEAK_DOWN',
    keywords: '',
    summary: '',
    content: '',
    actionCode: '',
    paramHint: '',
    priority: 50,
    status: '0'
  })
}

function handleAdd() {
  resetForm()
  open.value = true
}

function handleEdit(row) {
  Object.assign(form, { ...row })
  open.value = true
}

function submit() {
  formRef.value.validate(valid => {
    if (!valid) return
    saving.value = true
    const req = form.articleId ? updateKb({ ...form }) : addKb({ ...form })
    req.then(() => {
      proxy.$modal.msgSuccess('已保存')
      open.value = false
      getList()
    }).finally(() => { saving.value = false })
  })
}

function handleDelete(row) {
  proxy.$modal.confirm('确认删除该知识条目？').then(() => delKb(row.articleId)).then(() => {
    proxy.$modal.msgSuccess('已删除')
    getList()
  }).catch(() => {})
}

getList()
</script>
