<template>
  <div class="login">
    <div class="bg"></div>

    <!-- 左侧：等距三维园区（纯 SVG，无额外依赖，不拖慢首屏） -->
    <div class="scene-wrap">
      <div class="stage">
        <div class="halo"></div>
        <div ref="stageRef" class="stage-inner">
          <svg
            class="scene"
            viewBox="-456 -392 1020 1088"
            preserveAspectRatio="xMidYMid meet"
            aria-hidden="true"
            v-html="sceneMarkup"
          ></svg>
        </div>
      </div>

      <div class="headline">
        <span class="eyebrow"><i></i>VPP · LOAD AGGREGATION</span>
        <h1>虚拟电厂<br />负荷聚合调控平台</h1>
        <p>聚合楼宇空调、分布式光伏、用户侧储能与充电设施，<br />以秒级指令参与电网需求响应与辅助服务。</p>
      </div>

      <div class="kpis">
        <div class="kpi"><em>平台聚合容量</em><strong>12.48<small>MW</small></strong></div>
        <div class="kpi is-green"><em>可调能力</em><strong>3.62<small>MW</small></strong></div>
        <div class="kpi is-orange"><em>响应时延</em><strong>4.7<small>s</small></strong></div>
        <div class="kpi"><em>在线户号</em><strong>128<small>户</small></strong></div>
      </div>
    </div>

    <!-- 右侧：带厚度的玻璃登录卡 -->
    <div class="login-side">
      <div class="login-panel">
        <div class="brand">
          <div class="brand-mark">
            <svg viewBox="0 0 24 24" fill="none">
              <circle cx="12" cy="12" r="3.2" fill="#7fe0ff" />
              <circle cx="12" cy="12" r="7.6" stroke="#58c8ee" stroke-width="1.1" stroke-opacity=".7" stroke-dasharray="3.4 3.2" />
              <path d="M12 2.2v3.1M12 18.7v3.1M2.2 12h3.1M18.7 12h3.1" stroke="#58c8ee" stroke-width="1.35" stroke-linecap="round" />
            </svg>
          </div>
          <div class="brand-text">
            <h1>{{ title }}</h1>
            <p>负荷类虚拟电厂仿真运营平台</p>
          </div>
        </div>

        <div class="divider"></div>

        <el-form ref="loginRef" :model="loginForm" :rules="loginRules" class="login-form">
          <el-form-item prop="username">
            <el-input v-model="loginForm.username" type="text" size="large" autocomplete="off" placeholder="请输入账号">
              <template #prefix><svg-icon icon-class="user" class="input-icon" /></template>
            </el-input>
          </el-form-item>

          <el-form-item prop="password">
            <el-input v-model="loginForm.password" type="password" size="large" autocomplete="off" placeholder="请输入密码" @keyup.enter="handleLogin">
              <template #prefix><svg-icon icon-class="password" class="input-icon" /></template>
            </el-input>
          </el-form-item>

          <el-form-item prop="code" v-if="captchaEnabled">
            <div class="captcha-row">
              <el-input v-model="loginForm.code" size="large" autocomplete="off" placeholder="请输入验证码" @keyup.enter="handleLogin">
                <template #prefix><svg-icon icon-class="validCode" class="input-icon" /></template>
              </el-input>
              <div class="login-code">
                <img :src="codeUrl" @click="getCode" class="login-code-img" alt="验证码，点击刷新" />
              </div>
            </div>
          </el-form-item>

          <div class="login-extra">
            <el-checkbox v-model="loginForm.rememberMe">记住密码</el-checkbox>
            <span class="env-tag"><i></i>DEMO 演示环境</span>
          </div>

          <el-button :loading="loading" size="large" type="primary" class="login-btn" @click.prevent="handleLogin">
            <span v-if="!loading">进入系统</span>
            <span v-else>登录中...</span>
          </el-button>
        </el-form>

        <!-- 按钮与版权之间的状态条：把这段空档填住，也给演示一个"系统是活的"信号。
             刻意复用左侧 KPI 的 4.7s，不另编数字。 -->
        <div class="panel-status">
          <span class="is-on"><i></i>调度链路正常</span>
          <span class="panel-status-sep"></span>
          <span>响应时延 4.7s</span>
        </div>

        <div class="panel-foot">{{ title }} · GatherEnergy Cloud Hub</div>
      </div>
    </div>

    <div class="el-login-footer">
      <span>{{ footerContent }}</span>
    </div>
  </div>
</template>

<script setup>
import { getCodeImg } from "@/api/login"
import Cookies from "js-cookie"
import { encrypt, decrypt } from "@/utils/jsencrypt"
import useUserStore from '@/store/modules/user'
import defaultSettings from '@/settings'

const title = import.meta.env.VITE_APP_TITLE
const footerContent = defaultSettings.footerContent
const userStore = useUserStore()
const route = useRoute()
const router = useRouter()
const { proxy } = getCurrentInstance()

const loginForm = ref({
  username: "",
  password: "",
  rememberMe: false,
  code: "",
  uuid: ""
})

const loginRules = {
  username: [{ required: true, trigger: "blur", message: "请输入账号" }],
  password: [{ required: true, trigger: "blur", message: "请输入密码" }],
  code: [{ required: true, trigger: "change", message: "请输入验证码" }]
}

const codeUrl = ref("")
const loading = ref(false)
const captchaEnabled = ref(true)
const redirect = ref(undefined)

watch(route, (newRoute) => {
  redirect.value = newRoute.query && newRoute.query.redirect
}, { immediate: true })

function handleLogin() {
  proxy.$refs.loginRef.validate(valid => {
    if (valid) {
      loading.value = true
      if (loginForm.value.rememberMe) {
        Cookies.set("username", loginForm.value.username, { expires: 30 })
        Cookies.set("password", encrypt(loginForm.value.password), { expires: 30 })
        Cookies.set("rememberMe", loginForm.value.rememberMe, { expires: 30 })
      } else {
        Cookies.remove("username")
        Cookies.remove("password")
        Cookies.remove("rememberMe")
      }
      userStore.login(loginForm.value).then(() => {
        const query = route.query
        const otherQueryParams = Object.keys(query).reduce((acc, cur) => {
          if (cur !== "redirect") acc[cur] = query[cur]
          return acc
        }, {})
        router.push({ path: redirect.value || "/cockpit", query: otherQueryParams })
      }).catch(() => {
        loading.value = false
        if (captchaEnabled.value) getCode()
      })
    }
  })
}

function getCode() {
  getCodeImg().then(res => {
    captchaEnabled.value = res.captchaEnabled === undefined ? true : res.captchaEnabled
    if (captchaEnabled.value) {
      codeUrl.value = "data:image/gif;base64," + res.img
      loginForm.value.uuid = res.uuid
    }
  })
}

function getCookie() {
  const username = Cookies.get("username")
  const password = Cookies.get("password")
  const rememberMe = Cookies.get("rememberMe")
  loginForm.value = {
    username: username === undefined ? loginForm.value.username : username,
    password: password === undefined ? loginForm.value.password : decrypt(password),
    rememberMe: rememberMe === 'true'
  }
}

// ============================================================
// 三维园区：等距投影手算，一次生成静态 SVG
//
// 这里是"登录页背景"，不是驾驶舱。判断标准只有一条：
// 一眼能认出是能源园区（风机 / 光伏 / 储能 / 楼宇 / 并网），
// 并且看得出体积和前后关系。所以只用平面多边形 + 三面明暗，
// 不引 three.js —— 登录页不该为背景多背 1.3MB。
// ============================================================
const K = Math.cos(Math.PI / 6)
const S = 0.5
// 世界坐标 (x 向右, z 向左下, y 向上) -> 屏幕坐标
const sc = (x, y, z) => [(x - z) * K, (x + z) * S - y]
const pp = pts => pts.map(p => p[0].toFixed(1) + ',' + p[1].toFixed(1)).join(' ')

// 每种材质三面三色：顶面最亮、右前面中等、左前面最暗。
// 立体感几乎全靠这三个值的差距，颜色本身反而次要。
const PAL = {
  base:   { top: '#0e283a', front: '#071726', side: '#04101b' },
  tower:  { top: '#3c93b6', front: '#1c5473', side: '#0d2f42' },
  build:  { top: '#2f7d9f', front: '#164560', side: '#0f3549' },
  store:  { top: '#219a7f', front: '#115748', side: '#0a3a32' },
  pcc:    { top: '#3f9cbf', front: '#1f5f80', side: '#123c52' }
}
const EDGE = 'rgba(96,194,238,.30)'

function buildScene() {
  const out = []
  const items = []
  const raw = s => out.push({ raw: s })
  const add = (d, fn) => items.push({ d, fn })

  function push(pts3, fill, o = {}) {
    out.push({
      p: pp(pts3.map(p => sc(p[0], p[1], p[2]))),
      f: fill,
      s: o.s === undefined ? EDGE : o.s,
      w: o.w || 1,
      op: o.op === undefined ? 1 : o.op,
      extra: o.extra || ''
    })
  }

  // 立方体：左前面 + 右前面 + 顶面。这个顺序保证自遮挡正确。
  function cube(x, y, z, w, d, h, pal, o = {}) {
    push([[x, y, z + d], [x + w, y, z + d], [x + w, y + h, z + d], [x, y + h, z + d]], pal.side, o)
    push([[x + w, y, z], [x + w, y, z + d], [x + w, y + h, z + d], [x + w, y + h, z]], pal.front, o)
    push([[x, y + h, z], [x + w, y + h, z], [x + w, y + h, z + d], [x, y + h, z + d]], pal.top, o)
  }

  function shadow(cx, cz, r, op = .38) {
    const c = sc(cx, 0.6, cz)
    raw(`<ellipse cx="${c[0].toFixed(1)}" cy="${c[1].toFixed(1)}" rx="${(r * K * 2).toFixed(1)}" ry="${(r * 0.6).toFixed(1)}" fill="rgba(0,0,0,${op})" filter="url(#pkBlurBig)"/>`)
  }

  // ---------- 远景地面网格：最先画，垫在最底下，给"无限平面"的纵深 ----------
  add(-10001, () => {
    const g = [], O = 320, Y = -10
    for (let i = -6; i < 19; i++) {
      const t = 50 * i
      const a = sc(t, Y, -O), b = sc(t, Y, 520 + O)
      g.push(`<line x1="${a[0].toFixed(1)}" y1="${a[1].toFixed(1)}" x2="${b[0].toFixed(1)}" y2="${b[1].toFixed(1)}"/>`)
      const c = sc(-O, Y, t), e = sc(640 + O, Y, t)
      g.push(`<line x1="${c[0].toFixed(1)}" y1="${c[1].toFixed(1)}" x2="${e[0].toFixed(1)}" y2="${e[1].toFixed(1)}"/>`)
    }
    raw(`<g stroke="rgba(96,194,238,.055)" stroke-width="1">${g.join('')}</g>`)
  })

  // ---------- 地台 ----------
  // 台面必须正好在 y = 0。原先台体是 0~46、台面在 46，
  // 而所有实体都从 y = 0 起，等于每个东西都埋进台面 46 单位：
  // 楼没有"脚"，窗格一路画到地下；风机塔基整个沉下去，
  // 只剩上半截露在台面上，看起来就是"塔悬在半空"。
  // 现在台体改成 -46~0，台面落到 0，实体底边正好坐在台面上。
  add(-9999, () => {
    cube(0, -46, 0, 640, 520, 46, PAL.base, { s: 'rgba(96,194,238,.18)' })
    const lines = []
    for (let i = 1; i < 13; i++) {
      const t = 50 * i
      const a = sc(t, 0, 0), b = sc(t, 0, 520)
      lines.push(`<line x1="${a[0].toFixed(1)}" y1="${a[1].toFixed(1)}" x2="${b[0].toFixed(1)}" y2="${b[1].toFixed(1)}"/>`)
    }
    for (let i = 1; i < 11; i++) {
      const t = 50 * i
      const a = sc(0, 0, t), b = sc(640, 0, t)
      lines.push(`<line x1="${a[0].toFixed(1)}" y1="${a[1].toFixed(1)}" x2="${b[0].toFixed(1)}" y2="${b[1].toFixed(1)}"/>`)
    }
    raw(`<g stroke="rgba(96,194,238,.10)" stroke-width="1">${lines.join('')}</g>`)
    const top = pp([[0, 0, 0], [640, 0, 0], [640, 0, 520], [0, 0, 520]].map(p => sc(p[0], p[1], p[2])))
    raw(`<polygon points="${top}" fill="none" stroke="rgba(126,224,255,.55)" stroke-width="1.8" filter="url(#pkGlowSm)"/>`)
    // 台座侧面高光条：强调这是"实体基座"而不是一张贴图
    const e1 = sc(640, 0, 0), e2 = sc(640, -38, 0), e3 = sc(640, -38, 520), e4 = sc(640, 0, 520)
    raw(`<polygon points="${pp([e1, e2, e3, e4])}" fill="none" stroke="rgba(126,224,255,.22)" stroke-width="1"/>`)
  })

  // ---------- 光伏阵列 ----------
  function pvPanel(x, z, w, d, lift) {
    push([[x, 0, z], [x + w, 0, z], [x + w, lift, z + d], [x, lift, z + d]], 'url(#pkPvGrad)', { s: 'rgba(176,228,255,.9)', w: 1.4 })
    const g = []
    for (let i = 1; i < 5; i++) {
      const t = i / 5
      const p1 = sc(x + w * t, 0, z), p2 = sc(x + w * t, lift, z + d)
      g.push(`<line x1="${p1[0].toFixed(1)}" y1="${p1[1].toFixed(1)}" x2="${p2[0].toFixed(1)}" y2="${p2[1].toFixed(1)}"/>`)
    }
    for (let i = 1; i < 4; i++) {
      const t = i / 4
      const p1 = sc(x, lift * t, z + d * t), p2 = sc(x + w, lift * t, z + d * t)
      g.push(`<line x1="${p1[0].toFixed(1)}" y1="${p1[1].toFixed(1)}" x2="${p2[0].toFixed(1)}" y2="${p2[1].toFixed(1)}"/>`)
    }
    raw(`<g stroke="rgba(150,220,255,.62)" stroke-width=".9">${g.join('')}</g>`)
    push([[x + 4, 0, z + 3], [x + 9, 0, z + 3], [x + 9, 0, z + d], [x + 4, 0, z + d]], '#0a2033', { s: 'none' })
  }
  // 三列两排。原来最右一列排到 x = 636，台沿才 640 —— 板子擦着边，
  // 看上去像从台子外面搭进来的。整体往里收 14，右侧留 42 的余量。
  for (let r = 0; r < 2; r++) {
    for (let c = 0; c < 3; c++) {
      const px = 286 + c * 108, pz = 54 + r * 92
      // 后排比前排再抬高一点，六块板才分得开，不至于连成一片斜玻璃
      const lift = 30 + r * 6
      add(px + pz + 100 + r * 12, () => pvPanel(px, pz, 96, 62, lift))
    }
  }
  add(292, () => raw(`<polygon points="${pp([[272, 0, 40], [614, 0, 40], [614, 0, 220], [272, 0, 220]].map(p => sc(p[0], p[1], p[2])))}" fill="none" stroke="rgba(110,224,184,.22)" stroke-width="1" stroke-dasharray="6 6"/>`))

  // ---------- 储能集装箱 ----------
  // 三处改动：
  // 1) 间距 106 -> 112。原来箱宽 98 只隔 8，等距投影下三个箱子糊成一坨。
  // 2) 顶面原来留了一圈 PAL.store.top 的亮绿（散热格栅只盖住中间 82×62），
  //    看上去像三个敞着口的箱子。现在先压一层暗顶盖把亮圈吃掉，再压鳍片。
  // 3) 原来的 SOC 是贴在右侧面上的 47×55 亮绿大板，近景里像一扇发光窗。
  //    改成靠前一条细的分段电量柱。
  const STORE_ROOF = { top: '#0d4136', front: '#093028', side: '#072722' }
  for (let i = 0; i < 3; i++) {
    const sx = 306 + i * 106, sz = 316
    const w = 90, d = 72, h = 108
    add(sx + sz + 96, () => {
      shadow(sx + w / 2, sz + d / 2, 58, .42)
      cube(sx, 0, sz, w, d, h, PAL.store, { s: 'rgba(96,220,180,.36)' })
      // 暗顶盖：盖满整个顶面，把亮绿那一圈吃干净
      cube(sx + 1.5, h, sz + 1.5, w - 3, d - 3, 4, STORE_ROOF, { s: 'rgba(96,220,180,.18)' })
      // 顶面散热鳍片：四条沿 x 方向的长条，微微凸出顶盖
      for (let f = 0; f < 4; f++) {
        const fz = sz + 13 + f * 15
        push([[sx + 9, h + 4, fz], [sx + w - 9, h + 4, fz], [sx + w - 9, h + 4, fz + 8], [sx + 9, h + 4, fz + 8]],
          '#0a332c', { s: 'rgba(96,220,180,.12)' })
      }
      const fx = sx + w + .4 // 右侧立面（受光面）的贴面坐标
      // 分段电量柱：7 格，亮 5 格
      for (let s = 0; s < 7; s++) {
        const gy = 16 + s * 11.5
        const on = s < 5
        push([[fx, gy, sz + d * .58], [fx, gy, sz + d * .74], [fx, gy + 8, sz + d * .74], [fx, gy + 8, sz + d * .58]],
          on ? '#63e8bb' : 'rgba(88,186,158,.16)',
          { s: 'none', op: on ? .9 : 1, extra: on ? 'filter="url(#pkGlowSm)"' : '' })
      }
      // 柜门缝 + 门把手：让它读成集装箱，而不是一个绿盒子
      for (const t of [.3, .62]) {
        const zz = sz + d * t
        const p1 = sc(fx, 5, zz), p2 = sc(fx, h - 5, zz)
        raw(`<line x1="${p1[0].toFixed(1)}" y1="${p1[1].toFixed(1)}" x2="${p2[0].toFixed(1)}" y2="${p2[1].toFixed(1)}" stroke="rgba(0,0,0,.3)" stroke-width="1.3"/>`)
      }
      const hd = sc(fx, 62, sz + d * .44)
      raw(`<rect x="${(hd[0] - 1).toFixed(1)}" y="${(hd[1] - 5).toFixed(1)}" width="2.4" height="11" rx="1.2" fill="rgba(140,240,205,.55)"/>`)
      // 状态灯：贴在左侧暗立面上，不是悬在箱体内部
      const led = sc(sx + 20, h - 22, sz + d + .4)
      raw(`<circle cx="${led[0].toFixed(1)}" cy="${led[1].toFixed(1)}" r="2.4" fill="#8affd8" class="pk-led" filter="url(#pkGlowSm)"/>`)
    })
  }

  // ---------- 主楼 ----------
  add(120 + 320 + 40, () => {
    const x = 112, z = 322, w = 188, d = 172, h = 296
    const PL = 14 // 台基高度
    shadow(x + w / 2, z + d / 2, 112, .44)
    // 台基：原来楼身直接从 y = 0 起、窗格一路画到底，
    // 底下没有任何"落地"的东西，近景看像被台面切掉了半层。
    cube(x - 6, 0, z - 6, w + 12, d + 12, PL, { top: '#123a4d', front: '#0a2433', side: '#061827' })
    cube(x, PL, z, w, d, h - PL, PAL.build)
    // 屋顶盖板：压住窗格贴图，避免窗格"长"到顶面
    push([[x, h + .5, z], [x + w, h + .5, z], [x + w, h + .5, z + d], [x, h + .5, z + d]], '#0c2b3c', { s: 'rgba(96,194,238,.2)' })
    cube(x + 30, h + .5, z + 40, 80, 68, 36, { top: '#3b8aa8', front: '#1d5570', side: '#0f3346' })
    // 两个立面分别贴窗格：等距下两个面的水平方向不同，得用两个 pattern
    const rf = [[x + w, PL, z], [x + w, PL, z + d], [x + w, h, z + d], [x + w, h, z]].map(p => sc(p[0], p[1], p[2]))
    raw(`<polygon points="${pp(rf)}" fill="url(#pkWinRight)"/>`)
    const lf = [[x, PL, z + d], [x + w, PL, z + d], [x + w, h, z + d], [x, h, z + d]].map(p => sc(p[0], p[1], p[2]))
    raw(`<polygon points="${pp(lf)}" fill="url(#pkWinLeft)"/>`)
    // 腰线灯带
    const b1 = sc(x, h * .68, z + d), b2 = sc(x + w, h * .68, z + d)
    raw(`<line x1="${b1[0].toFixed(1)}" y1="${b1[1].toFixed(1)}" x2="${b2[0].toFixed(1)}" y2="${b2[1].toFixed(1)}" stroke="rgba(127,224,255,.5)" stroke-width="1.5" filter="url(#pkGlowSm)"/>`)
  })

  // ---------- 充电车位：地面划线 + 三台充电桩 + 一道门架 ----------
  // 这里试过两个版本都不行：
  //   a) 每个车位各顶一片 y = 68 的薄板 -> 近景是三张"亚克力小桌"；
  //   b) 改成一条连续车棚 -> 200×96 的顶在等距投影下就是一大片亮面，
  //      把后面三个储能箱整个盖住，左下角反而更糊。
  // 结论：这个位置的遮挡关系里不能再出现"面"。所以做成敞开车位，
  // 只用地面划线 + 三台桩 + 一道细门架来提示充电站。
  add(1100, () => {
    const x0 = 430, z0 = 424, BW = 62, BD = 92
    const POST = { top: '#2d7d9c', front: '#17495f', side: '#0c2e3e' }
    for (let i = 0; i < 3; i++) {
      const px = x0 + i * BW
      const park = [[px, 0, z0], [px + BW - 6, 0, z0], [px + BW - 6, 0, z0 + BD], [px, 0, z0 + BD]].map(p => sc(p[0], p[1], p[2]))
      raw(`<polygon points="${pp(park)}" fill="none" stroke="rgba(96,194,238,.24)" stroke-width="1.1" stroke-dasharray="6 5"/>`)
    }
    // 三台充电桩：底座 + 桩体 + 桩面小屏
    for (let i = 0; i < 3; i++) {
      const px = x0 + i * BW + 9, pz = z0 + 12
      cube(px, 0, pz, 17, 15, 7, POST, { s: 'rgba(96,194,238,.26)' })
      cube(px + 2, 7, pz + 2, 13, 11, 43, POST, { s: 'rgba(96,194,238,.44)' })
      push([[px + 15, 27, pz + 4], [px + 15, 27, pz + 11], [px + 15, 43, pz + 11], [px + 15, 43, pz + 4]],
        'rgba(140,230,255,.95)', { s: 'none', extra: 'filter="url(#pkGlowSm)"' })
    }
    // 两台车停在车位上。低矮的体量既点明"这是充电车位"，
    // 又不会像顶棚那样在等距投影里把后面的储能箱挡住。
    // 试过用门架横梁来提示，但沿 x 的梁在等距下就是一条斜杠，像栏杆。
    for (const [col, tone] of [[0, '#2f7391'], [2, '#38687e']]) {
      const cx = x0 + col * BW + BW / 2, cz = z0 + 50
      cube(cx - 12, 5, cz - 23, 24, 46, 11, { top: tone, front: '#17435a', side: '#0e2f40' }, { s: 'rgba(96,194,238,.26)' })
      cube(cx - 10, 16, cz - 12, 20, 25, 10, { top: '#245d76', front: '#1b3f52', side: '#122c3a' }, { s: 'rgba(96,194,238,.22)' })
      // 车窗：朝观众的两个面各贴一条暗玻璃
      push([[cx + 10, 19, cz - 9], [cx + 10, 19, cz + 10], [cx + 10, 25, cz + 10], [cx + 10, 25, cz - 9]], '#0a2433', { s: 'none' })
      push([[cx - 8, 19, cz + 13], [cx + 8, 19, cz + 13], [cx + 8, 25, cz + 13], [cx - 8, 25, cz + 13]], '#0a2433', { s: 'none' })
    }
  })

  // ---------- 并网点 ----------
  // 箱体原来是 596..642，台沿只到 640 —— 右边探出去 2 个单位，
  // 虽然只有一两像素，但在台沿亮线旁边很扎眼。整体左移 8。
  add(588 + 250 + 10, () => {
    shadow(612, 250, 44, .38)
    cube(588, 0, 250, 46, 62, 116, PAL.pcc, { s: 'rgba(127,224,255,.45)' })
    cube(594, 116, 256, 34, 50, 18, { top: '#40a1c3', front: '#27748f', side: '#185064' })
    const a = sc(572, 1, 310), b = sc(628, 1, 310)
    raw(`<line x1="${a[0].toFixed(1)}" y1="${a[1].toFixed(1)}" x2="${b[0].toFixed(1)}" y2="${b[1].toFixed(1)}" stroke="rgba(127,224,255,.38)" stroke-width="2.2"/>`)
    const led = sc(632, 96, 280)
    raw(`<circle cx="${led[0].toFixed(1)}" cy="${led[1].toFixed(1)}" r="2.8" fill="#9fe8ff" class="pk-led" filter="url(#pkGlowSm)"/>`)
  })

  // ---------- 母线：储能 -> 主楼 -> 并网点 ----------
  add(9998, () => {
    const toPath = pts => pts.map((q, i) => (i ? 'L' : 'M') + q[0].toFixed(1) + ' ' + q[1].toFixed(1)).join(' ')
    const d1 = toPath([[312, 1, 396], [292, 1, 396], [292, 1, 452], [300, 1, 452]].map(q => sc(q[0], q[1], q[2])))
    const d2 = toPath([[596, 1, 340], [560, 1, 340], [560, 1, 281], [596, 1, 281]].map(q => sc(q[0], q[1], q[2])))
    raw(`<path d="${d1}" fill="none" stroke="rgba(53,200,245,.28)" stroke-width="8" stroke-linecap="round" filter="url(#pkBlurBig)"/>`)
    raw(`<path d="${d1}" fill="none" stroke="#6fe4ff" stroke-width="1.8" stroke-linecap="round" class="pk-flow" stroke-dasharray="9 17"/>`)
    raw(`<path d="${d2}" fill="none" stroke="#6fe4ff" stroke-width="1.6" stroke-linecap="round" class="pk-flow" stroke-dasharray="9 17"/>`)
  })

  // ---------- 风机 ----------
  // 这一段原来有三处硬伤：
  // 1) 塔身是两根粗细不同的方柱叠起来的（32 -> 24），中间那圈顶面
  //    用的又是最亮的 PAL.tower.top，等距投影后就是一块很扎眼的亮平台，
  //    塔身因此看起来断成两截、还"悬"着。
  // 2) 叶片写成"根部一个点、梢部一条线"的三角形，根点还偏了 10px，
  //    三片叶子各留一道缝，谁都不连轮毂；轮廓也不是三向对称的，
  //    而动画用 fill-box 绕包围盒中心转，所以转起来还会晃。
  // 3) 机舱是一个压在塔顶的立方体，顶面吃满光，像"杆子上摞了个箱子"。
  // 机舱配色：顶面一定要压得比塔身暗。原来用 #2f82a2 当顶面，
  // 等距投影下就是一块比塔身还亮的大菱形，视觉上直接和塔身脱开。
  const NACELLE = { top: '#22607a', front: '#164a62', side: '#0d3345' }
  const TOWER_BASE = { top: '#2f7f9e', front: '#17495f', side: '#0c2e3e' }

  // 四棱台：只画朝观众的那两个侧面。这里刻意不画顶面 ——
  // 顶面一旦画出来就是一条横贯塔身的亮带，塔身的"连续"全靠不画它。
  function taper(cx, cz, wb, db, wt, dt, y0, y1, pal, o = {}) {
    push([[cx - wb / 2, y0, cz + db / 2], [cx + wb / 2, y0, cz + db / 2],
      [cx + wt / 2, y1, cz + dt / 2], [cx - wt / 2, y1, cz + dt / 2]], pal.side, o)
    push([[cx + wb / 2, y0, cz - db / 2], [cx + wb / 2, y0, cz + db / 2],
      [cx + wt / 2, y1, cz + dt / 2], [cx + wt / 2, y1, cz - dt / 2]], pal.front, o)
  }

  function turbine(bx, bz, towerH, bladeR, cls) {
    shadow(bx, bz, 44, .3)
    // 塔基：矮方台，给塔身一个落地的东西
    cube(bx - 22, 0, bz - 22, 44, 44, 16, TOWER_BASE, { s: 'rgba(96,194,238,.26)' })
    // 塔身：整根锥台，从塔基顶面一路收到机舱底，中间没有任何横截面
    taper(bx, bz, 27, 27, 15, 15, 16, towerH, PAL.tower, { s: 'rgba(96,194,238,.24)' })
    // 机舱：沿 z 横放的短舱，投影中心压在塔轴上（z 居中于 bz），
    // 轮毂放在它朝观众那一端的中心 —— 这样转子是"长在机舱前面"，
    // 而不是"贴在塔顶旁边"。原先没居中，机舱整整向右偏了 17px。
    cube(bx - 13, towerH, bz - 19, 26, 38, 19, NACELLE, { s: 'rgba(96,194,238,.2)' })
    // 轮毂锚点 = 机舱朝观众那一端的中心，不是塔顶中心
    const [tx, ty] = sc(bx, towerH + 9.5, bz + 19)
    // 叶片：7 点轮廓。根部贴住轮毂、约 29% 处最宽、梢部收成尖，
    // 整体对原点中心对称，绕中心旋转才不会晃。
    const R = bladeR, bw = R * .085, r0 = R * .07, rw = R * .29
    const p = (x, y) => `${x.toFixed(1)} ${y.toFixed(1)}`
    const d = `M ${p(-bw * .36, -r0)} L ${p(-bw, -rw)} L ${p(-bw * .56, -R * .7)} L ${p(0, -R)}`
      + ` L ${p(bw * .56, -R * .7)} L ${p(bw, -rw)} L ${p(bw * .36, -r0)} Z`
    const blade = `<path d="${d}" fill="url(#pkBladeGrad)" stroke="rgba(170,228,255,.62)" stroke-width=".9" stroke-linejoin="round"/>`
    const blades = [0, 120, 240].map(deg => `<g transform="rotate(${deg})">${blade}</g>`).join('')
    raw(`<g transform="translate(${tx.toFixed(1)},${ty.toFixed(1)})">
      <g class="${cls}"><g transform="scale(1,.93)">${blades}</g></g>
      <ellipse rx="7.6" ry="7.4" fill="#0d2f42" stroke="rgba(190,240,255,.85)" stroke-width="1.5"/>
      <ellipse rx="4.6" ry="4.4" fill="#2c7d9d"/>
      <circle r="2.1" fill="#b8f0ff" filter="url(#pkGlowSm)"/>
    </g>`)
  }
  add(100 + 66, () => turbine(100, 66, 318, 116, 'pk-blades'))
  // 矮风机原来在 (34, 206)，正好站在主楼后面：塔基被主楼和屋顶机房
  // 挡了个干净，只剩上半截浮在楼顶上 —— 这就是"塔身悬空"最直观的那一处。
  // 挪到台子后排的右侧，跟光伏阵列同一条"新能源"带，左右各一台也稳。
  add(486 + 34, () => turbine(486, 34, 202, 74, 'pk-blades-b'))

  // ---------- 源→荷 能量弧：讲清"电从哪来、到哪去" ----------
  add(9997, () => {
    const arc = (a, b, bow, w) => {
      const [ax, ay] = sc(a[0], a[1], a[2]), [bx, by] = sc(b[0], b[1], b[2])
      const cx = (ax + bx) / 2, cy = (ay + by) / 2 - bow
      const d = `M ${ax.toFixed(1)} ${ay.toFixed(1)} Q ${cx.toFixed(1)} ${cy.toFixed(1)} ${bx.toFixed(1)} ${by.toFixed(1)}`
      raw(`<path d="${d}" fill="none" stroke="rgba(120,228,255,.34)" stroke-width="${w + 6}" stroke-linecap="round" filter="url(#pkGlowSm)"/>`)
      raw(`<path d="${d}" fill="none" stroke="rgba(170,240,255,.9)" stroke-width="${w + .4}" stroke-linecap="round" class="pk-flow" stroke-dasharray="3 14"/>`)
    }
    arc([452, 34, 132], [210, 300, 400], 74, 1.7)
    arc([100, 336, 66], [210, 300, 400], 56, 1.5)
  })

  // ---------- 顶部雾化：远景融进背景，做出纵深 ----------
  add(9990, () => raw(`<rect x="-456" y="-392" width="1020" height="286" fill="url(#pkFogTop)" pointer-events="none"/>`))

  // ---------- 数据徽标：紧贴实体顶部，只垂一条短线 ----------
  function tag(ax3, label, value, color) {
    const [ax, ay] = sc(ax3[0], ax3[1], ax3[2])
    // 宽度 112 → 118：标签加了「园区 · 」前缀后中文字数变多，
    // 112 时右侧只剩几个像素，字号一换字体就会顶到描边上。
    const w = 118, h = 37, gap = 17
    const x0 = ax - w / 2, y0 = ay - gap - h
    raw(`<g class="pk-tag">
      <line x1="${ax.toFixed(1)}" y1="${(ay - 2).toFixed(1)}" x2="${ax.toFixed(1)}" y2="${(y0 + h).toFixed(1)}" class="pk-tag-line"/>
      <circle cx="${ax.toFixed(1)}" cy="${ay.toFixed(1)}" r="2.4" class="pk-tag-dot"/>
      <rect x="${x0.toFixed(1)}" y="${y0.toFixed(1)}" width="${w}" height="${h}" rx="7" fill="rgba(5,19,32,.92)" stroke="${color}" stroke-opacity=".42"/>
      <text x="${(x0 + 10).toFixed(1)}" y="${(y0 + 15).toFixed(1)}" fill="#7ba2c3" font-size="10.5" letter-spacing=".07em" font-family="Microsoft YaHei">${label}</text>
      <text x="${(x0 + 10).toFixed(1)}" y="${(y0 + 29).toFixed(1)}" fill="${color}" font-size="13" font-weight="600" font-family="Consolas, monospace">${value}</text>
    </g>`)
  }
  // 徽标文案必须和左上 KPI 拉开层级。
  // 原来只写「中央空调 2.81 MW」「分布式光伏 1.24 MW」，而 KPI 写「聚合容量 12.48 MW」，
  // 同一个页面出现两套对不上的口径，看着就像数据是随手编的。
  // 加「园区」前缀，明确这是本地块读数、KPI 是全平台口径。
  add(9999, () => tag([206, 300, 400], '园区 · 中央空调', '2.81 MW', '#ffb877'))
  add(9999, () => tag([418, 118, 356], '储能 · SOC', '63% 放电', '#45d3a0'))
  // 锚点从 [556,44,104] 挪到阵列前侧。矮风机移到后排右侧以后，
  // 原来那个锚点上的标签框会正好压在它的塔身上。
  add(9999, () => tag([420, 62, 150], '园区 · 光伏阵列', '1.24 MW', '#6fe0b8'))

  items.sort((a, b) => a.d - b.d)
  for (const it of items) it.fn()

  const defs = `<defs>
    <linearGradient id="pkPvGrad" x1="0" y1="0" x2=".7" y2="1">
      <stop offset="0%" stop-color="#3f93cc"/><stop offset="45%" stop-color="#256291"/><stop offset="100%" stop-color="#153f66"/>
    </linearGradient>
    <linearGradient id="pkBladeGrad" x1="0" y1="0" x2="1" y2="1">
      <stop offset="0%" stop-color="#e6f4ff"/><stop offset="58%" stop-color="#addcf4"/><stop offset="100%" stop-color="#84bdd8"/>
    </linearGradient>
    <linearGradient id="pkCanopyGrad" x1="0" y1="0" x2=".6" y2="1">
      <stop offset="0%" stop-color="#5fb4dd"/><stop offset="100%" stop-color="#2b7ba3"/>
    </linearGradient>
    <linearGradient id="pkFogTop" x1="0" y1="0" x2="0" y2="1">
      <stop offset="0%" stop-color="#050e1a" stop-opacity=".78"/>
      <stop offset="50%" stop-color="#050e1a" stop-opacity=".3"/>
      <stop offset="100%" stop-color="#050e1a" stop-opacity="0"/>
    </linearGradient>
    <filter id="pkGlowSm" x="-90%" y="-90%" width="280%" height="280%">
      <feGaussianBlur stdDeviation="2.2" result="b"/><feMerge><feMergeNode in="b"/><feMergeNode in="SourceGraphic"/></feMerge>
    </filter>
    <filter id="pkBlurBig" x="-90%" y="-90%" width="280%" height="280%"><feGaussianBlur stdDeviation="7"/></filter>
    <pattern id="pkWinRight" width="25" height="23" patternUnits="userSpaceOnUse" patternTransform="matrix(-0.866,0.5,0,1,0,0)">
      <rect width="25" height="23" fill="#16405a"/>
      <rect x="3.6" y="4" width="17.4" height="11" fill="rgba(170,232,255,.82)"/>
      <rect x="3.6" y="17.4" width="17.4" height="2.4" fill="rgba(170,232,255,.22)"/>
    </pattern>
    <pattern id="pkWinLeft" width="25" height="23" patternUnits="userSpaceOnUse" patternTransform="matrix(0.866,0.5,0,1,0,0)">
      <rect width="25" height="23" fill="#0b2431"/>
      <rect x="3.6" y="4" width="17.4" height="11" fill="rgba(128,200,238,.42)"/>
      <rect x="3.6" y="17.4" width="17.4" height="2.4" fill="rgba(128,200,238,.12)"/>
    </pattern>
  </defs>`

  const body = out.map(o => o.raw || `<polygon points="${o.p}" fill="${o.f}" stroke="${o.s}" stroke-width="${o.w}" opacity="${o.op}" ${o.extra}/>`).join('')
  return defs + body
}

const sceneMarkup = buildScene()

// 鼠标视差：整个场景跟着轻微转动，立体感主要来自这一下
const stageRef = ref(null)
function onMove(e) {
  if (!stageRef.value) return
  const nx = e.clientX / window.innerWidth - 0.5
  const ny = e.clientY / window.innerHeight - 0.5
  stageRef.value.style.transform = `rotateX(${(2 - ny * 4).toFixed(2)}deg) rotateY(${(-4 + nx * 6).toFixed(2)}deg)`
}
onMounted(() => window.addEventListener('mousemove', onMove))
onUnmounted(() => window.removeEventListener('mousemove', onMove))

getCode()
getCookie()
</script>

<style lang="scss" scoped>
.login {
  position: relative;
  display: flex;
  height: 100vh;
  overflow: hidden;
  background: #04080f;
  color: #e6f4ff;
}

/* ---------------- 背景 ---------------- */
.bg {
  position: absolute;
  inset: 0;
  background:
    radial-gradient(1200px 720px at 28% 36%, rgba(24, 100, 156, 0.32), transparent 64%),
    radial-gradient(900px 560px at 82% 86%, rgba(20, 132, 108, 0.15), transparent 62%),
    radial-gradient(700px 420px at 52% -8%, rgba(53, 200, 245, 0.12), transparent 72%),
    linear-gradient(168deg, #040a12 0%, #071626 48%, #040d18 100%);
  &::after {
    content: "";
    position: absolute;
    inset: 0;
    background-image:
      radial-gradient(1.5px 1.5px at 10% 20%, rgba(160, 225, 255, 0.55), transparent),
      radial-gradient(1.2px 1.2px at 30% 66%, rgba(160, 225, 255, 0.3), transparent),
      radial-gradient(1.7px 1.7px at 56% 10%, rgba(160, 225, 255, 0.48), transparent),
      radial-gradient(1.2px 1.2px at 74% 38%, rgba(160, 225, 255, 0.26), transparent),
      radial-gradient(1.5px 1.5px at 90% 70%, rgba(160, 225, 255, 0.42), transparent),
      radial-gradient(1.1px 1.1px at 44% 92%, rgba(160, 225, 255, 0.24), transparent),
      radial-gradient(1.3px 1.3px at 5% 76%, rgba(160, 225, 255, 0.22), transparent);
    opacity: 0.6;
  }
}

/* ---------------- 左侧场景 ---------------- */
.scene-wrap {
  position: relative;
  flex: 1 1 auto;
  min-width: 0;
}

.headline {
  position: absolute;
  left: 56px;
  top: 42px;
  z-index: 4;
  pointer-events: none;
  // 风机叶片会从标题右半边扫过去。文字是浅色渐变、叶片也是浅色，
  // 直接叠上去会互相吃掉。垫一层暗雾把背后压下去，字就立住了。
  // 1440 宽时场景容器变窄、SVG 等比缩小后整体左移，叶片正好压到
  // "负荷聚合调控平台"的"台"字上 —— 所以暗雾要往右下再铺开、
  // 中心再压深一档，不能在窄屏下就露馅。
  &::before {
    content: "";
    position: absolute;
    inset: -28px -64px -24px -32px;
    background: radial-gradient(74% 74% at 30% 48%, rgba(4, 12, 22, 0.8), rgba(4, 12, 22, 0.34) 62%, transparent 86%);
    filter: blur(18px);
    z-index: -1;
  }
  h1 {
    margin: 15px 0 0;
    font-size: 41px;
    line-height: 1.16;
    font-weight: 650;
    background: linear-gradient(115deg, #ffffff 0%, #d6ecff 40%, #63cdf5 100%);
    -webkit-background-clip: text;
    background-clip: text;
    color: transparent;
    // 渐变字是透明的，drop-shadow 作用在字形轮廓上，等于给每个字描了一圈暗边。
    // 两层：近的一层压细节，远的一层把叶片整体推远。
    filter: drop-shadow(0 2px 7px rgba(2, 8, 16, 0.9)) drop-shadow(0 0 20px rgba(2, 8, 16, 0.8));
  }
  p {
    margin: 15px 0 0;
    max-width: 392px;
    color: #86a9c6;
    font-size: 12.8px;
    line-height: 1.95;
  }
}
.eyebrow {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  color: #58c8ee;
  font-size: 11.5px;
  letter-spacing: 0.2em;
  i {
    width: 26px;
    height: 1px;
    background: linear-gradient(90deg, transparent, #58c8ee);
  }
}

.stage {
  position: absolute;
  inset: 0;
  perspective: 1600px;
  perspective-origin: 46% 44%;
}
.stage-inner {
  position: absolute;
  inset: 0;
  transform-style: preserve-3d;
  transform: rotateX(3deg) rotateY(-4deg);
  transition: transform 1s cubic-bezier(0.22, 0.8, 0.3, 1);
  will-change: transform;
}
.scene {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
}
.halo {
  position: absolute;
  left: 47%;
  top: 56%;
  width: 64%;
  height: 40%;
  transform: translate(-50%, -50%);
  background: radial-gradient(closest-side, rgba(44, 170, 220, 0.24), rgba(44, 170, 220, 0.05) 56%, transparent 78%);
  filter: blur(32px);
  pointer-events: none;
}

.kpis {
  position: absolute;
  left: 56px;
  bottom: 50px;
  z-index: 4;
  display: flex;
  gap: 11px;
}
.kpi {
  /* 定宽，不用 min-width。
     四个读数长短差很多（12.48 / 3.62 / 4.7 / 128），min-width 会被内容撑开，
     四个方块宽度参差，底边也高低不齐。 */
  flex: 0 0 134px;
  box-sizing: border-box;
  padding: 10px 15px 11px;
  border-radius: 10px;
  background: linear-gradient(160deg, rgba(15, 42, 64, 0.82), rgba(8, 22, 36, 0.72));
  border: 1px solid rgba(88, 200, 238, 0.17);
  box-shadow: 0 10px 26px rgba(0, 0, 0, 0.38), inset 0 1px 0 rgba(255, 255, 255, 0.05);
  backdrop-filter: blur(7px);
  em {
    display: block;
    font-style: normal;
    color: #7ba2c3;
    font-size: 10.5px;
    letter-spacing: 0.1em;
  }
  strong {
    display: block;
    margin-top: 6px;
    font: 600 20px Consolas, monospace;
    color: #d8f2ff;
    small {
      font-size: 10.5px;
      color: #7ba2c3;
      margin-left: 3px;
      font-family: inherit;
    }
  }
  &.is-green strong { color: #6fe8bb; }
  &.is-orange strong { color: #ffb877; }
}

/* ---------------- 右侧登录卡 ---------------- */
.login-side {
  /* 496 → 512：卡片加宽后如果栏宽不动，卡片左右就只剩 23px 的呼吸，
     贴边贴得太死。加宽缓存区，让卡片与栏边缘都留够余量。 */
  flex: 0 0 512px;
  display: flex;
  align-items: center;
  justify-content: center;
  padding-right: 56px;
  perspective: 1500px;
  position: relative;
  z-index: 6;
}
.login-panel {
  position: relative;
  width: 410px;
  padding: 34px 32px 24px;
  border-radius: 20px;
  background:
    radial-gradient(120% 80% at 12% 0%, rgba(64, 160, 210, 0.13), transparent 55%),
    linear-gradient(165deg, rgba(15, 40, 62, 0.94) 0%, rgba(7, 20, 34, 0.97) 100%);
  border: 1px solid rgba(88, 200, 238, 0.2);
  transform-style: preserve-3d;
  transform: rotateY(-6deg) rotateX(1.2deg);
  transition: transform 0.85s cubic-bezier(0.22, 0.8, 0.3, 1), box-shadow 0.85s ease;
  box-shadow:
    inset 0 1px 0 rgba(255, 255, 255, 0.08),
    inset 0 -1px 0 rgba(0, 0, 0, 0.55),
    0 40px 80px -20px rgba(0, 0, 0, 0.9),
    0 0 90px -28px rgba(53, 200, 245, 0.45);

  // 卡片"厚度"：往 Z 轴后退一层实体，鼠标靠近时卡片转正
  // inset 的 bottom 从 -10 收到 -8：rotateY(-6deg) 让右边缘更靠近观察者，
  // 背后的暗板只从右侧和下沿露出来，原来下沿露 10px，看着像垫了块砖。
  &::before {
    content: "";
    position: absolute;
    inset: 7px -3px -8px 7px;
    border-radius: inherit;
    background: #020910;
    transform: translateZ(-24px);
    filter: blur(1.5px);
    z-index: -1;
  }
  &::after {
    content: "";
    position: absolute;
    left: 30px;
    right: 30px;
    top: -1px;
    height: 1px;
    background: linear-gradient(90deg, transparent, rgba(150, 230, 255, 0.8), transparent);
  }
}
.login-side:hover .login-panel {
  transform: rotateY(0deg) rotateX(0deg);
  box-shadow:
    inset 0 1px 0 rgba(255, 255, 255, 0.1),
    0 46px 90px -20px rgba(0, 0, 0, 0.92),
    0 0 120px -22px rgba(53, 200, 245, 0.55);
}

.brand {
  display: flex;
  align-items: center;
  gap: 13px;
}
.brand-mark {
  position: relative;
  width: 50px;
  height: 50px;
  flex: 0 0 50px;
  border-radius: 14px;
  background: linear-gradient(150deg, #12405e, #091f31);
  border: 1px solid rgba(88, 200, 238, 0.36);
  box-shadow: 0 0 26px -7px rgba(53, 200, 245, 0.6), inset 0 1px 0 rgba(255, 255, 255, 0.12);
  display: grid;
  place-items: center;
  svg { width: 28px; height: 28px; }
  &::after {
    content: "";
    position: absolute;
    inset: 0;
    border-radius: inherit;
    background: radial-gradient(circle at 32% 22%, rgba(255, 255, 255, 0.16), transparent 58%);
  }
}
.brand-text h1 {
  margin: 0;
  font-size: 21px;
  letter-spacing: 0.11em;
  font-weight: 650;
  color: #f0f9ff;
}
.brand-text p {
  /* 5px 贴着标题，两行像挤在一起；7px 让主副标题分层，但还属于同一块 */
  margin: 7px 0 0;
  font-size: 11px;
  letter-spacing: 0.06em;
  color: #86aacb;
}
.divider {
  height: 1px;
  margin: 21px 0 19px;
  background: linear-gradient(90deg, rgba(88, 200, 238, 0.3), rgba(88, 200, 238, 0.03));
}

/* ---------------- 表单（覆盖 Element Plus 默认深色不适配的部分） ---------------- */
.login-form {
  :deep(.el-form-item) {
    /* 14px 时两个输入框几乎黏在一起，看不出是两个独立字段 */
    margin-bottom: 16px;
  }
  :deep(.el-input__wrapper) {
    height: 47px;
    padding: 0 14px;
    border-radius: 10px;
    background: rgba(3, 13, 23, 0.8);
    box-shadow: 0 0 0 1px rgba(88, 200, 238, 0.15) inset;
    transition: box-shadow 0.3s, background 0.3s;
  }
  // 图标靠 prefix 自己占位，别用 wrapper 的 padding-left 硬推——
  // 那样 prefix 会跟着右移，图标直接被挤出可视区。
  :deep(.el-input__prefix) {
    margin-right: 9px;
    margin-left: 0;
  }
  :deep(.el-input__wrapper.is-focus) {
    background: rgba(4, 17, 30, 0.92);
    box-shadow:
      0 0 0 1px rgba(88, 200, 238, 0.62) inset,
      0 0 0 3px rgba(53, 200, 245, 0.1),
      0 0 22px -6px rgba(53, 200, 245, 0.55);
  }
  :deep(.el-input__inner) {
    color: #e6f4ff;
    font-size: 13.5px;
    letter-spacing: 0.04em;
    &::placeholder {
      /* 原来 .6 的透明度在 #030d17 上几乎看不见，截图里"账号/密码"是隐形的。
         提到 .72 并换更亮的蓝灰，既不抢真实输入值的亮度，又能读清。 */
      color: rgba(133, 168, 195, 0.72);
      letter-spacing: 0.06em;
    }
  }
  :deep(.el-form-item__error) {
    padding-top: 3px;
    font-size: 11px;
  }
}
.input-icon {
  width: 15px;
  height: 15px;
  color: #587f9f;
  margin-left: 0;
}
.login-form :deep(.el-input__wrapper.is-focus) ~ .input-icon,
.login-form :deep(.el-form-item:focus-within) .input-icon {
  color: #7fe0ff;
}

.captcha-row {
  display: flex;
  gap: 10px;
  width: 100%;
  :deep(.el-input) { flex: 1; min-width: 0; }
}
.login-code {
  flex: 0 0 104px;
  height: 47px;
  border-radius: 10px;
  border: 1px solid rgba(88, 200, 238, 0.2);
  background: rgba(10, 33, 53, 0.9);
  overflow: hidden;
  img {
    width: 100%;
    height: 100%;
    object-fit: cover;
    cursor: pointer;
    display: block;
  }
}

.login-extra {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: -1px 0 17px;
  :deep(.el-checkbox__label) {
    color: #8fb0c9;
    font-size: 12.5px;
  }
  :deep(.el-checkbox__input.is-checked .el-checkbox__inner) {
    background-color: #35c8f5;
    border-color: #35c8f5;
  }
  :deep(.el-checkbox__inner) {
    background: rgba(3, 13, 23, 0.8);
    border-color: rgba(120, 178, 214, 0.55);
  }
}
/* 环境标识：给一个常在线的绿点，比一行纯文字更明确地说明"这是演示环境" */
.env-tag {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 9px;
  border: 1px solid rgba(88, 200, 238, 0.22);
  border-radius: 999px;
  background: rgba(53, 200, 245, 0.07);
  color: #7fa8c4;
  font-size: 10.5px;
  letter-spacing: 0.05em;
  white-space: nowrap;
  i {
    width: 5px;
    height: 5px;
    border-radius: 50%;
    background: #45d3a0;
    box-shadow: 0 0 7px rgba(69, 211, 160, 0.9);
  }
}

.login-btn {
  position: relative;
  width: 100%;
  height: 49px;
  border: 0;
  border-radius: 11px;
  color: #042430;
  font-size: 14.5px;
  font-weight: 700;
  /* 0.24em 太散，四个字被拉成"进 入 系 统"，按钮看着像表单标签；
     0.16em 保留仪式感又不散架。 */
  letter-spacing: 0.16em;
  /* 渐变绿端原来到 #45d3a0，右半边深色字压在浅绿上对比度掉得厉害。
     收一点饱和度，往青里偏，整条渐变亮度更平，字始终压得住。 */
  background: linear-gradient(100deg, #4fd7f7 0%, #3ac6ee 46%, #4ec9a8 100%);
  box-shadow: 0 14px 30px -12px rgba(53, 200, 245, 0.7), inset 0 1px 0 rgba(255, 255, 255, 0.45);
  transition: transform 0.25s, box-shadow 0.3s, filter 0.3s;
  overflow: hidden;
  &:hover {
    transform: translateY(-2px);
    filter: brightness(1.07);
    box-shadow: 0 20px 42px -14px rgba(53, 200, 245, 0.95);
  }
  &:active { transform: translateY(0); }
  &::after {
    content: "";
    position: absolute;
    top: 0;
    left: -60%;
    width: 45%;
    height: 100%;
    background: linear-gradient(100deg, transparent, rgba(255, 255, 255, 0.5), transparent);
    transform: skewX(-18deg);
    animation: sweep 4.8s ease-in-out infinite;
  }
}
@keyframes sweep {
  0%, 62% { left: -60%; }
  88%, 100% { left: 118%; }
}

.panel-status {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  margin-top: 15px;
  color: #6d90ab;
  font-size: 11px;
  letter-spacing: 0.04em;
  .is-on {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    color: #8ed0b2;
    i {
      width: 5px;
      height: 5px;
      border-radius: 50%;
      background: #45d3a0;
      box-shadow: 0 0 8px rgba(69, 211, 160, 0.9);
      animation: pkPulse 2.6s ease-in-out infinite;
    }
  }
}
.panel-status-sep {
  width: 1px;
  height: 10px;
  background: rgba(88, 200, 238, 0.22);
}

.panel-foot {
  margin-top: 12px;
  padding-top: 13px;
  /* .1 的透明度在深蓝底上等于没画，这条线是断的；.16 才看得出是分隔 */
  border-top: 1px solid rgba(88, 200, 238, 0.16);
  text-align: center;
  color: #5f82a0;
  font-size: 10.5px;
  letter-spacing: 0.1em;
}

.el-login-footer {
  position: fixed;
  /* 只居中于左侧场景区：整屏居中的话，版权会正好压在场景与登录卡的分界上，
     看着偏左。right 与 .login-side 的 flex-basis 保持一致。 */
  left: 0;
  right: 512px;
  bottom: 13px;
  text-align: center;
  color: rgba(150, 185, 210, 0.5);
  font-size: 11px;
  letter-spacing: 0.1em;
  z-index: 5;
}

/* ---------------- 场景内动画 ---------------- */
@keyframes pkSpin { to { transform: rotate(360deg); } }
@keyframes pkFlow { to { stroke-dashoffset: -24; } }
@keyframes pkPulse { 0%, 100% { opacity: 0.3; } 50% { opacity: 1; } }
@keyframes pkFloaty { 0%, 100% { transform: translateY(0); } 50% { transform: translateY(-4px); } }

:deep(.pk-blades) {
  animation: pkSpin 12s linear infinite;
  transform-box: fill-box;
  transform-origin: center;
}
:deep(.pk-blades-b) {
  animation: pkSpin 16s linear infinite;
  transform-box: fill-box;
  transform-origin: center;
}
:deep(.pk-flow) { animation: pkFlow 1.5s linear infinite; }
:deep(.pk-led) { animation: pkPulse 2.6s ease-in-out infinite; }
:deep(.pk-tag) { animation: pkFloaty 5.5s ease-in-out infinite; }
:deep(.pk-tag-line) {
  stroke: rgba(88, 200, 238, 0.5);
  stroke-width: 1;
  stroke-dasharray: 3 4;
}
:deep(.pk-tag-dot) { fill: #7fe0ff; }

/* ---------------- 响应式 ---------------- */
@media (max-width: 1280px) {
  .headline {
    left: 38px;
    h1 { font-size: 33px; }
  }
  .kpis { left: 38px; }
  .login-side { flex-basis: 456px; padding-right: 34px; }
  .login-panel { width: 372px; }
  .el-login-footer { right: 456px; }
}
@media (max-height: 780px) {
  .headline h1 { font-size: 32px; }
  .headline p { display: none; }
  .kpi { padding: 8px 13px 9px; flex-basis: 120px; }
  .kpi strong { font-size: 18px; }
  .login-panel { padding: 26px 26px 20px; }
  .brand-mark { width: 44px; height: 44px; flex-basis: 44px; }
  .brand-mark svg { width: 24px; height: 24px; }
  .divider { margin: 16px 0 14px; }
  .login-form :deep(.el-form-item) { margin-bottom: 12px; }
  .login-form :deep(.el-input__wrapper) { height: 44px; }
  .login-btn { height: 45px; }
  .panel-status { margin-top: 12px; }
}
@media (max-width: 1040px) {
  .scene-wrap { display: none; }
  .login-side { flex: 1; padding: 0; }
  .login-panel { transform: none !important; }
  .bg::after { opacity: 0.4; }
  /* 场景隐藏后版权回到整屏居中 */
  .el-login-footer { right: 0; }
}
</style>
