<template>
<!-- VPP-MODULE: 电网调控需求：选方案编制分摊、一键模拟下发 -->
  <div class="app-container vpp-page">
    <div class="page-hero">
      <div>
        <h3>电网调控需求</h3>
        <p>接收削峰目标后，选用既有方案分摊至户号并生成调控计划，支持一键模拟下发。</p>
      </div>
    </div>

    <el-alert
      v-if="priceHint"
      class="vpp-alert"
      type="info"
      show-icon
      :closable="true"
      :title="priceHint"
      style="margin-bottom: 12px"
    />

    <!-- 来自知识库方案草稿的带入提示（见 parseDraftPayload / applyDraftQuery） -->
    <el-alert
      v-if="draftHint"
      class="vpp-alert"
      type="warning"
      show-icon
      :closable="true"
      :title="draftHint"
      style="margin-bottom: 12px"
    />

    <el-form :model="queryParams" :inline="true" class="query-card">
      <el-form-item label="需求编号">
        <el-input v-model="queryParams.demandNo" clearable @keyup.enter="handleQuery" />
      </el-form-item>
      <el-form-item label="状态">
        <el-select v-model="queryParams.status" clearable style="width: 140px">
          <el-option label="草稿" value="DRAFT" />
          <el-option label="已编制" value="PLANNED" />
          <el-option label="已下发" value="DISPATCHED" />
        </el-select>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" icon="Search" @click="handleQuery">搜索</el-button>
        <el-button type="primary" plain icon="Plus" @click="handleAdd">新建需求</el-button>
        <el-button type="primary" plain icon="MagicStick" @click="toDraftScheme">生成调控方案</el-button>
        <el-button type="warning" plain icon="Promotion" @click="openDraftImport">从知识库草稿带入</el-button>
      </el-form-item>
    </el-form>

    <el-table
      v-loading="loading"
      :data="list"
      class="data-table"
      highlight-current-row
      @current-change="handleCurrentChange"
    >
      <el-table-column label="需求编号" prop="demandNo" min-width="150" />
      <el-table-column label="标题" prop="title" min-width="160" />
      <el-table-column label="交易日" prop="tradeDate" width="120" align="center">
        <template #default="scope">{{ formatDate(scope.row.tradeDate) }}</template>
      </el-table-column>
      <el-table-column label="时段点" width="110" align="center">
        <template #default="scope">{{ scope.row.startPoint }}–{{ scope.row.endPoint }}</template>
      </el-table-column>
      <el-table-column label="目标MW" prop="targetDownMw" width="100" align="center" />
      <el-table-column label="方案" prop="schemeName" min-width="140" />
      <el-table-column label="状态" prop="status" width="100" align="center">
        <template #default="scope">
          <el-tag v-if="scope.row.status === 'DRAFT'" type="info">草稿</el-tag>
          <el-tag v-else-if="scope.row.status === 'PLANNED'" type="warning">已编制</el-tag>
          <el-tag v-else-if="scope.row.status === 'DISPATCHED'" type="success">已下发</el-tag>
          <el-tag v-else>{{ scope.row.status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="480" align="center" fixed="right">
        <template #default="scope">
          <el-button
            link
            type="warning"
            icon="MagicStick"
            v-hasPermi="['vpp:demand:dispatch']"
            :loading="executingId === scope.row.demandId"
            :disabled="writeBusy && executingId !== scope.row.demandId"
            @click="handleExecute(scope.row)"
          >演示一键执行</el-button>
          <el-button link type="success" @click="handleAdvise(scope.row)">规则建议</el-button>
          <el-button link type="primary" :disabled="!canPlan(scope.row) || writeBusy" :loading="planningId === scope.row.demandId" @click="handlePlan(scope.row)">按方案编制</el-button>
          <el-button link type="primary" :disabled="scope.row.status !== 'PLANNED' || writeBusy" :loading="dispatchingId === scope.row.demandId" @click="handleDispatch(scope.row)">模拟下发</el-button>
          <el-button link type="info" v-hasPermi="['vpp:demand:query']" @click="handleAlloc(scope.row)">分摊说明</el-button>
          <el-button link type="danger" :disabled="scope.row.status === 'DISPATCHED'" @click="handleDelete(scope.row)">删除</el-button>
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

    <!-- 调控任务一条链 + 方案建议卡：选一条需求后即可连续做完 生成建议→确认→编制→下发→成绩单 -->
    <el-row :gutter="12" class="vpp-chain-row">
      <el-col :xs="24" :md="8">
        <el-card shadow="never" class="vpp-chain-card">
          <template #header>
            <div class="vpp-card-head">
              <span>调控任务一条链</span>
              <el-tag v-if="currentRow" size="small" type="success">{{ currentRow.demandNo || '已选需求' }}</el-tag>
              <el-tag v-else size="small" type="info">未选择需求</el-tag>
            </div>
          </template>
          <!-- chainStage 只由真实动作推进：选行=1，生成建议=2，确认=3，编制成功=4，下发完成=5 -->
          <el-steps direction="vertical" :space="58" :active="chainStage" finish-status="success">
            <el-step
              v-for="(s, i) in chainSteps"
              :key="i"
              :title="s.title"
              :description="s.desc"
              :class="{ 'vpp-step-go': canRunChainStep(i) }"
              @click="onChainStep(i)"
            />
          </el-steps>
          <div class="table-note">步骤随实际操作推进，不会自动跳过；切换需求会回到第 ① 步重新开始。</div>
        </el-card>
      </el-col>

      <el-col :xs="24" :md="16">
        <el-card shadow="never" class="vpp-advice-card" v-loading="adviceLoading || cardWriting" element-loading-text="正在逐户写入，请稍候，不要重复点击">
          <template #header>
            <div class="vpp-card-head">
              <span>方案建议卡</span>
              <el-button
                type="primary"
                size="small"
                icon="MagicStick"
                :disabled="!currentRow"
                :loading="adviceLoading"
                @click="generateAdvice"
              >生成方案建议</el-button>
            </div>
          </template>

          <div v-if="!adviceReady" class="vpp-empty-tip">
            {{ currentRow ? '点「生成方案建议」做一次不落库的分摊试算，确认无误后再入库编制。' : '请先在上方列表选中一条电网调控需求。' }}
          </div>

          <template v-else>
            <div class="vpp-advice-grid">
              <div class="vpp-ag-item">
                <div class="vpp-ag-label">建议时段</div>
                <div class="vpp-ag-value">{{ adviceWindowText }}</div>
              </div>
              <div class="vpp-ag-item">
                <div class="vpp-ag-label">分摊模式</div>
                <div class="vpp-ag-value">{{ modeLabel(advice.mode) }}</div>
              </div>
              <div class="vpp-ag-item">
                <div class="vpp-ag-label">削峰目标</div>
                <div class="vpp-ag-value">{{ fmtNum(advice.targetMw, 3) }} MW</div>
              </div>
              <div class="vpp-ag-item">
                <div class="vpp-ag-label">涉及户号</div>
                <div class="vpp-ag-value">{{ fmtInt(advicePlannedCount) }} 个</div>
              </div>
            </div>

            <!-- 约束打勾：后端 fields 尚未齐备时降级为「未校验」，绝不把字段缺失显示成不通过 -->
            <div class="vpp-constraints">
              <div v-for="c in constraintRows" :key="c.key" class="vpp-c-row">
                <el-tooltip :content="c.tip" placement="top" :disabled="!c.tip">
                  <span class="vpp-c-icon" :class="c.state">
                    <el-icon v-if="c.state === 'pass'"><Select /></el-icon>
                    <el-icon v-else-if="c.state === 'fail'"><CircleCloseFilled /></el-icon>
                    <el-icon v-else-if="c.state === 'skip'"><Remove /></el-icon>
                    <el-icon v-else><QuestionFilled /></el-icon>
                  </span>
                </el-tooltip>
                <span class="vpp-c-label">{{ c.label }}</span>
                <span class="vpp-c-text" :class="c.state">{{ c.text }}</span>
              </div>
              <div v-if="advice.constraintsSummary" class="table-note">
                约束校验汇总：{{ fmtInt(advice.constraintsSummary.pass) }} 通过 / 共 {{ fmtInt(advice.constraintsSummary.total) }} 个户号
              </div>
            </div>

            <!-- blocked 的户号后端照常分配（硬约束由创建计划时的申报带宽截断保证），这里只做原因提示 -->
            <div v-if="adviceRejects.length" class="vpp-rejects">
              <div class="vpp-ag-label">约束提示 · 以下户号已照常参与分摊，需人工复核</div>
              <div v-for="(r, i) in adviceRejects" :key="i" class="vpp-reject-row">
                <b>{{ r.meterName }}</b>
                <span>{{ r.reason }}</span>
              </div>
            </div>

            <div class="table-note vpp-advice-sum">
              合计分得 {{ fmtNum(adviceAllocTotal, 3) }} MW / 目标 {{ fmtNum(advice.targetMw, 3) }} MW，共 {{ fmtInt(advicePlannedCount) }} 个户号
            </div>

            <el-table :data="adviceRows" class="data-table" size="small" max-height="300" border>
              <el-table-column label="户号" min-width="150" show-overflow-tooltip>
                <template #default="scope">
                  {{ scope.row.meterName || scope.row.meterNo || '-' }}
                  <span v-if="scope.row.meterNo && scope.row.meterName" class="vpp-sub">（{{ scope.row.meterNo }}）</span>
                </template>
              </el-table-column>
              <el-table-column label="客户" prop="customerName" min-width="130" show-overflow-tooltip>
                <template #default="scope">{{ scope.row.customerName || '-' }}</template>
              </el-table-column>
              <el-table-column label="资源类型" prop="resourceType" width="100" align="center">
                <template #default="scope">{{ scope.row.resourceType || '-' }}</template>
              </el-table-column>
              <el-table-column label="能力来源" width="150" align="center">
                <template #default="scope">
                  <el-tooltip :content="scope.row.fromFlex ? '该户号当日已提交可调能力申报，按申报带宽计' : '无当日申报，按户号台账最大可下调兜底'" placement="top">
                    <el-tag v-if="scope.row.fromFlex" type="success" size="small">{{ scope.row.basis || '已提交可调能力申报' }}</el-tag>
                    <el-tag v-else type="info" size="small">{{ scope.row.basis || '户号最大可下调' }}</el-tag>
                  </el-tooltip>
                </template>
              </el-table-column>
              <el-table-column label="可调容量MW" width="110" align="center">
                <template #default="scope">{{ fmtNum(scope.row.capacityMw, 3) }}</template>
              </el-table-column>
              <el-table-column label="占比" width="100" align="center">
                <template #default="scope">{{ fmtPct(scope.row.weight) }}</template>
              </el-table-column>
              <el-table-column label="分得MW" width="100" align="center">
                <template #default="scope">{{ fmtNum(scope.row.allocatedMw, 3) }}</template>
              </el-table-column>
              <el-table-column label="是否触顶" width="100" align="center">
                <template #default="scope">
                  <el-tag v-if="scope.row.capped" type="warning" size="small">已触顶</el-tag>
                  <el-tag v-else type="info" size="small">未触顶</el-tag>
                </template>
              </el-table-column>
              <!-- 只做提示标注，不置灰、不隐藏、不改 allocatedMw -->
              <el-table-column label="约束" width="110" align="center">
                <template #default="scope">
                  <el-tooltip :content="scope.row.rejectReason || '三项约束均通过'" placement="top" :disabled="!scope.row.rejectReason">
                    <el-tag :type="scope.row.blocked ? 'danger' : 'success'" size="small">
                      {{ scope.row.blocked ? '需注意' : '通过' }}
                    </el-tag>
                  </el-tooltip>
                </template>
              </el-table-column>
              <template #empty>
                <span class="table-note">暂无分摊明细，请点「生成方案建议」。</span>
              </template>
            </el-table>

            <!-- 人在回路：建议不直接入库，必须人工确认后才调编制接口 -->
            <div class="vpp-advice-actions">
              <el-button type="primary" :disabled="!currentRow || writeBusy" :loading="planningId === (currentRow && currentRow.demandId)" @click="confirmAndPlan">确认并编制</el-button>
              <el-button type="success" :disabled="!canDispatchCurrent() || writeBusy" :loading="dispatchingId === (currentRow && currentRow.demandId)" @click="handleDispatch(currentRow)">模拟下发</el-button>
              <span class="vpp-advice-hint">{{ adviceSourceText }}</span>
            </div>
          </template>
        </el-card>
      </el-col>
    </el-row>

    <el-dialog title="新建电网调控需求" v-model="open" width="580px" append-to-body>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="120px">
        <el-form-item label="标题" prop="title">
          <el-input v-model="form.title" maxlength="100" placeholder="如：晚高峰削峰指令" />
        </el-form-item>
        <el-form-item label="交易日" prop="tradeDate">
          <el-date-picker v-model="form.tradeDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
        </el-form-item>
        <el-form-item label="调控方案" prop="schemeId">
          <el-select v-model="form.schemeId" style="width: 100%" placeholder="选择既有方案">
            <el-option v-for="s in schemes" :key="s.schemeId" :label="s.schemeName" :value="s.schemeId" />
          </el-select>
        </el-form-item>
        <!-- 草稿带过来的分摊模式只是“期望值”，需求表只存 schemeId，这里提示是否已匹配到同模式方案 -->
        <el-form-item v-if="draftPrefill.allocMode" label="草稿分摊模式">
          <el-tag type="warning">{{ modeLabel(draftPrefill.allocMode) }}</el-tag>
          <span class="vpp-form-tip">{{ form.schemeId ? '已为你选中同模式方案' : '方案库暂无该模式方案，请先在【调控方案库】新建' }}</span>
        </el-form-item>
        <el-form-item label="目标下调MW" prop="targetDownMw">
          <el-input-number v-model="form.targetDownMw" :precision="3" :min="0.01" controls-position="right" style="width: 100%" />
        </el-form-item>
        <el-form-item label="起始点" prop="startPoint">
          <el-input-number v-model="form.startPoint" :min="0" :max="95" controls-position="right" />
        </el-form-item>
        <el-form-item label="结束点" prop="endPoint">
          <el-input-number v-model="form.endPoint" :min="0" :max="95" controls-position="right" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" :loading="saving" @click="submitForm">确定</el-button>
        <el-button @click="open = false">取消</el-button>
      </template>
    </el-dialog>

    <!-- 演示一键执行：结果卡 -->
    <el-dialog v-model="execOpen" width="760px" append-to-body class="vpp-page vpp-exec-dialog">
      <template #header>
        <span>{{ execFailed ? '演示执行未完成' : '演示执行结果' }}</span>
      </template>

      <template v-if="execFailed">
        <el-alert class="vpp-alert" type="error" :closable="false" show-icon :title="execErrorMsg || '执行失败'" />
        <div class="alloc-hint" style="margin-top: 10px">建议的下一步：</div>
        <div class="vpp-next-steps">
          <el-button v-for="s in execNextSteps" :key="s.text" size="small" type="primary" plain @click="goto(s)">{{ s.text }}</el-button>
        </div>
      </template>

      <template v-else>
        <div class="panel-card">
          <div class="panel-head">
            <span>{{ execResult.title || '-' }}</span>
            <span class="panel-sub">交易日 {{ formatDate(execResult.tradeDate) }} · 需求编号 {{ execResult.demandNo || '-' }}</span>
          </div>
          <div class="kpi-row">
            <div class="kpi">
              <div class="kpi-label">削峰目标</div>
              <div class="kpi-value">{{ fmtNum(execResult.targetMw, 3) }}<span> MW</span></div>
            </div>
            <div class="kpi">
              <div class="kpi-label">实际执行</div>
              <div class="kpi-value accent">{{ fmtNum(execResult.execMw, 3) }}<span> MW</span></div>
              <div class="kpi-value small vpp-rate">
                点位达成率 <b>{{ fmtNum(execResult.successRate, 2) }}%</b>
                <span class="vpp-rate-sub">成功点位 / 总点位</span>
              </div>
              <div class="kpi-value small vpp-rate">
                目标达成率 <b>{{ fmtNum(execResult.achieveRate, 1) }}%</b>
                <span class="vpp-rate-sub">实际下调 / 目标下调</span>
              </div>
            </div>
            <div class="kpi">
              <div class="kpi-label">结算净额</div>
              <div class="kpi-value">{{ fmtMoney(execResult.netAmount) }}<span> 元</span></div>
            </div>
            <div class="kpi">
              <div class="kpi-label">碳减排</div>
              <div class="kpi-value accent">{{ fmtNum(execResult.reduceTco2, 3) }}<span> tCO2</span></div>
              <div class="kpi-value small">等效植树 {{ fmtNum(execResult.treeCount, 0) }} 棵</div>
            </div>
          </div>
          <div class="alloc-hint">
            计划数 {{ execResult.planCount ?? '-' }} · 下发数 {{ execResult.dispatchCount ?? '-' }} · 耗时 {{ execResult.durationMs ?? '-' }} ms
          </div>
        </div>
      </template>

      <template #footer>
        <template v-if="!execFailed">
          <el-button type="primary" plain icon="Tickets" @click="gotoReport">查看成绩单</el-button>
          <el-button type="primary" @click="gotoPlan">查看调控计划</el-button>
          <el-button type="success" plain @click="gotoCockpit">打开运营驾驶舱</el-button>
          <el-button plain @click="handleAlloc({ demandId: execResult.demandId, title: execResult.title })">分摊说明</el-button>
        </template>
        <el-button @click="execOpen = false">关闭</el-button>
      </template>
    </el-dialog>

    <!-- 知识库方案草稿带入：主链路是 kb/chat.vue「应用到电网调控需求」跳转过来的 URL 参数，此处是手动兜底入口 -->
    <el-dialog title="从知识库草稿带入" v-model="draftOpen" width="640px" append-to-body>
      <el-alert
        class="vpp-alert"
        type="info"
        show-icon
        :closable="false"
        title="若从知识库草稿卡的「应用到电网调控需求」跳转过来，参数会自动带入，无需粘贴。此处仅作为手动兜底入口。"
      />
      <el-input
        v-model="draftText"
        type="textarea"
        :rows="10"
        class="vpp-draft-text"
        placeholder='粘贴草稿 JSON，例如：{"schemeName":"晚高峰AI方案","allocMode":"STORAGE_FIRST","startPoint":72,"endPoint":83,"targetMw":1.2,"summary":"储能优先，兼顾楼宇空调"}'
      />
      <div class="table-note">支持字段：schemeName / allocMode / startPoint / endPoint / targetMw / title / schemeId，也支持 {"schemeDraft":{...}} 这类包一层结构。草稿可带方案名、分摊模式、说明，以及大模型判断得出的调控时段与削峰目标（模型判断不出时这几项为空，由你填写）。</div>
      <template #footer>
        <el-button type="primary" @click="applyDraft">解析并带入新建</el-button>
        <el-button @click="draftOpen = false">取消</el-button>
      </template>
    </el-dialog>

    <!-- 分摊说明 -->
    <el-dialog v-model="allocOpen" width="960px" append-to-body class="vpp-page vpp-alloc-dialog">
      <template #header>
        <span>分摊说明 · {{ alloc.title || '电网调控需求' }}</span>
      </template>

      <el-skeleton v-if="allocLoading" :rows="4" animated />
      <template v-else>
        <div class="panel-card">
          <div class="panel-head">
            <span>目标 {{ fmtNum(alloc.targetMw, 3) }} MW</span>
            <span class="panel-sub">
              分摊模式 {{ modeLabel(alloc.mode) }} · 调控窗口 {{ pointToLabel(alloc.startPoint) }} ~ {{ pointToLabel(alloc.endPoint) }}
              （{{ alloc.startPoint }}~{{ alloc.endPoint }} 点）
              · <el-tag v-if="alloc.aiPpoUsed" type="success" size="small">PPO 已推理</el-tag>
              <el-tag v-else-if="alloc.mode === 'AI_PPO'" type="warning" size="small">规则兜底</el-tag>
            </span>
          </div>
          <div class="vpp-alloc-bars">
            <div class="vpp-bar-item">
              <div class="vpp-bar-label">削峰目标 <b>{{ fmtNum(alloc.targetMw, 3) }}</b> MW</div>
              <el-progress :percentage="barPct(alloc.targetMw, barMax)" :show-text="false" :stroke-width="10" status="warning" />
            </div>
            <div class="vpp-bar-item">
              <div class="vpp-bar-label">可调上限 <b>{{ fmtNum(allocTotalCapacity, 3) }}</b> MW</div>
              <el-progress :percentage="barPct(allocTotalCapacity, barMax)" :show-text="false" :stroke-width="10" />
            </div>
            <div class="vpp-bar-item">
              <div class="vpp-bar-label">实际分摊 <b>{{ fmtNum(allocTotalAllocated, 3) }}</b> MW</div>
              <el-progress :percentage="barPct(allocTotalAllocated, barMax)" :show-text="false" :stroke-width="10" status="success" />
            </div>
          </div>
        </div>

        <el-table :data="alloc.rows" class="data-table" size="small" max-height="380" border>
          <el-table-column label="户号" prop="meterName" min-width="140" show-overflow-tooltip />
          <el-table-column label="资源类型" prop="resourceType" width="110" align="center">
            <template #default="scope">{{ scope.row.resourceType || '-' }}</template>
          </el-table-column>
          <el-table-column label="能力来源" width="140" align="center">
            <template #default="scope">
              <el-tag v-if="scope.row.fromFlex" type="success" size="small">已提交申报</el-tag>
              <el-tag v-else type="info" size="small">户号最大可下调</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="可调能力MW" prop="capacityMw" width="110" align="center">
            <template #default="scope">{{ fmtNum(scope.row.capacityMw, 3) }}</template>
          </el-table-column>
          <el-table-column label="权重" prop="weight" width="90" align="center">
            <template #default="scope">{{ fmtPct(scope.row.weight) }}</template>
          </el-table-column>
          <el-table-column label="分得MW" prop="allocatedMw" width="100" align="center">
            <template #default="scope">{{ fmtNum(scope.row.allocatedMw, 3) }}</template>
          </el-table-column>
          <el-table-column label="占比" width="180" align="center">
            <template #default="scope">
              <el-progress
                :percentage="usePct(scope.row.allocatedMw, scope.row.capacityMw)"
                :stroke-width="12"
                :text-inside="true"
                :status="scope.row.capped ? 'warning' : 'success'"
              />
            </template>
          </el-table-column>
          <el-table-column label="是否触顶" width="100" align="center">
            <template #default="scope">
              <el-tag v-if="scope.row.capped" type="warning" size="small">触顶</el-tag>
              <el-tag v-else type="info" size="small">未触顶</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="说明" min-width="160" show-overflow-tooltip>
            <template #default="scope">{{ allocReason(scope.row) }}</template>
          </el-table-column>
          <template #empty>
            <span class="table-note">暂无分摊明细，请先对该需求执行「按方案编制」。</span>
          </template>
        </el-table>
        <div class="table-note">
          能力来源为「已提交申报」时按当日可调申报带宽计能力，否则按户号最大可下调能力兜底；权重由方案规则计算，分得 MW 超过可调能力时标记「触顶」。
          <span v-if="alloc.allocationNote">{{ alloc.allocationNote }}。</span>
        </div>
      </template>

      <template #footer>
        <el-button @click="allocOpen = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>


/** 电网调控需求：选方案编制分摊、一键模拟下发 */
<script setup name="VppGovDemand">
import { useRoute } from 'vue-router'
import {
  listDemand, addDemand, delDemand, planDemand, dispatchDemand, listScheme,
  executeDemand, getDemandAllocation
} from '@/api/vpp/gov'

const { proxy } = getCurrentInstance()
const route = useRoute()
const loading = ref(false)
const saving = ref(false)
const open = ref(false)
const list = ref([])
const schemes = ref([])
const total = ref(0)
const formRef = ref()

// 演示一键执行
const execOpen = ref(false)
const execFailed = ref(false)
const execErrorMsg = ref('')
const executingId = ref(null)
const execResult = ref({})
// 分摊说明
const allocOpen = ref(false)
const allocLoading = ref(false)
const alloc = ref({ rows: [] })

// 来自电价对比页的决策建议（「去执行削峰」跳转带入）
const priceHint = ref('')
const pricePrefill = reactive({ tradeDate: '', startPoint: null, endPoint: null })

// ===== 调控任务一条链 =====
// chainStage 只被真实动作推进：0 未选需求 1 已选需求 2 已生成建议 3 已确认 4 已编制 5 已下发。
// 不读行状态反推进度（那会「看起来做过了但实际没做」），切换需求一律回到第 1 步重来。
const chainStage = ref(0)
const currentRow = ref(null)
// 方案建议卡：直接复用后端 /alloc 的空跑试算结果（不落库），确认后才调 planDemand
const adviceLoading = ref(false)
const planningId = ref(null)
const dispatchingId = ref(null)
const writeBusy = computed(() => planningId.value != null || dispatchingId.value != null || executingId.value != null)
const cardWriting = computed(() => {
  const id = currentRow.value && currentRow.value.demandId
  if (id == null) return false
  return planningId.value === id || dispatchingId.value === id
})
const advice = ref(null)
const adviceRows = computed(() => (advice.value && (advice.value.items || advice.value.rows)) || [])
const adviceReady = computed(() => !!advice.value)
const adviceWindowText = computed(() => {
  const a = advice.value
  if (!a) return '-'
  if (a.startTime && a.endTime) return `${a.startTime} – ${a.endTime}`
  return `${pointToLabel(a.startPoint)} – ${pointToLabel(a.endPoint)}（${a.startPoint}–${a.endPoint} 点）`
})
const advicePlannedCount = computed(() => (advice.value && advice.value.plannedCount != null)
  ? advice.value.plannedCount : adviceRows.value.length)
const adviceAllocTotal = computed(() => {
  const t = Number(advice.value && advice.value.allocTotalMw)
  if (Number.isFinite(t)) return t
  return adviceRows.value.reduce((s, r) => s + (Number(r.allocatedMw) || 0), 0)
})
// 建议来源：草稿带入且有分摊模式时认为是大模型建议；否则是既有的调度方案规则试算
const adviceSource = computed(() => {
  const mode = advice.value && advice.value.mode
  return (draftPrefill.allocMode && (!mode || mode === draftPrefill.allocMode)) ? 'kb' : 'rule'
})
const adviceSourceText = computed(() => adviceSource.value === 'kb'
  ? '大模型建议 · 人工确认后才入库执行'
  : advice.value && advice.value.aiPpoUsed
    ? '安全约束 PPO 推理 · 人工确认后执行'
    : advice.value && advice.value.mode === 'AI_PPO'
      ? 'PPO 服务不可用，已规则兜底 · 人工确认后执行'
      : '按调度方案生成 · 人工确认后执行')

const chainSteps = computed(() => {
  const d = currentRow.value
  const detail = [
    d ? `已选 ${d.demandNo || '需求'} · 目标 ${fmtNum(d.targetDownMw, 3)} MW` : '请在上方列表选中一条需求',
    adviceReady.value ? `建议时段 ${adviceWindowText.value} · ${modeLabel(advice.value.mode)}` : '点「生成方案建议」做一次不落库的分摊试算',
    '核对三行约束打勾后确认',
    '确认后写入调控计划',
    '模拟下发并出成绩单'
  ]
  const guide = ['选需求', '生成方案建议', '确认', '编制', '下发并出成绩单']
  return guide.map((t, i) => ({
    title: ['①', '②', '③', '④', '⑤'][i] + ' ' + t,
    desc: i <= chainStage.value ? detail[i] : '待执行'
  }))
})

// ===== 约束打勾：三个勾的口径与后端 checkConstraints() 完全一致 =====
// 注意 blocked=true 的户号后端仍会正常分配（真正的硬约束是申报带宽截断），
// 前端只做「打勾 + 原因提示」，不把行置灰、不隐藏、不把 allocatedMw 改成 0。
const constraintRows = computed(() => [
  { key: 'bandOk', skipKey: '', noteKey: '', label: '不超过该点申报带宽', why: '分得 MW 不超过该户号在调控窗口内的可调带宽' },
  { key: 'tempOk', skipKey: 'tempOkSkipped', noteKey: 'tempNote', label: '空调不超过设定温度上限', why: '户号台账未登记温度上限，本项未校验' },
  { key: 'socOk', skipKey: 'socOkSkipped', noteKey: 'socNote', label: '储能不低于 SOC 下限', why: '户号台账未登记 SOC 下限，本项未校验' }
].map(c => aggregateConstraint(adviceRows.value, c)))

/** 需要人工复核的户号：输出后端的中文原因串，不改数、不隐藏行 */
const adviceRejects = computed(() => adviceRows.value
  .filter(r => r.blocked || r.rejectReason)
  .map(r => ({
    meterName: r.meterName || r.meterNo || (r.meterId ? '户号 ' + r.meterId : '未名户号'),
    reason: r.rejectReason || '存在未通过项，详见约束说明'
  })))

const queryParams = reactive({ pageNum: 1, pageSize: 10, demandNo: undefined, status: undefined })
const form = reactive({
  title: '',
  tradeDate: undefined,
  schemeId: undefined,
  targetDownMw: 0.5,
  startPoint: 72,
  endPoint: 83,
  remark: ''
})
const rules = {
  title: [{ required: true, message: '必填', trigger: 'blur' }],
  tradeDate: [{ required: true, message: '必选', trigger: 'change' }],
  schemeId: [{ required: true, message: '必选', trigger: 'change' }],
  targetDownMw: [{ required: true, message: '必填', trigger: 'blur' }]
}

function formatDate(v) {
  if (!v) return '-'
  return String(v).slice(0, 10)
}
function canPlan(row) {
  return row.status === 'DRAFT' || row.status === 'PLANNED'
}

function isUserCancel(err) {
  return err === 'cancel' || err === 'close'
}

function markRowStatus(demandId, status) {
  if (currentRow.value && currentRow.value.demandId === demandId) {
    currentRow.value.status = status
  }
  const row = list.value.find(r => r.demandId === demandId)
  if (row) row.status = status
}

function canDispatchCurrent() {
  return !!(currentRow.value && currentRow.value.status === 'PLANNED')
}

function canRunChainStep(i) {
  if (writeBusy.value) return false
  if (i === 3) return !!(currentRow.value && adviceReady.value)
  if (i === 4) return canDispatchCurrent()
  return false
}

function onChainStep(i) {
  if (!canRunChainStep(i)) {
    if (i === 4 && currentRow.value && currentRow.value.status !== 'PLANNED') {
      proxy.$modal.msgWarning('请先完成编制，状态变为已编制后再下发')
    }
    return
  }
  if (i === 3) confirmAndPlan()
  if (i === 4) handleDispatch(currentRow.value)
}

/** 超时后服务端事务可能仍在提交。轮询列表，写完就推进链条，避免用户立刻重试去抢行锁。 */
function recoverDemandProgress(demandId, err) {
  const msg = err && err.message ? String(err.message) : ''
  const timedOut = msg.toLowerCase().includes('timeout') || msg.includes('超时')
  if (!timedOut) return Promise.resolve()
  const pull = (left) => listDemand(queryParams).then(res => {
    list.value = res.rows || []
    total.value = res.total || 0
    const fresh = list.value.find(r => r.demandId === demandId)
    if (fresh && currentRow.value && currentRow.value.demandId === demandId) {
      currentRow.value.status = fresh.status
    }
    if (fresh && fresh.status === 'PLANNED') {
      chainStage.value = Math.max(chainStage.value, 4)
      proxy.$modal.msgSuccess('编制已经写入，可以继续点「模拟下发」')
      return
    }
    if (fresh && (fresh.status === 'DISPATCHED' || fresh.status === 'DONE')) {
      chainStage.value = 5
      proxy.$modal.msgSuccess('该需求已经下发')
      return
    }
    if (left <= 1) return
    return new Promise(resolve => setTimeout(resolve, 4000)).then(() => pull(left - 1))
  })
  return pull(6).catch(() => {})
}

/** 15 分钟点索引转时刻：72 → 18:00 */
function pointToLabel(i) {
  if (i === undefined || i === null || i === '') return '-'
  const n = Number(i) || 0
  const h = Math.floor(n / 4)
  const m = (n % 4) * 15
  return String(h).padStart(2, '0') + ':' + String(m).padStart(2, '0')
}
function fmtNum(v, digits) {
  if (v === undefined || v === null || v === '') return '-'
  const n = Number(v)
  if (Number.isNaN(n)) return '-'
  return n.toFixed(digits === undefined ? 2 : digits)
}
function fmtMoney(v) {
  if (v === undefined || v === null || v === '') return '-'
  const n = Number(v)
  if (Number.isNaN(n)) return '-'
  return n.toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}
/** 权重：0~1 视为占比，>1 视为百分比 */
function fmtPct(v) {
  if (v === undefined || v === null || v === '') return '-'
  const n = Number(v)
  if (Number.isNaN(n)) return '-'
  const p = n > 0 && n <= 1 ? n * 100 : n
  return p.toFixed(2) + '%'
}
function fmtInt(v) {
  if (v === undefined || v === null || v === '') return '-'
  const n = Number(v)
  if (Number.isNaN(n)) return '-'
  return String(Math.round(n))
}
function modeLabel(mode) {
  // 后端 VppControlScheme.allocMode 允许的取值；未知值直接回显原文，不猜模式名
  const map = {
    BALANCED: '均衡分摊',
    INDUSTRY_FIRST: '大负荷优先',
    STORAGE_FIRST: '储能优先',
    CHARGE_FIRST: '充电优先',
    PRICE_WEIGHT: '按电价加权',
    CONSUME_FIRST: '消纳优先',
    AI_PPO: 'AI强化学习分摊',
    PRIORITY: '优先级分摊',
    EQUAL: '等比例分摊',
    CAPACITY: '按能力分摊'
  }
  return map[mode] || mode || '-'
}
function allocReason(row) {
  const src = row.fromFlex ? '已提交可调能力申报' : '户号最大可下调能力'
  return row.capped ? `按${src}计能力，已按上限触顶夹取` : `按${src}计能力，未触顶`
}
function barPct(v, max) {
  const n = Number(v) || 0
  if (!max) return 0
  return Math.min(100, Math.round((n / max) * 100))
}
function usePct(used, cap) {
  const u = Number(used) || 0
  const c = Number(cap) || 0
  if (c <= 0) return 0
  return Math.min(100, Math.round((u / c) * 100))
}

/**
 * 把一个约束项对全部户号聚合成「通过 / 不满足 / 未登记 / 未校验」四种状态。
 * state：pass=全部通过 fail=至少一个不满足 skip=全部都因不适用/台账未登记跳过 unknown=后端没返回该字段
 * bandOk 在正常流程里几乎恒为 true（后端分摊已按 capacityMw 封顶），区分度主要由 tempOk/socOk 提供。
 * 之所以保留 unknown：万一后端漏返回 constraints（联调期可能发生），不要把它显示成✗，否则「没数据」会被读成「不合规」。
 */
function aggregateConstraint(rows, c) {
  const base = { ...c, passed: 0, checked: 0, skipped: 0, failed: 0, state: 'wait', text: '—', tip: '' }
  if (!rows.length) return base
  const carried = rows.filter(r => r.constraints && typeof r.constraints === 'object'
    && r.constraints[c.key] !== undefined && r.constraints[c.key] !== null)
  if (!carried.length) {
    return { ...base, state: 'unknown', text: '未校验', tip: '分摊明细暂未返回该项校验结果，本项未参与校验（不影响编制）' }
  }
  const skipped = c.skipKey ? carried.filter(r => r.constraints[c.skipKey]).length : 0
  const evaluated = carried.filter(r => !(c.skipKey && r.constraints[c.skipKey]))
  // 后端给每个不适用/未登记项都带了中文说明（tempNote/socNote），优先显示真话而不是前端自编文案
  const rowNotes = c.noteKey ? Array.from(new Set(carried.map(r => r.constraints[c.noteKey]).filter(Boolean))) : []
  if (!evaluated.length) {
    return { ...base, state: 'skip', text: '未登记', skipped, tip: rowNotes.length ? rowNotes.join('；') : c.why }
  }
  const failedRows = evaluated.filter(r => r.constraints[c.key] === false)
  if (failedRows.length) {
    return {
      ...base,
      state: 'fail',
      checked: evaluated.length,
      passed: evaluated.length - failedRows.length,
      skipped,
      failed: failedRows.length,
      text: `不满足（${failedRows.length}/${evaluated.length} 户）`,
      tip: failedRows.slice(0, 6).map(r => `${r.meterName || r.meterNo || r.meterId}：${r.rejectReason || c.label + '不通过'}`).join('；')
    }
  }
  return {
    ...base,
    state: 'pass',
    checked: evaluated.length,
    passed: evaluated.length,
    skipped,
    text: skipped ? `全部通过（${skipped} 户不适用/未登记）` : `全部通过（${evaluated.length} 户）`,
    tip: skipped && rowNotes.length ? rowNotes.join('；') : c.why
  }
}

const allocRows = computed(() => alloc.value?.rows || [])
const allocTotalCapacity = computed(() => allocRows.value.reduce((s, r) => s + (Number(r.capacityMw) || 0), 0))
const allocTotalAllocated = computed(() => allocRows.value.reduce((s, r) => s + (Number(r.allocatedMw) || 0), 0))
const barMax = computed(() => Math.max(Number(alloc.value?.targetMw) || 0, allocTotalCapacity.value, allocTotalAllocated.value, 0.001))

/** 失败时的「下一步」指引 */
const execNextSteps = computed(() => {
  const m = execErrorMsg.value || ''
  const steps = []
  if (m.includes('申报')) steps.push({ text: '去提交当日可调申报', path: '/flex/declare' })
  if (m.includes('方案')) steps.push({ text: '去检查调控方案', path: '/control/scheme' })
  if (m.includes('户号') || m.includes('资源') || m.includes('设备')) steps.push({ text: '去检查户号与资源', path: '/resource/meter' })
  if (m.includes('计划')) steps.push({ text: '去查看调控计划', path: '/control/plan' })
  if (!steps.length) steps.push({ text: '查看调控计划状态', path: '/control/plan' })
  return steps
})
function goto(step) {
  execOpen.value = false
  if (step?.path) proxy.$router.push({ path: step.path })
}
function gotoPlan() {
  execOpen.value = false
  proxy.$router.push({ path: '/control/plan' })
}
// 知识库草稿带入：草稿页可用 /control/demand?from=kb-draft&... 跳来，
// 也可以 ?draftId/allocMode/startPoint/endPoint/targetMw/schemeId 单个参数带过来
onMounted(() => {
  applyDraftQuery()
})

// ===== 大模型草稿带入 =====
// 背景：kb/chat.vue 的 AI 草稿不落库，也没有草稿列表接口，kb 页目前没有跳转到需求页的入口。
// 为避免和同事改动 kb 目录冲突，这里只在需求页侧做接收：URL 参数 + 粘贴 JSON 两个入口。
const draftOpen = ref(false)
const draftText = ref('')
const draftHint = ref('')
const draftPrefill = reactive({
  schemeId: undefined, schemeName: '', allocMode: '', startPoint: null, endPoint: null, targetMw: null, title: '', summary: ''
})

function openDraftImport() {
  draftText.value = ''
  draftOpen.value = true
}

function toPointInRange(v) {
  if (v === undefined || v === null || v === '') return null
  const n = Number(v)
  if (!Number.isFinite(n) || n < 0 || n > 95) return null
  return Math.round(n)
}
function toPositiveMw(v) {
  if (v === undefined || v === null || v === '') return null
  const n = Number(v)
  if (!Number.isFinite(n) || n <= 0) return null
  return Math.round(n * 1000) / 1000
}
/** "18:30" → 74（15 分钟点索引）；草稿里给时刻而不给点索引时用 */
function timeToPoint(label) {
  const m = /^(\d{1,2}):(\d{2})$/.exec(String(label).trim())
  if (!m) return null
  const h = Number(m[1])
  const mm = Number(m[2])
  if (!Number.isFinite(h) || !Number.isFinite(mm) || mm % 15 !== 0) return null
  const p = h * 4 + mm / 15
  return p >= 0 && p <= 95 ? p : null
}

/**
 * 解析草稿载荷并写入 draftPrefill，只认自己认识的字段，坏值丢弃，并在提示条里说明哪些字段被忽略。
 */
function parseDraftPayload(obj) {
  const src = (obj && (obj.schemeDraft || obj.draft || obj.data)) || obj || {}
  const ignored = []
  const next = {
    schemeId: undefined, schemeName: '', allocMode: '', startPoint: null, endPoint: null, targetMw: null, title: '', summary: ''
  }
  if (src.schemeName) next.schemeName = String(src.schemeName).slice(0, 64)
  else if (src.title) next.schemeName = String(src.title).slice(0, 64)
  if (src.title) next.title = String(src.title).slice(0, 100)
  if (src.summary) next.summary = String(src.summary)
  else if (src.description) next.summary = String(src.description)
  if (src.allocMode) {
    const m = String(src.allocMode).trim().toUpperCase()
    if (modeLabel(m) !== m) next.allocMode = m
    else ignored.push('allocMode=' + src.allocMode)
  }
  if (src.schemeId != null && src.schemeId !== '') {
    const sid = Number(src.schemeId)
    if (Number.isFinite(sid)) next.schemeId = sid
    else ignored.push('schemeId=' + src.schemeId)
  }
  let sp = toPointInRange(src.startPoint)
  let ep = toPointInRange(src.endPoint)
  if (src.startTime) sp = timeToPoint(src.startTime)
  if (src.endTime) ep = timeToPoint(src.endTime)
  if (sp == null) { if (src.startPoint != null) ignored.push('startPoint=' + src.startPoint) }
  else next.startPoint = sp
  if (ep == null) { if (src.endPoint != null) ignored.push('endPoint=' + src.endPoint) }
  else next.endPoint = (sp != null && ep < sp) ? sp : ep
  const tw = toPositiveMw(src.targetMw != null ? src.targetMw : src.targetDownMw)
  if (tw == null) {
    if ((src.targetMw != null) || (src.targetDownMw != null)) ignored.push('targetMw=' + (src.targetMw ?? src.targetDownMw))
  } else next.targetMw = tw

  Object.assign(draftPrefill, next)
  return { ignored, hasAny: !!(next.schemeName || next.allocMode || next.startPoint != null || next.endPoint != null || next.targetMw || next.schemeId) }
}

/** 需求只存 schemeId，所以草稿的 allocMode/schemeName 必须落到一条真实方案记录上 */
function pickSchemeByDraft() {
  const list = schemes.value || []
  if (draftPrefill.schemeId != null) {
    const hit = list.find(s => String(s.schemeId) === String(draftPrefill.schemeId))
    if (hit) return hit.schemeId
  }
  if (draftPrefill.allocMode) {
    const byMode = list.find(s => s.allocMode === draftPrefill.allocMode)
    if (byMode) return byMode.schemeId
  }
  if (draftPrefill.schemeName) {
    const byName = list.find(s => s.schemeName === draftPrefill.schemeName)
    if (byName) return byName.schemeId
  }
  return undefined
}

function buildDraftHint(ignored) {
  const parts = []
  if (draftPrefill.schemeName) parts.push('方案 ' + draftPrefill.schemeName)
  if (draftPrefill.allocMode) parts.push('分摊模式 ' + modeLabel(draftPrefill.allocMode))
  if (draftPrefill.startPoint != null || draftPrefill.endPoint != null) {
    parts.push('时段 ' + pointToLabel(draftPrefill.startPoint) + '–' + pointToLabel(draftPrefill.endPoint))
  }
  if (draftPrefill.targetMw != null) parts.push('目标 ' + draftPrefill.targetMw + ' MW')
  let hint = parts.length ? '来自大模型方案草稿：' + parts.join(' · ') + '。点「新建需求」会自动带入。' : ''
  if (ignored && ignored.length) hint += '（已忽略无法识别的字段：' + ignored.join('、') + '）'
  return hint
}

function applyDraft() {
  const raw = (draftText.value || '').trim()
  if (!raw) {
    proxy.$modal.msgWarning('请先粘贴草稿 JSON')
    return
  }
  let obj = null
  try {
    obj = JSON.parse(raw)
  } catch (e) {
    proxy.$modal.msgError('不是合法的 JSON：' + (e.message || '解析失败'))
    return
  }
  const r = parseDraftPayload(obj)
  if (!r.hasAny) {
    proxy.$modal.msgWarning('草稿里没有识别出可用字段（支持 schemeName/allocMode/startPoint/endPoint/targetMw）')
    return
  }
  draftHint.value = buildDraftHint(r.ignored)
  draftOpen.value = false
  handleAdd() // 直接把草稿带进新建需求表单
}

function applyDraftQuery() {
  const q = route.query || {}
  const known = ['draftId', 'allocMode', 'schemeName', 'schemeId', 'title', 'startTime', 'endTime', 'targetDownMw']
  const hasScalar = known.some(k => q[k] !== undefined && q[k] !== '')
    || q.targetMw != null || q.startPoint != null || q.endPoint != null
  if (q.from !== 'kb-draft' && !hasScalar) return
  const r = parseDraftPayload(q)
  if (!r.hasAny) {
    // 草稿目前不落库，只有编号时查不到内容，明确告诉用户改用粘贴方式
    proxy.$modal.msgWarning('草稿暂不落库，无法按草稿编号回查内容，请用「从知识库草稿带入」粘贴草稿 JSON')
    return
  }
  draftHint.value = buildDraftHint(r.ignored) +
    (q.draftId ? '（草稿编号 ' + q.draftId + '）' : '')
}

// ===== 一条链动作 =====
/** 列表单选改动：换一条需求就把链重置到第①步，避免用旧需求的进度误导新需求 */
function handleCurrentChange(row) {
  if (!row) return
  if (currentRow.value && currentRow.value.demandId === row.demandId) return
  currentRow.value = row
  advice.value = null
  chainStage.value = 1
}

/** 统一的空跑试算取数：dialog（分摊说明）与建议卡共用同一口径 */
function loadAllocation(row) {
  return getDemandAllocation(row.demandId).then(res => {
    const d = (res && res.data) ? res.data : (res || {})
    const rows = d.items || d.rows || []
    return {
      ...d,
      title: d.title || row.title,
      targetMw: d.targetMw ?? row.targetDownMw,
      startPoint: d.startPoint ?? row.startPoint,
      endPoint: d.endPoint ?? row.endPoint,
      rows,
      items: rows
    }
  })
}

/** ② 生成方案建议：后端 /alloc 的空跑分摊，不落库，只用于给用户看并确认 */
function generateAdvice() {
  const row = currentRow.value
  if (!row) {
    proxy.$modal.msgWarning('请先选中一条需求')
    return
  }
  adviceLoading.value = true
  loadAllocation(row).then(data => {
    advice.value = data
    chainStage.value = Math.max(chainStage.value, 2)
    proxy.$modal.msgSuccess('已生成方案建议，请核对约束后确认')
  }).catch(err => {
    // request.js 已弹后端 msg，这里只兜底无文案异常
    if (!err || !err.message) proxy.$modal.msgError('生成方案建议失败')
  }).finally(() => {
    adviceLoading.value = false
  })
}

/** ③④ 确认 → 编制：人在回路，确认后才真正写调控计划 */
function confirmAndPlan() {
  const row = currentRow.value
  if (!row || !adviceReady.value || writeBusy.value) return
  planningId.value = row.demandId
  proxy.$modal.confirm('确认按该建议编制调控计划？16 个户号逐条写入，请稍候，不要重复点击。').then(() => {
    chainStage.value = Math.max(chainStage.value, 3)
    return planDemand(row.demandId)
  }).then(res => {
    if (!res) return
    proxy.$modal.msgSuccess(res.msg || '编制完成')
    chainStage.value = Math.max(chainStage.value, 4)
    markRowStatus(row.demandId, 'PLANNED')
    getList()
  }).catch(err => {
    if (isUserCancel(err)) return
    return recoverDemandProgress(row.demandId, err)
  }).finally(() => {
    if (planningId.value === row.demandId) planningId.value = null
  })
}
/** 查看成绩单：后端 execute 目前不返回 planId，取不到时退到 demandId + tradeDate */
function gotoReport() {
  execOpen.value = false
  const r = execResult.value || {}
  const q = {}
  if (r.planId) q.planId = r.planId
  else if (r.demandId) {
    q.demandId = r.demandId
    if (r.tradeDate) q.tradeDate = String(r.tradeDate).slice(0, 10)
  }
  proxy.$router.push({ path: '/control/report', query: q })
}
function gotoCockpit() {
  execOpen.value = false
  proxy.$router.push({ path: '/cockpit' })
}

/** 接住电价对比页「去执行削峰」带入的建议交易日与窗口 */
function applyPriceCompareQuery() {
  const q = route.query || {}
  if (q.from !== 'price-compare') return
  const sp = (q.startPoint === '' || q.startPoint == null) ? null : Number(q.startPoint)
  const ep = (q.endPoint === '' || q.endPoint == null) ? null : Number(q.endPoint)
  // 参数可能被手改坏，越界就丢弃，不要带进表单
  if (sp != null && Number.isFinite(sp) && sp >= 0 && sp <= 95) pricePrefill.startPoint = sp
  if (ep != null && Number.isFinite(ep) && ep >= 0 && ep <= 95 && ep >= (pricePrefill.startPoint ?? 0)) pricePrefill.endPoint = ep
  if (q.tradeDate) pricePrefill.tradeDate = String(q.tradeDate).slice(0, 10)

  const parts = []
  if (pricePrefill.tradeDate) parts.push('交易日 ' + pricePrefill.tradeDate)
  if (q.window) parts.push('建议窗口 ' + q.window)
  else if (pricePrefill.startPoint != null && pricePrefill.endPoint != null) {
    parts.push('建议窗口 ' + pointToLabel(pricePrefill.startPoint) + ' - ' + pointToLabel(pricePrefill.endPoint))
  }
  priceHint.value = parts.length
    ? '来自电价对比页的决策建议：' + parts.join(' · ') + '。点「新建需求」会自动带入窗口。'
    : ''
}

function getList() {
  loading.value = true
  listDemand(queryParams).then(res => {
    list.value = res.rows || []
    total.value = res.total || 0
  }).finally(() => { loading.value = false })
}

function loadSchemes() {
  listScheme({ status: '0', pageNum: 1, pageSize: 50 }).then(res => {
    schemes.value = res.rows || []
  })
}

function handleQuery() {
  queryParams.pageNum = 1
  getList()
}

function handleAdd() {
  const today = new Date()
  const ds = `${today.getFullYear()}-${String(today.getMonth()+1).padStart(2,'0')}-${String(today.getDate()).padStart(2,'0')}`
  form.title = '晚高峰削峰调控'
  form.tradeDate = ds
  form.schemeId = schemes.value[0]?.schemeId
  form.targetDownMw = 0.5
  form.startPoint = 72
  form.endPoint = 83
  form.remark = ''
  // 电价对比页带入的建议窗口优先于默认 72~83
  if (pricePrefill.tradeDate) form.tradeDate = pricePrefill.tradeDate
  if (pricePrefill.startPoint != null) form.startPoint = pricePrefill.startPoint
  if (pricePrefill.endPoint != null) form.endPoint = pricePrefill.endPoint
  // 大模型草稿带入：晚于电价页生效（两个来源同时存在时，以草稿的显式字段为准）
  if (draftPrefill.title) form.title = draftPrefill.title
  if (draftPrefill.schemeName && !draftPrefill.title) form.title = draftPrefill.schemeName
  if (draftPrefill.startPoint != null) form.startPoint = draftPrefill.startPoint
  if (draftPrefill.endPoint != null) form.endPoint = draftPrefill.endPoint
  if (draftPrefill.targetMw != null) form.targetDownMw = draftPrefill.targetMw
  const sid = pickSchemeByDraft()
  if (sid !== undefined) form.schemeId = sid
  if (draftPrefill.summary) form.remark = String(draftPrefill.summary).slice(0, 200)
  open.value = true
}

function submitForm() {
  formRef.value.validate(valid => {
    if (!valid) return
    if (form.endPoint < form.startPoint) {
      proxy.$modal.msgWarning('结束点不能小于起始点')
      return
    }
    saving.value = true
    addDemand({ ...form }).then(() => {
      proxy.$modal.msgSuccess('已创建')
      open.value = false
      getList()
    }).finally(() => { saving.value = false })
  })
}

function handleAdvise(row) {
  proxy.$router.push({ path: '/ai/advice', query: { demandId: row.demandId } })
}

function toDraftScheme() {
  proxy.$router.push({ path: '/ai/chat', query: { mode: 'scheme' } })
}

function handlePlan(row) {
  if (!row || writeBusy.value) return
  planningId.value = row.demandId
  proxy.$modal.confirm('按所选方案分摊目标并生成调控计划？16 个户号逐条写入，请稍候，不要重复点击。').then(() => {
    return planDemand(row.demandId)
  }).then(res => {
    if (!res) return
    proxy.$modal.msgSuccess(res.msg || '编制完成')
    // 列表行触发的编制同样把「一条链」推进到 ④，与建议卡里的确认编制口径一致
    if (currentRow.value && currentRow.value.demandId === row.demandId) {
      chainStage.value = Math.max(chainStage.value, 4)
    }
    markRowStatus(row.demandId, 'PLANNED')
    getList()
    handleAlloc(row) // 编制完成后自动展示分摊说明
  }).catch(err => {
    if (isUserCancel(err)) return
    return recoverDemandProgress(row.demandId, err)
  }).finally(() => {
    if (planningId.value === row.demandId) planningId.value = null
  })
}

/** 演示一键执行：编制 → 下发 → 出结果 */
function handleExecute(row) {
  if (!row || planningId.value != null || dispatchingId.value != null || executingId.value != null) return
  executingId.value = row.demandId
  proxy.$modal.confirm(`对需求「${row.demandNo}」执行一键演示：自动完成编制 → 下发 → 结算出结果？`).then(() => {
    return executeDemand(row.demandId).then(res => {
      const d = (res && res.data) ? res.data : (res || {})
      execFailed.value = false
      execErrorMsg.value = ''
      execResult.value = {
        ...d,
        demandId: d.demandId || row.demandId,
        demandNo: d.demandNo || row.demandNo,
        title: d.title || row.title,
        tradeDate: d.tradeDate || row.tradeDate
      }
      execOpen.value = true
      proxy.$modal.msgSuccess(res.msg || '一键执行完成')
      // 一键执行已经走完编制+下发，直接把链推到最后一步
      if (currentRow.value && currentRow.value.demandId === row.demandId) chainStage.value = 5
      getList()
    }).catch(err => {
      // 展示后端返回的中文提示原文（含「下一步」），而不是笼统的“请求失败”
      let msg = (err && err.message) ? err.message : '一键执行失败，请稍后重试'
      if (msg.toLowerCase().includes('timeout') || msg.includes('超时')) {
        msg = '系统接口请求超时。服务端可能仍在写入，请稍候再看状态，不要马上重试。'
      }
      execFailed.value = true
      execErrorMsg.value = msg
      execResult.value = { demandId: row.demandId, demandNo: row.demandNo, title: row.title, tradeDate: row.tradeDate }
      execOpen.value = true
      getList()
      return recoverDemandProgress(row.demandId, err)
    }).finally(() => {
      executingId.value = null
    })
  }).catch(err => {
    if (isUserCancel(err)) executingId.value = null
  })
}

/** 分摊说明：各户号能力来源 / 权重 / 分得 MW / 是否触顶 */
function handleAlloc(row) {
  allocOpen.value = true
  allocLoading.value = true
  alloc.value = {
    title: row.title,
    targetMw: row.targetDownMw,
    startPoint: row.startPoint,
    endPoint: row.endPoint,
    rows: []
  }
  getDemandAllocation(row.demandId).then(res => {
    const d = (res && res.data) ? res.data : (res || {})
    alloc.value = {
      ...d,
      title: d.title || row.title,
      targetMw: d.targetMw ?? row.targetDownMw,
      startPoint: d.startPoint ?? row.startPoint,
      endPoint: d.endPoint ?? row.endPoint,
      rows: d.rows || d.items || []
    }
  }).catch(err => {
    // request.js 拦截器已弹出后端 msg，这里只在异常无文案时兜底
    if (!err || !err.message) proxy.$modal.msgError('获取分摊明细失败')
    allocOpen.value = false
  }).finally(() => {
    allocLoading.value = false
  })
}

function handleDispatch(row) {
  if (!row || writeBusy.value) return
  if (row.status !== 'PLANNED') {
    proxy.$modal.msgWarning('请先完成编制，状态变为已编制后再下发')
    return
  }
  dispatchingId.value = row.demandId
  proxy.$modal.confirm('模拟下发该需求关联的全部草稿计划？逐户计算执行结果，请稍候，不要重复点击。').then(() => {
    return dispatchDemand(row.demandId)
  }).then(res => {
    if (!res) return
    // ⑤ 模拟下发完成，成绩单数据就绪
    if (currentRow.value && currentRow.value.demandId === row.demandId) chainStage.value = 5
    markRowStatus(row.demandId, 'DISPATCHED')
    getList()
    if (dispatchingId.value === row.demandId) dispatchingId.value = null
    const tradeDate = row.tradeDate ? String(row.tradeDate).substring(0, 10) : undefined
    return proxy.$modal.confirm((res.msg || '已下发') + '。负荷「调控后」曲线已更新，是否打开单日负荷分析？').then(() => {
      proxy.$router.push({
        path: '/load/daily',
        query: { ...(tradeDate ? { tradeDate } : {}), live: '1' }
      })
    }).catch(() => {})
  }).catch(err => {
    if (isUserCancel(err)) return
    return recoverDemandProgress(row.demandId, err)
  }).finally(() => {
    if (dispatchingId.value === row.demandId) dispatchingId.value = null
  })
}

function handleDelete(row) {
  proxy.$modal.confirm('确认删除该需求及其草稿计划？').then(() => {
    return delDemand(row.demandId)
  }).then(() => {
    proxy.$modal.msgSuccess('已删除')
    getList()
  }).catch(() => {})
}

applyPriceCompareQuery()
loadSchemes()
getList()
</script>

<style scoped>
.vpp-next-steps {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 8px;
}

.vpp-alloc-bars {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.vpp-bar-label {
  font-size: 12px;
  color: var(--vpp-text-muted);
  margin-bottom: 4px;
}

.vpp-bar-label b {
  color: var(--vpp-text-strong);
  font-variant-numeric: tabular-nums;
}

.table-note {
  margin-top: 8px;
  font-size: 12px;
  color: var(--vpp-text-muted);
}

.vpp-rate {
  margin-top: 4px;
  line-height: 1.4;
}

.vpp-rate b {
  color: var(--vpp-text-strong);
  font-variant-numeric: tabular-nums;
}

.vpp-rate-sub {
  display: block;
  font-size: 11px;
  color: var(--vpp-text-muted);
}

/* 调控任务一条链 + 方案建议卡 */
.vpp-chain-row {
  margin-bottom: 4px;
}

.vpp-chain-card,
.vpp-advice-card {
  height: 100%;
}

.vpp-chain-card :deep(.vpp-step-go) {
  cursor: pointer;
}

.vpp-chain-card :deep(.vpp-step-go .el-step__title) {
  color: var(--el-color-primary);
}

.vpp-card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.vpp-empty-tip {
  padding: 24px 8px;
  text-align: center;
  font-size: 13px;
  color: var(--vpp-text-muted);
}

.vpp-advice-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(120px, 1fr));
  gap: 10px;
  margin-bottom: 12px;
}

.vpp-ag-label {
  font-size: 12px;
  color: var(--vpp-text-muted);
  margin-bottom: 4px;
}

.vpp-ag-value {
  font-size: 14px;
  color: var(--vpp-text-strong);
  font-variant-numeric: tabular-nums;
}

.vpp-constraints {
  border: 1px solid var(--vpp-border, #ebeef5);
  border-radius: 6px;
  padding: 8px 10px;
  margin-bottom: 10px;
}

.vpp-c-row {
  display: flex;
  align-items: center;
  gap: 6px;
  line-height: 26px;
}

.vpp-c-label {
  font-size: 13px;
  min-width: 190px;
}

.vpp-c-text {
  font-size: 12px;
}

.vpp-c-icon.pass,
.vpp-c-text.pass {
  color: #67c23a;
}

.vpp-c-icon.fail,
.vpp-c-text.fail {
  color: #f56c6c;
}

.vpp-c-icon.skip,
.vpp-c-text.skip,
.vpp-c-icon.unknown,
.vpp-c-text.unknown {
  color: #909399;
}

.vpp-rejects {
  margin-bottom: 10px;
}

.vpp-reject-row {
  font-size: 12px;
  color: var(--vpp-text-muted);
  line-height: 22px;
}

.vpp-reject-row b {
  color: var(--vpp-text-strong);
  margin-right: 6px;
}

.vpp-advice-sum {
  margin-bottom: 6px;
}

.vpp-advice-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 10px;
}

.vpp-advice-hint {
  font-size: 12px;
  color: var(--vpp-text-muted);
}

.vpp-form-tip {
  margin-left: 8px;
  font-size: 12px;
  color: var(--vpp-text-muted);
}

.vpp-draft-text {
  margin: 10px 0 6px;
}

.vpp-sub {
  color: var(--vpp-text-muted);
  font-size: 12px;
}
</style>
