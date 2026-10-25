// 沙盘经平台 API、EMQX 向 ESP32 现场设备下发命令
const TOKEN_COOKIE = 'Admin-Token'

function readCookie(name) {
  const match = document.cookie.match(new RegExp('(?:^|; )' + name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '=([^;]*)'))
  return match ? decodeURIComponent(match[1]) : ''
}

export function getApiBase() {
  if (window.__VPP_API_BASE__) return window.__VPP_API_BASE__
  const saved = localStorage.getItem('vpp-api-base')
  if (saved) return saved
  return location.hostname === 'localhost' || location.hostname === '127.0.0.1' ? '/dev-api' : '/prod-api'
}

window.addEventListener('message', event => {
  if (event.data?.type === 'vpp-config' && event.data.apiBase) {
    window.__VPP_API_BASE__ = event.data.apiBase
    localStorage.setItem('vpp-api-base', event.data.apiBase)
  }
})

async function dispatchLive(path, body) {
  const token = readCookie(TOKEN_COOKIE)
  if (!token) {
    throw new Error('请先登录平台')
  }
  const response = await fetch(`${getApiBase()}${path}`, {
    method: 'POST',
    credentials: 'include',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${token}`,
    },
    body: JSON.stringify(body),
  })
  const data = await response.json().catch(() => ({}))
  if (!response.ok || data.code !== 200) {
    throw new Error(data.msg || `下发失败 (${response.status})`)
  }
  return data
}

export async function dispatchRgbLive(color) {
  return dispatchLive('/iot/dispatch/rgb', { color })
}

export async function dispatchFanLive(speed) {
  return dispatchLive('/iot/dispatch/fan', { speed })
}

export async function dispatchRelayLive(on) {
  return dispatchLive('/iot/dispatch/relay', { on })
}

export const RGB_LABELS = {
  red: '红灯',
  yellow: '黄灯',
  green: '绿灯',
  off: '熄灭',
}
