<template>
<!-- VPP-MODULE: 服务助手：运维问答 + DeepSeek 起草调控方案 -->
  <div class="app-container vpp-page chat-page">
    <div class="page-hero">
      <div>
        <h3>服务助手</h3>
        <p>运维问答由 DeepSeek 按问题作答，可沉淀经验到调控知识库；也可描述电网需求与资源情况起草调控方案。</p>
      </div>
    </div>

    <el-alert
      :title="mode === 'scheme'
        ? '方案模式：说明电网削峰需求、商场/楼宇空调储能充电等情况，AI 生成分摊方案草稿，浏览后点确认入库。'
        : '问答模式：按问题调用 DeepSeek 作答；有可复用经验时自动写入「调控与电价知识库」。设备参数模板请用「调控规则建议」。'"
      type="info"
      show-icon
      :closable="false"
      style="margin-bottom: 12px"
    />

    <div class="chat-layout">
      <div class="chat-main">
        <div ref="scrollRef" class="msg-list">
          <div v-for="(m, i) in messages" :key="i" class="msg" :class="m.role">
            <div class="bubble">
              <pre class="text">{{ m.text }}</pre>
              <div v-if="m.schemeDraft" class="scheme-card">
                <div class="scheme-title">调控方案草稿（可改）</div>
                <el-form label-width="88px" size="small" class="scheme-form">
                  <el-form-item label="方案名称">
                    <el-input v-model="m.schemeDraft.schemeName" maxlength="64" />
                  </el-form-item>
                  <el-form-item label="分摊模式">
                    <el-select v-model="m.schemeDraft.allocMode" style="width: 100%">
                      <el-option v-for="o in modeOptions" :key="o.v" :label="o.l" :value="o.v" />
                    </el-select>
                  </el-form-item>
                  <el-form-item label="方案说明">
                    <el-input v-model="m.schemeDraft.description" type="textarea" :rows="3" maxlength="255" />
                  </el-form-item>
                </el-form>
                <div class="scheme-actions">
                  <el-button type="primary" size="small" :loading="confirming === i" @click="confirmDraft(m, i)">确认入库方案库</el-button>
                  <el-button size="small" @click="$router.push('/control/scheme')">打开方案库</el-button>
                </div>
              </div>
              <div v-if="m.kbSaved" class="kb-saved">
                <el-tag type="success" size="small" effect="plain">已写入知识库</el-tag>
                <span class="kb-title">{{ m.kbTitle || '' }}</span>
                <el-button link type="primary" size="small" @click="$router.push('/ai/kb')">去查看</el-button>
              </div>
              <div v-if="m.sources && m.sources.length" class="sources">
                <span class="src-label">依据</span>
                <el-tag
                  v-for="(s, si) in m.sources"
                  :key="si"
                  size="small"
                  effect="plain"
                  class="src-tag"
                >{{ sourceLabel(s) }}</el-tag>
              </div>
            </div>
          </div>
        </div>

        <div class="composer">
          <div class="mode-row">
            <el-radio-group v-model="mode" size="small">
              <el-radio-button value="qa">运维问答</el-radio-button>
              <el-radio-button value="scheme">生成调控方案</el-radio-button>
            </el-radio-group>
          </div>
          <el-input
            v-model="input"
            type="textarea"
            :rows="3"
            maxlength="2000"
            show-word-limit
            :placeholder="mode === 'scheme'
              ? '例如：今晚 18-21 点电网要求下调 0.8MW；某商场中央空调可调温、地下车库充电桩可限功率，优先保餐饮与电梯……'
              : '例如：中央空调削峰时温度怎么调？储能参与下调要注意什么？'"
            @keydown.enter.exact.prevent="send"
          />
          <div class="composer-actions">
            <el-button @click="resetChat">清空</el-button>
            <el-button type="primary" :loading="loading" :disabled="!input.trim()" @click="send">
              {{ mode === 'scheme' ? '生成方案草稿' : '发送' }}
            </el-button>
          </div>
        </div>
      </div>

      <aside class="chat-side">
        <h4>{{ mode === 'scheme' ? '场景示例' : '快捷提问' }}</h4>
        <el-button
          v-for="(q, qi) in (mode === 'scheme' ? schemeAsks : quickAsks)"
          :key="qi"
          class="quick-btn"
          @click="ask(q)"
        >{{ q }}</el-button>
        <el-divider />
        <el-button text type="primary" @click="$router.push('/ai/kb')">维护知识库</el-button>
        <el-button text type="primary" @click="$router.push('/ai/advice')">调控规则建议</el-button>
        <el-button text type="primary" @click="$router.push('/control/scheme')">调控方案库</el-button>
      </aside>
    </div>
  </div>
</template>

<script setup name="VppKbChat">
import { chatAssistant, draftScheme, confirmScheme } from '@/api/vpp/kb'

const { proxy } = getCurrentInstance()
const route = useRoute()
const loading = ref(false)
const confirming = ref(-1)
const input = ref('')
const mode = ref(route.query.mode === 'scheme' ? 'scheme' : 'qa')
const scrollRef = ref(null)
const modeOptions = [
  { v: 'BALANCED', l: '均衡分摊' },
  { v: 'INDUSTRY_FIRST', l: '工业优先' },
  { v: 'STORAGE_FIRST', l: '储能优先' },
  { v: 'CHARGE_FIRST', l: '充电优先' }
]

const messages = ref([
  {
    role: 'assistant',
    text: '你好，我是虚拟电厂服务助手。\n· 运维问答：DeepSeek 按问题作答，可沉淀到调控知识库\n· 生成调控方案：描述电网需求与商场情况，起草方案供你确认入库',
    sources: []
  }
])

const quickAsks = [
  '什么是虚拟电厂？',
  '什么是削峰？',
  '中央空调参与削峰时温度怎么调？',
  '储能放电下调要注意 SOC 吗？',
  '充电桩有序限功率怎么做？',
  '调峰和调频的核心区别是什么？',
  '怎么新建调控需求？',
  '如何模拟下发？',
  '规则建议和 AI 有什么区别？',
  '系统整体操作流程'
]

const schemeAsks = [
  '晚高峰 18-21 点电网削峰 0.6MW，商场中央空调可调温，优先保餐饮区',
  '午间光伏出力高、储能 SOC 充足，希望储能优先支撑下调',
  '充电站晚高峰有序充电限功率，配合商场公共区空调调温'
]

function sourceLabel(s) {
  if (!s) return ''
  if (s.type === 'term') return '名词·' + (s.title || '')
  if (s.type === 'guide') return '运维·' + (s.title || '')
  if (s.type === 'kb') return '知识·' + (s.title || '')
  if (s.type === 'ai') return 'AI·' + (s.title || '')
  return s.title || s.type || ''
}

function ask(q) {
  input.value = q
  send()
}

function resetChat() {
  messages.value = [
    {
      role: 'assistant',
      text: '已清空。可继续问答（将调用大模型，可写知识库），或切换到「生成调控方案」。',
      sources: []
    }
  ]
  input.value = ''
}

function scrollBottom() {
  nextTick(() => {
    const el = scrollRef.value
    if (el) el.scrollTop = el.scrollHeight
  })
}

function send() {
  const q = (input.value || '').trim()
  if (!q || loading.value) return
  messages.value.push({ role: 'user', text: q, sources: [] })
  input.value = ''
  loading.value = true
  scrollBottom()
  const req = mode.value === 'scheme' ? draftScheme(q) : chatAssistant(q)
  req.then(res => {
    const data = res.data || {}
    let text = data.reply || '（无回复）'
    if (data.kbSaved && data.kbTitle) {
      text += '\n\n（已沉淀到知识库：' + data.kbTitle + '）'
    } else if (data.note && mode.value === 'qa') {
      // note 偏技术说明，不强制追加；有 kbError 时提示
    }
    if (data.kbError) {
      text += '\n\n（知识库写入失败：' + data.kbError + '）'
    }
    messages.value.push({
      role: 'assistant',
      text,
      sources: data.sources || [],
      schemeDraft: data.schemeDraft ? { ...data.schemeDraft } : null,
      kbSaved: !!data.kbSaved,
      kbTitle: data.kbTitle || '',
      kbArticleId: data.kbArticleId
    })
    if (data.kbSaved) {
      proxy.$modal.msgSuccess('已写入调控知识库：' + (data.kbTitle || ''))
    }
  }).catch(err => {
    messages.value.push({
      role: 'assistant',
      text: (err && err.message) || '请求失败，请确认后端已启动且 DeepSeek 已配置。',
      sources: []
    })
  }).finally(() => {
    loading.value = false
    scrollBottom()
  })
}

function confirmDraft(m, idx) {
  if (!m.schemeDraft) return
  confirming.value = idx
  confirmScheme(m.schemeDraft).then(res => {
    const data = res.data || {}
    proxy.$modal.msgSuccess(data.msg || '已入库')
    messages.value.push({
      role: 'assistant',
      text: `已写入调控方案库：${data.schemeName || ''}（${data.schemeCode || ''}）。可在【调控方案库】查看或编辑，并在新建电网需求时选用。`,
      sources: [{ type: 'ai', title: '已入库' }]
    })
    m.schemeDraft = null
    scrollBottom()
  }).finally(() => {
    confirming.value = -1
  })
}
</script>

<style scoped>
.chat-layout {
  display: grid;
  grid-template-columns: 1fr 220px;
  gap: 14px;
  min-height: 520px;
}
.chat-main {
  display: flex;
  flex-direction: column;
  border: 1px solid rgba(58, 160, 216, 0.22);
  border-radius: 8px;
  background: rgba(8, 28, 48, 0.45);
  overflow: hidden;
  min-height: 520px;
}
.msg-list {
  flex: 1;
  overflow-y: auto;
  padding: 16px;
  max-height: 480px;
}
.msg {
  display: flex;
  margin-bottom: 12px;
}
.msg.user { justify-content: flex-end; }
.msg.assistant { justify-content: flex-start; }
.bubble {
  max-width: 92%;
  padding: 10px 14px;
  border-radius: 10px;
  line-height: 1.55;
}
.msg.user .bubble {
  background: rgba(46, 140, 210, 0.35);
  border: 1px solid rgba(90, 180, 230, 0.35);
}
.msg.assistant .bubble {
  background: rgba(12, 36, 58, 0.85);
  border: 1px solid rgba(58, 160, 216, 0.2);
}
.text {
  margin: 0;
  white-space: pre-wrap;
  font-family: inherit;
  font-size: 13px;
  color: var(--vpp-text, #c8dced);
}
.kb-saved {
  margin-top: 8px;
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.kb-title {
  font-size: 12px;
  color: var(--vpp-mint, #3cb889);
}
.scheme-card {
  margin-top: 10px;
  padding: 10px;
  border-radius: 6px;
  border: 1px solid rgba(58, 160, 216, 0.35);
  background: rgba(10, 40, 64, 0.65);
}
.scheme-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--vpp-text-strong, #e8f6ff);
  margin-bottom: 8px;
}
.scheme-form :deep(.el-form-item) { margin-bottom: 8px; }
.scheme-actions { display: flex; gap: 8px; flex-wrap: wrap; margin-top: 4px; }
.sources {
  margin-top: 8px;
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  align-items: center;
}
.src-label {
  font-size: 11px;
  color: var(--vpp-text-muted, #8fb7e6);
}
.src-tag { max-width: 180px; overflow: hidden; text-overflow: ellipsis; }
.composer {
  border-top: 1px solid rgba(58, 160, 216, 0.18);
  padding: 12px;
}
.mode-row { margin-bottom: 8px; }
.composer-actions {
  margin-top: 8px;
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
.chat-side {
  border: 1px solid rgba(58, 160, 216, 0.18);
  border-radius: 8px;
  padding: 12px;
  background: rgba(8, 28, 48, 0.35);
}
.chat-side h4 {
  margin: 0 0 10px;
  font-size: 13px;
  color: var(--vpp-text-strong, #e8f6ff);
}
.quick-btn {
  display: block;
  width: 100%;
  margin: 0 0 8px;
  white-space: normal;
  height: auto;
  padding: 8px 10px;
  text-align: left;
  line-height: 1.4;
}
@media (max-width: 900px) {
  .chat-layout { grid-template-columns: 1fr; }
}
</style>

