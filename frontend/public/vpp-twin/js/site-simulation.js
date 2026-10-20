// 智慧温室基地仿真状态机：农业工序、电力调度、车辆巡检共用同一时钟。
export class SiteSimulation {
  constructor() {
    this.running = true
    this.time = 0
    this.dayPhase = 0.38
    this.transplant = { stage: 0, stageTime: 0, stageName: '等待' }
    this.environment = { temperature: 24.6, humidity: 68, light: 680, co2: 720, soil: 42 }
    this.power = { generation: 0, load: 0, battery: 72, batteryMode: '备用待机', grid: 0 }
    this.vehicleStates = new Map()
    this.fault = null
    this.alarm = false
    this.listeners = new Set()
  }

  subscribe(listener) {
    this.listeners.add(listener)
    return () => this.listeners.delete(listener)
  }

  setRunning(value) {
    this.running = Boolean(value)
    this.emit()
  }

  toggle() {
    this.setRunning(!this.running)
  }

  triggerFault(type = '温室环境超限') {
    this.fault = { type, time: this.time, duration: 8 }
    this.alarm = true
    this.emit()
  }

  clearFault() {
    this.fault = null
    this.alarm = false
    this.emit()
  }

  update(dt) {
    if (!this.running) return
    const step = Math.min(dt, 0.05)
    this.time += step
    this.dayPhase = (this.dayPhase + step / 180) % 1

    const daylight = Math.max(0, Math.sin(this.dayPhase * Math.PI * 2))
    this.environment.temperature = 21.7 + daylight * 5.9 + Math.sin(this.time * 0.12) * 0.35
    this.environment.humidity = 72 - daylight * 12 + Math.sin(this.time * 0.17) * 1.2
    this.environment.light = Math.round(170 + daylight * 760)
    this.environment.co2 = Math.round(660 + (1 - daylight) * 150 + Math.sin(this.time * 0.08) * 18)
    this.environment.soil = 39 + Math.sin(this.time * 0.055) * 4.5

    this.transplant.stageTime += step
    const stages = [
      ['等待', 3.2], ['抓取菜苗', 2.1], ['搬运', 3.0], ['精准落盘', 2.0], ['复位回位', 2.8],
    ]
    if (this.transplant.stageTime > stages[this.transplant.stage][1]) {
      this.transplant.stage = (this.transplant.stage + 1) % stages.length
      this.transplant.stageTime = 0
    }
    this.transplant.stageName = stages[this.transplant.stage][0]

    const pv = 92 * daylight
    const greenhouseLoad = 28 + (this.environment.temperature < 22 ? 18 : 0) + (this.environment.light < 430 ? 14 : 0)
    const baseLoad = 23 + 5 * (0.5 + 0.5 * Math.sin(this.time * 0.19))
    this.power.generation = Math.round(pv * 10) / 10
    this.power.load = Math.round((greenhouseLoad + baseLoad) * 10) / 10
    const balance = this.power.generation - this.power.load
    if (balance > 8 && this.power.battery < 97) {
      this.power.batteryMode = '充电'
      this.power.battery = Math.min(98, this.power.battery + step * 0.7)
    } else if (balance < -8 && this.power.battery > 16) {
      this.power.batteryMode = '放电'
      this.power.battery = Math.max(16, this.power.battery - step * 0.55)
    } else if (Math.abs(balance) <= 8 && Math.abs(Math.sin(this.time * .24)) > .3) {
      this.power.batteryMode = '稳压'
    } else {
      this.power.batteryMode = '备用待机'
    }
    this.power.grid = Math.round((balance > 0 ? balance * 0.62 : balance) * 10) / 10

    if (this.fault) {
      this.fault.duration -= step
      if (this.fault.duration <= 0) this.clearFault()
    }
    this.emit()
  }

  emit() {
    for (const listener of this.listeners) listener(this)
  }

  snapshot() {
    return {
      running: this.running,
      time: this.time,
      dayPhase: this.dayPhase,
      transplant: { ...this.transplant },
      environment: { ...this.environment },
      power: { ...this.power },
      fault: this.fault,
      alarm: this.alarm,
    }
  }
}
