<template>
  <div class="home-wrap">
    <!-- ================= Hero ================= -->
    <section class="hero">
      <div class="hero-copy">
        <div class="eyebrow">GatherEnergy · Campus VPP</div>
        <h1>聚能云枢</h1>
        <p>聚合可调负荷资源，完成申报、调控与收益复盘的教学仿真闭环。</p>

        <ul class="hero-stats">
          <li v-for="s in stats" :key="s.label">
            <b>{{ s.value }}</b>
            <span>{{ s.label }}</span>
          </li>
        </ul>

        <div class="hero-actions">
          <el-button type="primary" @click="$router.push('/cockpit')">打开运营驾驶舱</el-button>
          <el-button @click="$router.push('/resource/customer')">管理聚合用户</el-button>
        </div>
      </div>

      <!-- 右侧：聚合示意图。纯 CSS，不依赖 canvas，首屏不抢渲染资源 -->
      <div class="hero-visual" aria-hidden="true">
        <span class="orbit orbit-1"></span>
        <span class="orbit orbit-2"></span>
        <span class="orbit orbit-3"></span>
        <span class="core">
          <b>VPP</b>
          <em>聚合</em>
        </span>
      </div>
    </section>

    <!-- ================= 模块入口 ================= -->
    <section class="module-grid">
      <button
        type="button"
        class="mod"
        v-for="m in modules"
        :key="m.path"
        @click="$router.push(m.path)"
      >
        <span class="mod-mark">{{ m.mark }}</span>
        <span class="mod-title">{{ m.title }}</span>
        <span class="mod-desc">{{ m.desc }}</span>
        <span class="mod-go">进入 ›</span>
      </button>
    </section>

    <!-- ================= 业务闭环 ================= -->
    <section class="flow">
      <div class="flow-title">业务闭环</div>
      <div class="flow-steps">
        <div class="step" v-for="(s, i) in steps" :key="s">
          <span class="num">{{ i + 1 < 10 ? '0' + (i + 1) : i + 1 }}</span>
          <span class="stxt">{{ s }}</span>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup name="Index">
const stats = [
  { value: '10', label: '聚合户号' },
  { value: '40', label: '接入设备' },
  { value: '4', label: '资源类型' },
  { value: '96', label: '点负荷曲线' }
]

const modules = [
  { title: '运营驾驶舱', desc: '容量、成功率与收益总览', path: '/cockpit', mark: '01' },
  { title: '聚合用户', desc: '维护签约电力用户档案', path: '/resource/customer', mark: '02' },
  { title: '户号资源', desc: '负荷 / 光伏 / 储能 / 充电桩', path: '/resource/meter', mark: '03' },
  { title: '负荷分析', desc: '96 点日负荷曲线', path: '/load/daily', mark: '04' },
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

/* ---------------- Hero ---------------- */
.hero {
  position: relative;
  display: grid;
  grid-template-columns: 1.5fr 0.9fr;
  gap: 24px;
  padding: 30px 30px 28px 26px;
  border-radius: 8px;
  background: var(--vpp-bg-panel-solid, #0a1f33);
  border: 1px solid var(--vpp-border-soft, rgba(143, 183, 230, 0.12));
  border-left: 3px solid var(--vpp-cyan, #3aa0d8);
  color: var(--vpp-text-strong, #e8f6ff);
  overflow: hidden;
}
/* 右上角一层冷光，hero 不再是一块纯色板 */
.hero::after {
  content: '';
  position: absolute;
  top: -120px;
  right: -80px;
  width: 460px;
  height: 320px;
  background: radial-gradient(closest-side, rgba(58, 160, 216, 0.18), transparent 72%);
  pointer-events: none;
}

.hero-copy { position: relative; z-index: 1; }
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

/* ---- 四个静态口径：都是项目事实，不是业务实时数据 ---- */
.hero-stats {
  display: flex;
  flex-wrap: wrap;
  gap: 0;
  margin: 0 0 22px;
  padding: 0;
  list-style: none;
}
.hero-stats li {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 0 20px;
  border-left: 1px solid rgba(143, 183, 230, 0.16);
}
.hero-stats li:first-child { padding-left: 0; border-left: 0; }
.hero-stats b {
  font-size: 22px;
  font-weight: 650;
  line-height: 1;
  font-variant-numeric: tabular-nums;
  color: var(--vpp-cyan, #3aa0d8);
}
.hero-stats span {
  color: var(--vpp-text-muted, #8fb7e6);
  font-size: 12px;
  letter-spacing: 0.02em;
}

.hero-actions { display: flex; gap: 12px; flex-wrap: wrap; }

/* ---- 右侧聚合示意：三层轨道 + 核心 ---- */
.hero-visual {
  position: relative;
  min-height: 200px;
  display: grid;
  place-items: center;
}
.orbit {
  position: absolute;
  top: 50%;
  left: 50%;
  border: 1px dashed rgba(58, 160, 216, 0.22);
  border-radius: 50%;
  transform: translate(-50%, -50%);
}
/* 轨道上挂一颗运行的点，旋转才看得出来 */
.orbit::before {
  content: '';
  position: absolute;
  top: -3px;
  left: 50%;
  width: 6px;
  height: 6px;
  margin-left: -3px;
  border-radius: 50%;
  background: var(--vpp-cyan, #3aa0d8);
  box-shadow: 0 0 10px rgba(58, 160, 216, 0.9);
}
.orbit-1 { width: 108px; height: 108px; animation: vpp-spin 14s linear infinite; }
.orbit-2 { width: 156px; height: 156px; animation: vpp-spin 24s linear infinite reverse; }
.orbit-2::before { background: var(--vpp-mint, #3cb889); box-shadow: 0 0 10px rgba(60, 184, 137, 0.9); }
/* 最大轨道必须小于 .hero-visual 的高度：.hero 上有 overflow:hidden，超出去会被切平 */
.orbit-3 { width: 204px; height: 204px; border-style: solid; border-color: rgba(58, 160, 216, 0.1); animation: vpp-spin 40s linear infinite; }
.orbit-3::before { display: none; }

.core {
  position: relative;
  z-index: 1;
  display: grid;
  place-items: center;
  gap: 2px;
  width: 84px;
  height: 84px;
  border-radius: 10px;
  background: radial-gradient(circle at 50% 12%, #14405f 0%, #0b2437 68%);
  border: 1px solid rgba(58, 160, 216, 0.5);
  box-shadow: 0 0 0 6px rgba(58, 160, 216, 0.06), 0 0 28px rgba(58, 160, 216, 0.25);
}
.core b {
  font-size: 19px;
  font-weight: 700;
  letter-spacing: 0.06em;
  color: #e8f6ff;
}
.core em {
  font-style: normal;
  font-size: 10px;
  letter-spacing: 0.18em;
  color: var(--vpp-cyan, #3aa0d8);
}
@keyframes vpp-spin {
  from { transform: translate(-50%, -50%) rotate(0deg); }
  to { transform: translate(-50%, -50%) rotate(360deg); }
}

/* ---------------- 模块入口 ---------------- */
.module-grid {
  margin-top: 16px;
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
}
.mod {
  position: relative;
  display: block;
  width: 100%;
  text-align: left;
  background: var(--vpp-bg-panel-solid, #0a1f33);
  border: 1px solid var(--vpp-border-soft, rgba(143, 183, 230, 0.12));
  border-radius: 6px;
  padding: 16px 14px 14px;
  color: inherit;
  font: inherit;
  cursor: pointer;
  overflow: hidden;
  transition: border-color 0.16s ease, background 0.16s ease, transform 0.16s ease;
}
.mod:hover,
.mod:focus-visible {
  border-color: rgba(58, 160, 216, 0.5);
  background: #0c2740;
  transform: translateY(-2px);
  outline: none;
}
/* 悬停时左上角亮一条边，卡片有"被选中"的感觉 */
.mod::before {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  width: 2px;
  height: 100%;
  background: var(--vpp-cyan, #3aa0d8);
  opacity: 0;
  transition: opacity 0.16s ease;
}
.mod:hover::before,
.mod:focus-visible::before { opacity: 1; }

.mod-mark {
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  letter-spacing: 0.08em;
  color: var(--vpp-cyan, #3aa0d8);
}
.mod-title {
  display: block;
  margin-top: 10px;
  font-size: 15px;
  font-weight: 600;
  color: var(--vpp-text-strong, #e8f6ff);
}
.mod-desc {
  display: block;
  margin-top: 6px;
  color: var(--vpp-text-muted, #8fb7e6);
  font-size: 13px;
  line-height: 1.5;
}
/* 右下角大号水印数字，卡片不再是三段干巴巴的文字 */
.mod-go {
  position: absolute;
  right: 12px;
  bottom: 11px;
  color: rgba(58, 160, 216, 0.55);
  font-size: 11px;
  letter-spacing: 0.04em;
  opacity: 0;
  transform: translateX(-4px);
  transition: opacity 0.16s ease, transform 0.16s ease;
}
.mod:hover .mod-go,
.mod:focus-visible .mod-go { opacity: 1; transform: translateX(0); }

/* ---------------- 业务闭环 ---------------- */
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
  margin-bottom: 14px;
  font-size: 14px;
}
/* 步骤之间用一条虚线串起来，读起来是"流程"而不是五个标签 */
.flow-steps {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px 0;
}
.step {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding-right: 34px;
  color: var(--vpp-text, #c8dced);
  font-size: 13px;
}
.step::after {
  content: '';
  position: absolute;
  right: 10px;
  top: 50%;
  width: 14px;
  height: 1px;
  background: linear-gradient(90deg, rgba(58, 160, 216, 0.55), rgba(58, 160, 216, 0.1));
}
.step:last-child { padding-right: 0; }
.step:last-child::after { display: none; }
.num {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  background: rgba(58, 160, 216, 0.14);
  border: 1px solid rgba(58, 160, 216, 0.35);
  color: var(--vpp-cyan, #3aa0d8);
  font-size: 10px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

/* ---------------- 响应式 ---------------- */
@media (max-width: 1100px) {
  .hero { grid-template-columns: 1fr; }
  /* 窄屏把示意压矮，轨道直径必须跟着收，否则会被 hero 的 overflow 切掉 */
  .hero-visual { min-height: 168px; }
  .orbit-3 { width: 158px; height: 158px; }
  .orbit-2 { width: 122px; height: 122px; }
  .orbit-1 { width: 88px; height: 88px; }
}
@media (max-width: 960px) {
  .module-grid { grid-template-columns: 1fr 1fr; }
  .hero-copy h1 { font-size: 30px; }
}
@media (max-width: 560px) {
  .module-grid { grid-template-columns: 1fr; }
  .hero-stats li { padding: 0 14px; }
  .hero-stats b { font-size: 19px; }
}

/* 系统开启"减少动态效果"时，轨道停止旋转 */
@media (prefers-reduced-motion: reduce) {
  .orbit { animation: none !important; }
}
</style>
