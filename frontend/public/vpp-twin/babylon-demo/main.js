import { Renderer } from './core/renderer.js';
import { SceneManager } from './core/scene-manager.js';
import { Raycaster } from './core/raycaster.js';
import { DataChannel } from './core/data-channel.js';

const canvas = document.getElementById('renderCanvas');
const toast = document.getElementById('toast');
const pickState = document.getElementById('pickState');
const channelState = document.getElementById('channelState');
const devicePanel = document.getElementById('devicePanel');
const deviceTitle = document.getElementById('deviceTitle');
const deviceBody = document.getElementById('deviceBody');
const tourBtn = document.getElementById('tourBtn');

const renderer = await Renderer.create(canvas);
pickState.textContent = renderer.mode + ' · ready';

let activeScene = null;
const manager = new SceneManager(renderer, {
  onData: (state) => {
    if (devicePanel.classList.contains('show') && devicePanel.dataset.kind) renderDevice(state);
  },
});

const channel = new DataChannel({
  url: window.VPP_WS_URL || '',
  onStatus: (text) => { channelState.textContent = text; },
  onData: (payload) => { if (activeScene && activeScene.applyData) activeScene.applyData(payload); },
});

function renderDevice(state) {
  const g = state.greenhouse;
  const p = state.power;
  const rows = {
    连片智能玻璃温室: [['空气温度', g.temperature.toFixed(1) + ' ℃'], ['空气湿度', g.humidity.toFixed(0) + ' %'], ['CO₂ 浓度', g.co2.toFixed(0) + ' ppm'], ['土壤湿度', g.soil.toFixed(0) + ' %']],
    分布式光伏阵列: [['实时出力', p.pv.toFixed(1) + ' kW'], ['负载功率', p.load.toFixed(1) + ' kW'], ['日发电量', (p.pv * 6.4).toFixed(0) + ' kWh']],
    储能电池舱: [['电池 SOC', p.soc.toFixed(0) + ' %'], ['充电功率', (Math.max(0, p.pv - p.load)).toFixed(1) + ' kW'], ['运行状态', p.soc > 25 ? '正常待机' : '放电告警']],
    微电网配电室: [['母线电压', '10.6 kV'], ['线路电流', (p.load / 12).toFixed(1) + ' A'], ['供电路径', p.pv > p.load ? '余电上送' : '市电补充']],
    虚拟电厂集控中心: [['调度模式', p.pv > p.load ? '余电并网' : '削峰填谷'], ['预测出力', (p.pv * 1.12).toFixed(0) + ' kW'], ['告警状态', state.fault ? '设备故障' : '运行正常']],
  };
  const list = rows[devicePanel.dataset.kind] || [['数据类型', '环境与动力监测'], ['更新时间', new Date().toLocaleTimeString()]];
  deviceBody.innerHTML = list.map((row) => '<div class="row"><span>' + row[0] + '</span><b>' + row[1] + '</b></div>').join('');
}

function showDevice(mesh) {
  const meta = mesh.metadata || {};
  devicePanel.classList.add('show');
  devicePanel.dataset.kind = meta.kind || mesh.name;
  deviceTitle.textContent = devicePanel.dataset.kind;
  if (activeScene && activeScene.state) renderDevice(activeScene.state);
}

new Raycaster(renderer.scene, (mesh, point) => {
  pickState.textContent = mesh.name + ' · ' + point.toString();
  toast.textContent = mesh.name + '  |  ' + point.toString();
  toast.classList.add('show');
  clearTimeout(window.__toast);
  window.__toast = setTimeout(() => toast.classList.remove('show'), 2600);
  manager.orbit.focus(mesh);
  showDevice(mesh);
});

document.querySelectorAll('[data-scene]').forEach((button) => {
  button.onclick = () => {
    document.querySelectorAll('[data-scene]').forEach((item) => item.classList.remove('active'));
    button.classList.add('active');
    manager.presets.stop();
    tourBtn.classList.remove('active');
    devicePanel.classList.remove('show');
    activeScene = manager.switchTo(button.dataset.scene);
  };
});

document.querySelectorAll('[data-shot]').forEach((button) => {
  button.onclick = () => {
    manager.presets.stop();
    tourBtn.classList.remove('active');
    manager.presets.go(button.dataset.shot);
  };
});

tourBtn.onclick = () => {
  if (manager.presets.running) { manager.presets.stop(); tourBtn.classList.remove('active'); }
  else { manager.presets.start(); tourBtn.classList.add('active'); }
};

canvas.addEventListener('pointerdown', () => {
  if (manager.presets.running) { manager.presets.stop(); tourBtn.classList.remove('active'); }
});
document.getElementById('topView').onclick = () => manager.orbit.top();
document.getElementById('resetView').onclick = () => manager.orbit.reset();
document.getElementById('faultBtn').onclick = () => {
  if (activeScene && activeScene.state) activeScene.applyData({ fault: !activeScene.state.fault });
};
document.getElementById('closeDevice').onclick = () => devicePanel.classList.remove('show');

activeScene = manager.switchTo('bench');
channel.connect();
renderer.run();
