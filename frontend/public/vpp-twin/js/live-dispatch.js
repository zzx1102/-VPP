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

export const deviceLiveState = {
  cmd: '—',
  fan: 0,
  relay: false,
  ip: '—',
  mqtt: '—',
  updatedAt: null,
}

export function formatOledMirror(state = deviceLiveState) {
  const relayText = state.relay ? 'ON' : 'OFF'
  const mqttText = state.mqtt || (state.updatedAt ? 'OK' : '—')
  return [
    'VPP ESP32-S3',
    `WiFi: ${state.ip || '—'}`,
    `MQTT: ${mqttText}`,
    `Cmd: ${state.cmd || '—'}`,
    `Fan: ${state.fan ?? 0}`,
    `Relay: ${relayText}`,
  ].join('\n')
}

function applyDeviceStatus(data) {
  if (!data) return deviceLiveState
  if (data.cmd != null) deviceLiveState.cmd = data.cmd
  if (data.fan != null) deviceLiveState.fan = data.fan
  if (data.relay != null) deviceLiveState.relay = data.relay
  if (data.ip) deviceLiveState.ip = data.ip
  if (data.updatedAt) deviceLiveState.updatedAt = data.updatedAt
  deviceLiveState.mqtt = data.updatedAt ? 'OK' : deviceLiveState.mqtt
  return deviceLiveState
}

async function authFetch(path) {
  const token = readCookie(TOKEN_COOKIE)
  if (!token) {
    throw new Error('请先登录平台')
  }
  const response = await fetch(`${getApiBase()}${path}`, {
    method: 'GET',
    credentials: 'include',
    headers: {
      Authorization: `Bearer ${token}`,
    },
  })
  const data = await response.json().catch(() => ({}))
  if (!response.ok || data.code !== 200) {
    throw new Error(data.msg || `请求失败 (${response.status})`)
  }
  return data
}

export async function fetchDeviceStatus() {
  const data = await authFetch('/iot/dispatch/device-status')
  return applyDeviceStatus(data.data)
}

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

export async function dispatchRgbLive(color, brightness) {
  const body = { color }
  if (color !== 'off' && brightness != null) {
    body.brightness = Math.max(0, Math.min(100, Math.round(Number(brightness) || 0)))
  }
  const res = await dispatchLive('/iot/dispatch/rgb', body)
  deviceLiveState.cmd = body.brightness != null && color !== 'off'
    ? `${color}:${body.brightness}`
    : color
  deviceLiveState.mqtt = 'OK'
  deviceLiveState.updatedAt = Date.now()
  return res
}

export async function dispatchFanLive(speed) {
  const res = await dispatchLive('/iot/dispatch/fan', { speed })
  deviceLiveState.cmd = `fan:${speed}`
  deviceLiveState.fan = speed
  deviceLiveState.mqtt = 'OK'
  deviceLiveState.updatedAt = Date.now()
  return res
}

export async function dispatchRelayLive(on) {
  const res = await dispatchLive('/iot/dispatch/relay', { on })
  deviceLiveState.cmd = on ? 'relay:on' : 'relay:off'
  deviceLiveState.relay = on
  deviceLiveState.mqtt = 'OK'
  deviceLiveState.updatedAt = Date.now()
  return res
}

export const RGB_LABELS = {
  red: '红灯',
  yellow: '黄灯',
  green: '绿灯',
  off: '熄灭',
}
