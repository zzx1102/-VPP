<template>
  <div class="login">
    <div class="login-bg">
      <div class="grid"></div>
      <div class="glow glow-a"></div>
      <div class="glow glow-b"></div>
      <div class="orbit"></div>
    </div>

    <div class="login-panel">
      <div class="brand">
        <div class="logo-mark">GE</div>
        <div class="brand-text">
          <h1>{{ title }}</h1>
          <p>负荷类虚拟电厂仿真运营平台</p>
        </div>
      </div>

      <el-form ref="loginRef" :model="loginForm" :rules="loginRules" class="login-form">
        <el-form-item prop="username">
          <el-input v-model="loginForm.username" type="text" size="large" auto-complete="off" placeholder="账号">
            <template #prefix><svg-icon icon-class="user" class="el-input__icon input-icon" /></template>
          </el-input>
        </el-form-item>
        <el-form-item prop="password">
          <el-input v-model="loginForm.password" type="password" size="large" auto-complete="off" placeholder="密码" @keyup.enter="handleLogin">
            <template #prefix><svg-icon icon-class="password" class="el-input__icon input-icon" /></template>
          </el-input>
        </el-form-item>
        <el-form-item prop="code" v-if="captchaEnabled">
          <el-input v-model="loginForm.code" size="large" auto-complete="off" placeholder="验证码" style="width: 63%" @keyup.enter="handleLogin">
            <template #prefix><svg-icon icon-class="validCode" class="el-input__icon input-icon" /></template>
          </el-input>
          <div class="login-code">
            <img :src="codeUrl" @click="getCode" class="login-code-img" />
          </div>
        </el-form-item>
        <div class="login-extra">
          <el-checkbox v-model="loginForm.rememberMe">记住密码</el-checkbox>
        </div>
        <el-form-item style="width:100%; margin-bottom: 8px;">
          <el-button :loading="loading" size="large" type="primary" class="login-btn" @click.prevent="handleLogin">
            <span v-if="!loading">进入系统</span>
            <span v-else>登录中...</span>
          </el-button>
        </el-form-item>
      </el-form>

      <div class="hint">演示账号 admin / admin123</div>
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
  username: "admin",
  password: "admin123",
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
    rememberMe: rememberMe === undefined ? false : Boolean(rememberMe)
  }
}

getCode()
getCookie()
</script>

<style lang="scss" scoped>
.login {
  position: relative;
  display: flex;
  justify-content: center;
  align-items: center;
  height: 100%;
  overflow: hidden;
  background: #06101f;
}
.login-bg {
  position: absolute;
  inset: 0;
  background:
    radial-gradient(900px 480px at 18% 18%, rgba(58, 160, 216, 0.14), transparent 58%),
    radial-gradient(700px 420px at 86% 78%, rgba(60, 184, 137, 0.1), transparent 55%),
    linear-gradient(160deg, #04101f 0%, #0b1b33 45%, #071526 100%);
}
.grid {
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(rgba(58, 160, 216, 0.04) 1px, transparent 1px),
    linear-gradient(90deg, rgba(58, 160, 216, 0.04) 1px, transparent 1px);
  background-size: 48px 48px;
  mask-image: radial-gradient(circle at center, black 35%, transparent 78%);
  opacity: 0.7;
}
.glow {
  position: absolute;
  border-radius: 50%;
  filter: blur(48px);
  opacity: 0.28;
}
.glow-a { width: 240px; height: 240px; left: 14%; top: 22%; background: #3aa0d8; }
.glow-b { width: 260px; height: 260px; right: 12%; bottom: 16%; background: #3cb889; }
.orbit {
  position: absolute;
  width: 480px; height: 480px;
  left: 50%; top: 50%;
  transform: translate(-50%, -50%);
  border: 1px solid rgba(58, 160, 216, 0.1);
  border-radius: 50%;
  box-shadow: none;
}
@keyframes float {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-18px); }
}

.login-panel {
  position: relative;
  z-index: 2;
  width: 400px;
  padding: 30px 26px 22px;
  border-radius: 8px;
  background: #0a1f33;
  border: 1px solid rgba(58, 160, 216, 0.22);
  box-shadow: 0 16px 40px rgba(0, 0, 0, 0.4);
  backdrop-filter: none;
}
.brand {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 26px;
}
.logo-mark {
  width: 46px; height: 46px;
  border-radius: 8px;
  display: grid; place-items: center;
  font-weight: 700;
  letter-spacing: 0.04em;
  color: #e8f6ff;
  background: #0d2a40;
  border: 1px solid rgba(58, 160, 216, 0.45);
  box-shadow: none;
}
.brand-text h1 {
  margin: 0;
  font-size: 24px;
  color: #e8f6ff;
  letter-spacing: 0.08em;
  font-weight: 650;
}
.brand-text p {
  margin: 4px 0 0;
  color: #8fb7e6;
  font-size: 13px;
}
.login-form {
  :deep(.el-input__wrapper) {
    background: rgba(4, 20, 40, 0.85);
    box-shadow: 0 0 0 1px rgba(58, 160, 216, 0.18) inset;
  }
  :deep(.el-input__inner) { color: #e8f6ff; }
  :deep(.el-checkbox__label) { color: #8fb7e6; }
}
.login-extra { margin: 0 0 14px; }
.login-btn {
  width: 100%;
  height: 42px;
  border: none;
  background: #2b8fc4;
  box-shadow: none;
}
.login-btn:hover { background: #3aa0d8; filter: none; }
.login-code {
  width: 33%;
  height: 40px;
  float: right;
  img { cursor: pointer; vertical-align: middle; border-radius: 6px; }
}
.login-code-img { height: 40px; padding-left: 12px; }
.input-icon { height: 39px; width: 14px; margin-left: 0; }
.hint {
  margin-top: 8px;
  text-align: center;
  color: rgba(143, 183, 230, 0.75);
  font-size: 12px;
}
.el-login-footer {
  position: fixed;
  bottom: 12px;
  width: 100%;
  text-align: center;
  color: rgba(200, 230, 255, 0.7);
  font-size: 12px;
  letter-spacing: 1px;
  z-index: 2;
}
</style>
