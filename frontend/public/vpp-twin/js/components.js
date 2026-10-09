// 静态沙盘与 Vue 沙盘共用同一份设备模型、端口定义与动画。
// 根目录 index.html 的 import map 将共享模块中的 three 解析到本地 lib。
export {
  COMPONENT_DEFS,
  CATEGORIES,
  CAT_ICONS,
  PORT_COLORS,
  makeLabel,
  createComponentModel,
} from './models.js'

