/** VPP API - 气象电价 */
import request from '@/utils/request'

export function getWeatherCurrent() {
  return request({ url: '/vpp/weather/current', method: 'get', timeout: 60000 })
}

export function getWeatherForecast(query) {
  return request({ url: '/vpp/weather/forecast', method: 'get', params: query, timeout: 60000 })
}

export function getWeatherHistory(query) {
  // 近一年归档需拉 Open-Meteo，默认 10s 会先超时
  return request({ url: '/vpp/weather/history', method: 'get', params: query, timeout: 120000 })
}

/** 山西 11 地市（与后端坐标顺序一致，用于接口中文乱码兜底） */
export const SHANXI_CITIES = [
  { name: '太原', lat: 37.87, lon: 112.55 },
  { name: '大同', lat: 40.09, lon: 113.30 },
  { name: '阳泉', lat: 37.86, lon: 113.58 },
  { name: '长治', lat: 36.20, lon: 113.12 },
  { name: '晋城', lat: 35.50, lon: 112.85 },
  { name: '朔州', lat: 39.33, lon: 112.43 },
  { name: '晋中', lat: 37.69, lon: 112.74 },
  { name: '运城', lat: 35.03, lon: 111.00 },
  { name: '忻州', lat: 38.42, lon: 112.73 },
  { name: '临汾', lat: 36.09, lon: 111.52 },
  { name: '吕梁', lat: 37.52, lon: 111.13 }
]

export const SHANXI_CITY_NAMES = SHANXI_CITIES.map(c => c.name)

export const WEATHER_DRIVER_TIPS = {
  hdd: '采暖度日：日均气温低于 18℃ 时，采暖负荷抬升电价压力',
  cdd: '制冷度日：日均气温高于 26℃ 时，空调负荷抬升电价压力',
  radiation: '短波辐射：日照强 → 光伏出力增 → 电价压力下降',
  wind: '风速：大风利于风电出力，缓解电价压力',
  extreme: '极端高温(≥35℃)/严寒(≤-12℃)叠加天气溢价',
  index: '电价指数 100=基准电价；>100 偏紧，<100 宽松'
}

export const WEATHER_HINT =
  '高温制冷/低温采暖抬升负荷电价压力；强日照与大风利于风光出力、缓解电价压力。'

function isGarbled(s) {
  if (s == null || s === '') return true
  const t = String(s)
  return /\?/.test(t) || /[\uFFFD]/.test(t)
}

export function skyText(code) {
  const c = Number(code)
  if (c === 0) return '晴'
  if (c === 1) return '晴间多云'
  if (c === 2) return '多云'
  if (c === 3) return '阴'
  if (c === 45 || c === 48) return '雾'
  if (c === 51 || c === 53 || c === 55) return '毛毛雨'
  if (c === 61 || c === 63 || c === 65) return '雨'
  if (c === 71 || c === 73 || c === 75) return '雪'
  if (c === 80 || c === 81 || c === 82) return '阵雨'
  if (c === 95 || c === 96 || c === 99) return '雷暴'
  return '—'
}

function matchCity(row, index) {
  if (index != null && SHANXI_CITIES[index]) return SHANXI_CITIES[index]
  const lat = Number(row?.lat)
  const lon = Number(row?.lon)
  if (!Number.isNaN(lat) && !Number.isNaN(lon)) {
    let best = null
    let bestD = 1e9
    for (const c of SHANXI_CITIES) {
      const d = Math.abs(c.lat - lat) + Math.abs(c.lon - lon)
      if (d < bestD) {
        bestD = d
        best = c
      }
    }
    if (best && bestD < 0.5) return best
  }
  return null
}

function inferLevel(row) {
  const lv = row?.priceLevel
  if (!isGarbled(lv) && ['极端', '偏紧', '宽松', '平稳'].includes(lv)) return lv
  const idx = Number(row?.priceIndex)
  if (!Number.isNaN(idx)) {
    if (idx >= 120) return '极端'
    if (idx >= 108) return '偏紧'
    if (idx <= 90) return '宽松'
  }
  return '平稳'
}

function inferReason(row) {
  if (!isGarbled(row?.reason)) return row.reason
  const parts = []
  if (Number(row?.cdd) > 0.5 || Number(row?.demandPressure) > 8) parts.push('制冷/采暖负荷↑')
  if (Number(row?.solarRelief) > 8) parts.push('光伏出力↑')
  if (Number(row?.windRelief) > 4) parts.push('风电助力')
  if (inferLevel(row) === '极端') parts.push('极端天气溢价')
  return parts.length ? parts.join(' ') : '供需相对均衡'
}

/** 纠正后端编码损坏的中文字段 */
export function normalizeWeatherCity(row, index) {
  if (!row) return row
  const known = matchCity(row, index)
  return {
    ...row,
    name: isGarbled(row.name) ? (known?.name || row.name) : row.name,
    sky: isGarbled(row.sky) ? skyText(row.code) : row.sky,
    priceLevel: inferLevel(row),
    reason: inferReason(row)
  }
}

export function normalizeWeatherCities(list) {
  return (list || []).map((row, i) => normalizeWeatherCity(row, i))
}

export function normalizeWeatherDays(list) {
  return (list || []).map(row => normalizeWeatherCity(row, null))
}

export function pickDriverTips(apiDrivers) {
  const d = apiDrivers || {}
  const keys = ['hdd', 'cdd', 'radiation', 'wind', 'extreme', 'index']
  return keys.map(k => (isGarbled(d[k]) ? WEATHER_DRIVER_TIPS[k] : d[k])).filter(Boolean)
}
