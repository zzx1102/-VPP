<template>
<!-- VPP-MODULE: shanxi weather map -->
  <div class="app-container vpp-page weather-page">
    <div class="page-hero">
      <div>
        <h3>山西省气象地图</h3>
        <p>实况气温着色 · 点击地市查看湿度、风速与电价压力（数据源 Open-Meteo / GeoJSON: apache/echarts）</p>
      </div>
      <div class="hero-actions">
        <el-button type="primary" :loading="loading" @click="loadAll">刷新实况</el-button>
        <el-button @click="$router.push('/weather/price')">预测与电价</el-button>
        <el-button @click="$router.push('/weather/compare')">预测对比</el-button>
      </div>
    </div>

    <div class="kpi-row" v-loading="loading">
      <div class="kpi">
        <div class="k">基准电价</div>
        <div class="v">{{ basePrice }} <small>元/MWh</small></div>
      </div>
      <div class="kpi">
        <div class="k">全省均温</div>
        <div class="v">{{ avgTemp }}</div>
      </div>
      <div class="kpi">
        <div class="k">均电价指数</div>
        <div class="v">{{ avgIndex }}</div>
      </div>
      <div class="kpi">
        <div class="k">数据来源</div>
        <div class="v src">{{ source }}</div>
      </div>
    </div>

    <el-card shadow="never" class="map-card" v-loading="loading">
      <div class="weather-layout">
        <div ref="mapRef" class="weather-map"></div>
        <div class="weather-side">
          <div class="ws-title">{{ selected?.name || '全省概况' }}</div>
          <div class="ws-row"><span>气温</span><strong>{{ selected ? fmt(selected.temp, 1) + ' ℃' : avgTemp }}</strong></div>
          <div class="ws-row"><span>湿度</span><strong>{{ selected ? selected.humidity + ' %' : avgHumidity }}</strong></div>
          <div class="ws-row"><span>风速</span><strong>{{ selected ? fmt(selected.wind, 1) + ' km/h' : '-' }}</strong></div>
          <div class="ws-row"><span>天气</span><strong>{{ selected?.sky || '—' }}</strong></div>
          <div class="ws-row"><span>电价指数</span><strong>{{ selected ? fmt(selected.priceIndex, 1) : avgIndex }}</strong></div>
          <div class="ws-row"><span>估测电价</span><strong>{{ selected ? fmt(selected.estPrice, 1) + ' 元' : '-' }}</strong></div>
          <div class="ws-reason">{{ selected?.reason || hint }}</div>
          <div class="level-tag" :class="levelClass(selected?.priceLevel)">{{ selected?.priceLevel || '—' }}</div>
          <div class="city-list">
            <div
              v-for="c in cities"
              :key="c.name"
              class="city-chip"
              :class="{ active: selected?.name === c.name }"
              @click="selectCity(c.name)"
            >
              <span>{{ c.name }}</span>
              <em>{{ fmt(c.temp, 1) }}℃</em>
            </div>
          </div>
        </div>
      </div>
    </el-card>
  </div>
</template>

<script setup name="VppWeatherMap">
import * as echarts from 'echarts'
import { getWeatherCurrent, normalizeWeatherCities, WEATHER_HINT } from '@/api/vpp/weather'

const loading = ref(false)
const mapRef = ref(null)
const cities = ref([])
const selected = ref(null)
const source = ref('Open-Meteo')
const basePrice = ref(400)
const hint = ref(WEATHER_HINT)
let mapChart = null

const avgTemp = computed(() => {
  if (!cities.value.length) return '-'
  const s = cities.value.reduce((a, c) => a + (Number(c.temp) || 0), 0)
  return fmt(s / cities.value.length, 1) + ' ℃'
})
const avgHumidity = computed(() => {
  if (!cities.value.length) return '-'
  const s = cities.value.reduce((a, c) => a + (Number(c.humidity) || 0), 0)
  return Math.round(s / cities.value.length) + ' %'
})
const avgIndex = computed(() => {
  if (!cities.value.length) return '-'
  const s = cities.value.reduce((a, c) => a + (Number(c.priceIndex) || 0), 0)
  return fmt(s / cities.value.length, 1)
})

function fmt(n, digits = 1) {
  if (n == null || n === '' || Number.isNaN(Number(n))) return '-'
  return Number(n).toFixed(digits)
}

function levelClass(lv) {
  if (lv === '极端') return 'lv-bad'
  if (lv === '偏紧') return 'lv-warn'
  if (lv === '宽松') return 'lv-ok'
  if (lv === '平稳') return 'lv-mid'
  return 'lv-mid'
}

async function ensureMap() {
  if (echarts.getMap('shanxiWeather')) return true
  try {
    const res = await fetch('/geo/shanxi.json')
    const geo = await res.json()
    ;(geo.features || []).forEach(f => {
      const n = f.properties && f.properties.name
      if (n && /市$/.test(n)) f.properties.name = n.replace(/市$/, '')
    })
    echarts.registerMap('shanxiWeather', geo)
    return true
  } catch (e) {
    return false
  }
}

function selectCity(name) {
  selected.value = cities.value.find(c => c.name === name) || null
  renderMap()
}

function tempColor(t, minT, maxT) {
  const span = Math.max(0.1, maxT - minT)
  const r = Math.min(1, Math.max(0, (Number(t) - minT) / span))
  const stops = [
    [0, [26, 95, 138]],
    [0.25, [58, 160, 216]],
    [0.5, [60, 184, 137]],
    [0.75, [212, 168, 75]],
    [1, [224, 112, 64]]
  ]
  let a = stops[0]
  let b = stops[stops.length - 1]
  for (let i = 0; i < stops.length - 1; i++) {
    if (r >= stops[i][0] && r <= stops[i + 1][0]) {
      a = stops[i]
      b = stops[i + 1]
      break
    }
  }
  const u = (r - a[0]) / Math.max(0.001, b[0] - a[0])
  const rgb = a[1].map((c, i) => Math.round(c + (b[1][i] - c) * u))
  return `rgb(${rgb.join(',')})`
}

function renderMap() {
  if (!mapRef.value) return
  if (!mapChart) mapChart = echarts.init(mapRef.value)
  const list = cities.value
  const sel = selected.value?.name
  const temps = list.map(c => Number(c.temp)).filter(n => !Number.isNaN(n))
  const minT = temps.length ? Math.min(...temps) - 0.8 : 0
  const maxT = temps.length ? Math.max(...temps) + 0.8 : 30
  const mapData = list.map(c => ({
    name: c.name,
    value: c.temp,
    selected: c.name === sel
  }))
  const scatter = list.map(c => {
    const active = c.name === sel
    const color = tempColor(c.temp, minT, maxT)
    return {
      name: c.name,
      value: [c.lon, c.lat, c.temp, c.humidity, c.sky, c.priceIndex],
      symbolSize: active ? 22 : Math.max(11, Math.min(18, 9 + Math.abs(Number(c.temp)) * 0.28)),
      itemStyle: {
        color: active ? '#fff1b8' : color,
        borderColor: active ? '#ffe08a' : 'rgba(255,255,255,.55)',
        borderWidth: active ? 2 : 1.2,
        shadowBlur: active ? 18 : 12,
        shadowColor: active ? 'rgba(255, 210, 120, .85)' : 'rgba(94, 200, 240, 0.5)'
      }
    }
  })
  mapChart.setOption({
    backgroundColor: 'transparent',
    tooltip: {
      trigger: 'item',
      backgroundColor: 'rgba(6, 22, 40, 0.92)',
      borderColor: 'rgba(76, 201, 255, 0.45)',
      borderWidth: 1,
      padding: [10, 14],
      textStyle: { color: '#e8f6ff', fontSize: 12 },
      extraCssText: 'backdrop-filter: blur(6px); box-shadow: 0 8px 28px rgba(0,20,50,.45); border-radius: 8px;',
      formatter: p => {
        const hit = list.find(c => c.name === p.name)
        if (!hit) return p.name
        return [
          `<div style="font-weight:650;margin-bottom:6px;font-size:13px">${hit.name}</div>`,
          `<div style="color:#8fb7e6">气温 <span style="color:#fff">${fmt(hit.temp)} ℃</span></div>`,
          `<div style="color:#8fb7e6">湿度 <span style="color:#fff">${hit.humidity}%</span></div>`,
          `<div style="color:#8fb7e6">电价指数 <span style="color:#fff">${fmt(hit.priceIndex)}</span></div>`,
          hit.sky ? `<div style="margin-top:4px;color:#3cb889">${hit.sky}</div>` : ''
        ].join('')
      }
    },
    visualMap: {
      min: minT,
      max: maxT,
      right: 18,
      bottom: 28,
      orient: 'vertical',
      itemWidth: 12,
      itemHeight: 120,
      text: ['高温', '低温'],
      textGap: 8,
      textStyle: { color: '#9fc4e8', fontSize: 11 },
      inRange: {
        color: ['#165a86', '#2f96c8', '#3cb889', '#d4a84b', '#e07040']
      },
      backgroundColor: 'rgba(6, 22, 40, 0.55)',
      borderColor: 'rgba(76, 201, 255, 0.28)',
      padding: [10, 8],
      calculable: true,
      handleStyle: { color: '#e8f6ff', borderColor: '#4cc9ff' },
      seriesIndex: 0
    },
    geo: {
      map: 'shanxiWeather',
      roam: true,
      zoom: 1.08,
      scaleLimit: { min: 0.7, max: 6 },
      layoutCenter: ['46%', '52%'],
      layoutSize: '94%',
      label: { show: false },
      itemStyle: {
        areaColor: {
          type: 'radial',
          x: 0.45,
          y: 0.42,
          r: 0.85,
          colorStops: [
            { offset: 0, color: 'rgba(22, 72, 118, 0.78)' },
            { offset: 1, color: 'rgba(6, 28, 52, 0.88)' }
          ]
        },
        borderColor: 'rgba(120, 210, 255, 0.85)',
        borderWidth: 1.35,
        shadowColor: 'rgba(40, 180, 255, 0.55)',
        shadowBlur: 26,
        shadowOffsetY: 2
      },
      emphasis: {
        itemStyle: {
          areaColor: 'rgba(58, 170, 255, 0.42)',
          borderColor: '#9ae6ff',
          borderWidth: 1.7,
          shadowBlur: 22,
          shadowColor: 'rgba(80, 200, 255, 0.7)'
        },
        label: { show: false }
      },
      select: {
        itemStyle: {
          areaColor: 'rgba(212, 168, 75, 0.4)',
          borderColor: '#ffe08a',
          borderWidth: 1.9,
          shadowBlur: 24,
          shadowColor: 'rgba(255, 200, 100, 0.55)'
        },
        label: { show: false }
      },
      selectedMode: 'single'
    },
    series: [
      {
        name: '气温',
        type: 'map',
        geoIndex: 0,
        data: mapData,
        selectedMode: 'single',
        select: {
          itemStyle: {
            areaColor: 'rgba(212, 168, 75, 0.42)',
            borderColor: '#ffe08a',
            borderWidth: 1.8
          }
        }
      },
      {
        name: '站点',
        type: 'effectScatter',
        coordinateSystem: 'geo',
        zlevel: 3,
        rippleEffect: { brushType: 'stroke', scale: 3.6, period: 3.2 },
        label: {
          show: true,
          formatter: p => `{name|${p.name}}  {temp|${Number(p.value[2]).toFixed(1)}°}`,
          position: 'right',
          distance: 8,
          backgroundColor: 'rgba(6, 22, 40, 0.72)',
          borderColor: 'rgba(76, 201, 255, 0.28)',
          borderWidth: 1,
          borderRadius: 4,
          padding: [3, 7],
          rich: {
            name: {
              color: '#e8f6ff',
              fontSize: 11,
              fontWeight: 600,
              textBorderColor: 'rgba(0, 16, 36, 0.9)',
              textBorderWidth: 2
            },
            temp: {
              color: '#7ee0b8',
              fontSize: 11,
              fontWeight: 650,
              textBorderColor: 'rgba(0, 16, 36, 0.9)',
              textBorderWidth: 2
            }
          }
        },
        data: scatter
      }
    ]
  }, true)
  mapChart.off('click')
  mapChart.on('click', params => {
    if (list.some(c => c.name === params.name)) selectCity(params.name)
  })
}

async function loadAll() {
  loading.value = true
  try {
    const ok = await ensureMap()
    if (!ok) {
      source.value = '地图加载失败 /geo/shanxi.json'
      return
    }
    const res = await getWeatherCurrent()
    const d = res.data || {}
    cities.value = normalizeWeatherCities(d.cities || [])
    basePrice.value = d.basePrice || 400
    source.value = d.source || 'Open-Meteo'
    hint.value = (d.hint && !/\?/.test(String(d.hint))) ? d.hint : WEATHER_HINT
    if (!selected.value && cities.value.length) selected.value = cities.value[0]
    else if (selected.value) {
      selected.value = cities.value.find(c => c.name === selected.value.name) || cities.value[0]
    }
    await nextTick()
    renderMap()
  } finally {
    loading.value = false
  }
}

function onResize() {
  mapChart && mapChart.resize()
}

onMounted(() => {
  loadAll()
  window.addEventListener('resize', onResize)
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  if (mapChart) { mapChart.dispose(); mapChart = null }
})
</script>

<style scoped>
.weather-page {
  background:
    radial-gradient(ellipse 70% 40% at 90% 0%, rgba(58, 160, 216, 0.12), transparent 55%),
    radial-gradient(ellipse 50% 30% at 10% 20%, rgba(60, 184, 137, 0.06), transparent 50%);
}
.page-hero {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
  margin-bottom: 14px;
}
.hero-actions { display: flex; gap: 8px; flex-shrink: 0; }
.kpi-row {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 14px;
}
.kpi {
  padding: 12px 14px;
  border-radius: 8px;
  border: 1px solid rgba(58, 160, 216, 0.22);
  background: rgba(10, 28, 48, 0.4);
}
.kpi .k { font-size: 12px; color: #8fb7e6; margin-bottom: 6px; }
.kpi .v { font-size: 20px; font-weight: 650; color: #e8f6ff; }
.kpi .v small { font-size: 12px; font-weight: 400; color: #8fb7e6; }
.kpi .v.src { font-size: 14px; }
.map-card {
  background: rgba(10, 28, 48, 0.35);
  border: 1px solid rgba(58, 160, 216, 0.22);
}
.weather-layout {
  display: grid;
  grid-template-columns: 1.7fr 0.85fr;
  gap: 14px;
  min-height: 480px;
}
.weather-map {
  position: relative;
  width: 100%;
  height: 480px;
  border-radius: 10px;
  overflow: hidden;
  border: 1px solid rgba(76, 201, 255, 0.28);
  background:
    radial-gradient(ellipse 55% 48% at 46% 48%, rgba(36, 110, 180, 0.32), transparent 68%),
    radial-gradient(ellipse 80% 70% at 50% 55%, rgba(8, 40, 72, 0.5), transparent 75%),
    linear-gradient(165deg, rgba(4, 18, 36, 0.95) 0%, rgba(8, 32, 58, 0.9) 45%, rgba(4, 16, 32, 0.98) 100%);
  box-shadow:
    inset 0 0 60px rgba(40, 160, 255, 0.08),
    inset 0 1px 0 rgba(140, 210, 255, 0.12),
    0 0 0 1px rgba(76, 201, 255, 0.06);
}
.weather-map > * {
  position: relative;
  z-index: 1;
}
.weather-map::before {
  content: '';
  pointer-events: none;
  position: absolute;
  inset: 0;
  z-index: 0;
  opacity: 0.18;
  background-image:
    linear-gradient(rgba(90, 180, 255, 0.09) 1px, transparent 1px),
    linear-gradient(90deg, rgba(90, 180, 255, 0.09) 1px, transparent 1px);
  background-size: 36px 36px;
  mask-image: radial-gradient(ellipse 70% 65% at 46% 50%, #000 20%, transparent 75%);
}
.weather-map::after {
  content: '';
  pointer-events: none;
  position: absolute;
  inset: 0;
  z-index: 0;
  background:
    radial-gradient(ellipse 40% 30% at 18% 12%, rgba(76, 201, 255, 0.1), transparent 60%),
    radial-gradient(ellipse 35% 28% at 88% 82%, rgba(60, 184, 137, 0.08), transparent 55%);
}
.weather-side {
  padding: 14px 16px;
  border-radius: 10px;
  border: 1px solid rgba(76, 201, 255, 0.22);
  background:
    linear-gradient(180deg, rgba(12, 36, 62, 0.72) 0%, rgba(6, 21, 37, 0.78) 100%);
  box-shadow: inset 0 1px 0 rgba(140, 210, 255, 0.08);
}
.ws-title {
  font-size: 16px;
  font-weight: 650;
  color: #e8f6ff;
  margin-bottom: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid rgba(76, 201, 255, 0.16);
  letter-spacing: 0.02em;
}
.ws-row {
  display: flex;
  justify-content: space-between;
  padding: 8px 0;
  border-bottom: 1px solid rgba(58, 160, 216, 0.1);
  font-size: 13px;
  color: #8fb7e6;
}
.ws-row strong { color: #e8f6ff; font-weight: 600; }
.ws-reason {
  margin-top: 12px;
  font-size: 12px;
  line-height: 1.55;
  color: #c8dced;
  padding: 8px 10px;
  border-radius: 6px;
  background: rgba(8, 28, 48, 0.45);
  border: 1px solid rgba(58, 160, 216, 0.12);
}
.level-tag {
  display: inline-block;
  margin-top: 10px;
  padding: 2px 10px;
  border-radius: 4px;
  font-size: 12px;
}
.lv-ok { background: rgba(60,184,137,.2); color: #3cb889; }
.lv-mid { background: rgba(58,160,216,.2); color: #5ec8f0; }
.lv-warn { background: rgba(212,168,75,.22); color: #d4a84b; }
.lv-bad { background: rgba(224,112,64,.22); color: #e07040; }
.city-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  margin-top: 14px;
  max-height: 220px;
  overflow: auto;
}
.city-chip {
  display: flex;
  justify-content: space-between;
  padding: 8px 10px;
  border-radius: 6px;
  cursor: pointer;
  font-size: 12px;
  color: #c8dced;
  background: rgba(10, 31, 51, 0.55);
  border: 1px solid rgba(58, 160, 216, 0.16);
  transition: border-color 0.2s, background 0.2s, box-shadow 0.2s;
}
.city-chip em { font-style: normal; color: #3cb889; font-weight: 600; }
.city-chip:hover, .city-chip.active {
  border-color: rgba(76, 201, 255, 0.5);
  background: rgba(58, 160, 216, 0.16);
  box-shadow: 0 0 12px rgba(58, 160, 216, 0.12);
}
.city-chip.active {
  border-color: rgba(255, 210, 120, 0.55);
  background: rgba(212, 168, 75, 0.14);
}
@media (max-width: 1100px) {
  .weather-layout { grid-template-columns: 1fr; }
  .kpi-row { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .weather-map { height: 420px; }
}
</style>
