<template>
<!-- VPP-MODULE: shanxi weather map -->
  <div class="app-container vpp-page weather-page">
    <div class="page-hero">
      <div>
        <h3>山西省气象地图</h3>
        <p>实况气温着色 · 点击地市查看湿度、风速与电价压力（优先和风天气，失败回退 Open-Meteo · GeoJSON: apache/echarts）· 当前：{{ source }}</p>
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

// 去饱和「冷蓝 → 蓝灰 → 暖橙」，刻意不经过绿色；与 visualMap 图例共用同一组色
const TEMP_HEX = ['#3b7ba8', '#5c94b8', '#9aa8b8', '#d0a878', '#d2805a']
const TEMP_STOPS = [
  [0, [59, 123, 168]],
  [0.28, [92, 148, 184]],
  [0.55, [154, 168, 184]],
  [0.8, [208, 168, 120]],
  [1, [210, 128, 90]]
]

function tempColor(t, minT, maxT) {
  const span = Math.max(0.1, maxT - minT)
  const r = Math.min(1, Math.max(0, (Number(t) - minT) / span))
  const stops = TEMP_STOPS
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
    const size = Math.max(7, Math.min(13, 6 + Math.abs(Number(c.temp)) * 0.2))
    return {
      name: c.name,
      value: [c.lon, c.lat, c.temp, c.humidity, c.sky, c.priceIndex],
      symbolSize: active ? size + 5 : size,
      itemStyle: {
        color: active ? '#f0d9a0' : tempColor(c.temp, minT, maxT),
        borderColor: active ? '#ffe6b0' : 'rgba(255, 255, 255, 0.9)',
        borderWidth: active ? 2 : 1.2,
        shadowBlur: active ? 10 : 6,
        shadowColor: active ? 'rgba(240, 217, 160, 0.6)' : 'rgba(2, 10, 20, 0.55)'
      }
    }
  })
  mapChart.setOption({
    backgroundColor: 'transparent',
    tooltip: {
      trigger: 'item',
      backgroundColor: 'rgba(6, 20, 36, 0.94)',
      borderColor: 'rgba(150, 205, 240, 0.4)',
      borderWidth: 1,
      padding: [9, 12],
      textStyle: { color: '#e8f6ff', fontSize: 12 },
      extraCssText: 'border-radius:6px; box-shadow:0 6px 20px rgba(10,30,50,.28);',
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
      right: 16,
      bottom: 26,
      orient: 'vertical',
      itemWidth: 10,
      itemHeight: 110,
      text: ['高', '低'],
      textGap: 6,
      textStyle: { color: '#7f9fbe', fontSize: 11 },
      inRange: { color: TEMP_HEX },
      backgroundColor: 'transparent',
      borderWidth: 0,
      padding: [4, 2],
      calculable: false,
      seriesIndex: 0
    },
    geo: {
      map: 'shanxiWeather',
      roam: true,
      zoom: 1.1,
      scaleLimit: { min: 0.7, max: 6 },
      layoutCenter: ['48%', '52%'],
      layoutSize: '92%',
      // 地市名常显。offset 上移 10px 避让下方气温气泡——太原/晋中中心点仅差约 12px，0 偏移必撞
      label: {
        show: true,
        formatter: p => p.name,
        offset: [0, -10],
        color: '#eaf2fa',
        fontSize: 12,
        fontWeight: 600,
        textBorderColor: 'rgba(4, 14, 26, 0.9)',
        textBorderWidth: 3
      },
      itemStyle: {
        areaColor: '#0e2438',
        borderColor: 'rgba(150, 205, 240, 0.42)',
        borderWidth: 1,
        shadowBlur: 0
      },
      emphasis: {
        itemStyle: {
          areaColor: 'rgba(92, 148, 184, 0.45)',
          borderColor: '#bfe4ff',
          borderWidth: 1.4,
          shadowBlur: 0
        },
        label: { color: '#eaf2fa', fontWeight: 700 }
      },
      select: {
        itemStyle: {
          areaColor: 'rgba(210, 168, 88, 0.32)',
          borderColor: '#e8c070',
          borderWidth: 1.6,
          shadowBlur: 0
        },
        label: { color: '#eaf2fa', fontWeight: 700 }
      },
      selectedMode: 'single'
    },
    series: [
      {
        name: '气温',
        type: 'map',
        geoIndex: 0,
        data: mapData,
        selectedMode: 'single'
      },
      {
        name: '站点',
        type: 'scatter',
        coordinateSystem: 'geo',
        zlevel: 3,
        // 地名已贴在地块上，气泡只留温度
        label: {
          show: true,
          position: 'bottom',
          distance: 5,
          formatter: p => `${Number(p.value[2]).toFixed(1)}°`,
          color: '#e8f6ff',
          fontSize: 11,
          fontWeight: 600,
          backgroundColor: 'rgba(6, 20, 36, 0.72)',
          borderColor: 'rgba(150, 205, 240, 0.3)',
          borderWidth: 1,
          borderRadius: 3,
          padding: [2, 5]
        },
        emphasis: { scale: 1.15 },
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
  border-radius: 6px;
  overflow: hidden;
  border: 1px solid rgba(58, 160, 216, 0.18);
  background: linear-gradient(168deg, #0b2136 0%, #081a2c 55%, #061423 100%);
}
.weather-map > * {
  position: relative;
  z-index: 1;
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
