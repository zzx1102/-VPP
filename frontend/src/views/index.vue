<template>
  <div class="home-wrap">
    <div class="hero">
      <div class="hero-copy">
        <div class="eyebrow">GatherEnergy · Campus VPP</div>
        <h1>聚能云枢</h1>
        <p>聚合可调负荷资源，完成申报、调控与收益复盘的教学仿真闭环。</p>
        <div class="hero-actions">
          <el-button type="primary" @click="$router.push('/cockpit')">打开运营驾驶舱</el-button>
          <el-button @click="$router.push('/resource/customer')">管理聚合用户</el-button>
        </div>
      </div>
      <div class="hero-visual" aria-hidden="true">
        <div class="pulse-line"></div>
        <div class="core">VPP</div>
      </div>
    </div>

    <div class="module-grid">
      <div class="mod" v-for="m in modules" :key="m.path" @click="$router.push(m.path)">
        <div class="mod-mark">{{ m.mark }}</div>
        <div class="mod-title">{{ m.title }}</div>
        <div class="mod-desc">{{ m.desc }}</div>
      </div>
    </div>

    <div class="flow">
      <div class="flow-title">业务闭环</div>
      <div class="flow-steps">
        <div class="step" v-for="(s, i) in steps" :key="s">
          <span class="num">{{ i + 1 }}</span>
          <span>{{ s }}</span>
          <i v-if="i < steps.length - 1" class="arrow">→</i>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup name="Index">
const modules = [
  { title: '运营驾驶舱', desc: '容量、成功率与收益总览', path: '/cockpit', mark: '01' },
  { title: '聚合用户', desc: '维护签约电力用户档案', path: '/resource/customer', mark: '02' },
  { title: '户号资源', desc: '负荷 / 光伏 / 储能 / 充电桩', path: '/resource/meter', mark: '03' },
  { title: '负荷分析', desc: '96 点曲线与多日对比', path: '/load/daily', mark: '04' },
  { title: '可调能力', desc: '用户申报与运营汇总', path: '/flex/summary', mark: '05' },
  { title: '调控管理', desc: '计划下发与执行监控', path: '/control/plan', mark: '06' },
  { title: '碳排放中和', desc: '排放、调控减排与绿电抵消', path: '/carbon', mark: '07' }
]
const steps = ['资源聚合', '可调申报', '调控执行', '碳中和复盘', '收益测算']
</script>

<style scoped lang="scss">
.home-wrap {
  padding: 20px;
  min-height: calc(100vh - 84px);
  color: var(--vpp-text, #c8dced);
}
.hero {
  display: grid;
  grid-template-columns: 1.5fr 0.9fr;
  gap: 24px;
  padding: 28px 28px 28px 24px;
  border-radius: 8px;
  background: var(--vpp-bg-panel-solid, #0a1f33);
  border: 1px solid var(--vpp-border-soft, rgba(143, 183, 230, 0.12));
  border-left: 3px solid var(--vpp-cyan, #3aa0d8);
  color: var(--vpp-text-strong, #e8f6ff);
  overflow: hidden;
  position: relative;
}
.eyebrow {
  color: var(--vpp-mint, #3cb889);
  font-size: 12px;
  letter-spacing: 0.08em;
  margin-bottom: 10px;
  text-transform: none;
}
.hero-copy h1 {
  margin: 0 0 10px;
  font-size: 36px;
  font-weight: 650;
  letter-spacing: 0.12em;
}
.hero-copy p {
  margin: 0 0 20px;
  color: var(--vpp-text-muted, #8fb7e6);
  max-width: 520px;
  line-height: 1.7;
  font-size: 14px;
}
.hero-actions { display: flex; gap: 12px; flex-wrap: wrap; }
.hero-visual {
  position: relative;
  min-height: 160px;
  display: grid;
  place-items: center;
}
.pulse-line {
  position: absolute;
  width: 70%;
  height: 1px;
  background: linear-gradient(90deg, transparent, rgba(58, 160, 216, 0.55), transparent);
}
.core {
  width: 68px;
  height: 68px;
  border-radius: 8px;
  display: grid;
  place-items: center;
  font-weight: 700;
  letter-spacing: 0.06em;
  color: #e8f6ff;
  background: #0d2a40;
  border: 1px solid rgba(58, 160, 216, 0.45);
  box-shadow: none;
}

.module-grid {
  margin-top: 16px;
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
}
.mod {
  background: var(--vpp-bg-panel-solid, #0a1f33);
  border: 1px solid var(--vpp-border-soft, rgba(143, 183, 230, 0.12));
  border-radius: 6px;
  padding: 16px 14px;
  cursor: pointer;
  transition: border-color 0.15s ease, background 0.15s ease;
}
.mod:hover {
  border-color: rgba(58, 160, 216, 0.45);
  background: #0c2740;
}
.mod-mark {
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  letter-spacing: 0.08em;
  color: var(--vpp-cyan, #3aa0d8);
  margin-bottom: 10px;
}
.mod-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--vpp-text-strong, #e8f6ff);
}
.mod-desc {
  margin-top: 6px;
  color: var(--vpp-text-muted, #8fb7e6);
  font-size: 13px;
  line-height: 1.5;
}

.flow {
  margin-top: 16px;
  background: var(--vpp-bg-panel-solid, #0a1f33);
  border: 1px solid var(--vpp-border-soft, rgba(143, 183, 230, 0.12));
  border-radius: 6px;
  padding: 16px 18px;
}
.flow-title {
  font-weight: 600;
  color: var(--vpp-text-strong, #e8f6ff);
  margin-bottom: 12px;
  font-size: 14px;
}
.flow-steps { display: flex; flex-wrap: wrap; gap: 8px; align-items: center; }
.step {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  color: var(--vpp-text, #c8dced);
  font-size: 13px;
}
.num {
  width: 22px;
  height: 22px;
  border-radius: 4px;
  display: grid;
  place-items: center;
  background: rgba(58, 160, 216, 0.16);
  color: var(--vpp-cyan, #3aa0d8);
  font-size: 11px;
  font-weight: 700;
}
.arrow { color: rgba(143, 183, 230, 0.45); margin: 0 2px; }

@media (max-width: 960px) {
  .hero { grid-template-columns: 1fr; }
  .module-grid { grid-template-columns: 1fr 1fr; }
}
@media (max-width: 560px) {
  .module-grid { grid-template-columns: 1fr; }
}
</style>
