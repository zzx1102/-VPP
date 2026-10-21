// ɳ�� �� ƽ̨��� �� EMQX �� ESP32 �ֳ��·�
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

export async function dispatchRgbLive(color) {
  const token = readCookie(TOKEN_COOKIE)
  if (!token) {
    throw new Error('���ȵ�¼ƽ̨�����·�')
  }
  const response = await fetch(`${getApiBase()}/iot/dispatch/rgb`, {
    method: 'POST',
    credentials: 'include',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${token}`,
    },
    body: JSON.stringify({ color }),
  })
  const data = await response.json().catch(() => ({}))
  if (!response.ok || data.code !== 200) {
    throw new Error(data.msg || `�·�ʧ�� (${response.status})`)
  }
  return data
}

export const RGB_LABELS = {
  red: '���',
  yellow: '�Ƶ�',
  green: '�̵�',
  off: 'Ϩ��',
}
