/** VPP API - 电网调控需求与方案库 */
import request from '@/utils/request'

export function listScheme(query) {
  return request({ url: '/vpp/gov/scheme/list', method: 'get', params: query })
}

export function getScheme(id) {
  return request({ url: '/vpp/gov/scheme/' + id, method: 'get' })
}

export function updateScheme(data) {
  return request({ url: '/vpp/gov/scheme', method: 'put', data })
}

export function addScheme(data) {
  return request({ url: '/vpp/gov/scheme', method: 'post', data })
}

export function delScheme(id) {
  return request({ url: '/vpp/gov/scheme/' + id, method: 'delete' })
}

export function listDemand(query) {
  return request({ url: '/vpp/gov/demand/list', method: 'get', params: query })
}

export function getDemand(id) {
  return request({ url: '/vpp/gov/demand/' + id, method: 'get' })
}

export function addDemand(data) {
  return request({ url: '/vpp/gov/demand', method: 'post', data })
}

export function updateDemand(data) {
  return request({ url: '/vpp/gov/demand', method: 'put', data })
}

export function delDemand(id) {
  return request({ url: '/vpp/gov/demand/' + id, method: 'delete' })
}

// 编制 / 下发按户号逐条写远程库，16 户号会超过全局 10 秒。
// 客户端提前断开不会取消服务端事务，重复点击会堵在行锁上再次超时。
const DEMAND_WRITE_TIMEOUT = 180000

export function planDemand(id) {
  return request({ url: '/vpp/gov/demand/plan/' + id, method: 'put', timeout: DEMAND_WRITE_TIMEOUT })
}

export function dispatchDemand(id) {
  return request({ url: '/vpp/gov/demand/dispatch/' + id, method: 'put', timeout: DEMAND_WRITE_TIMEOUT })
}

// 演示一键执行：编制 → 下发 → 出结果（返回削峰/结算/碳减排结果卡）
export function executeDemand(id) {
  return request({ url: '/vpp/gov/demand/execute/' + id, method: 'put', timeout: DEMAND_WRITE_TIMEOUT })
}

// 分摊说明：各户号能力来源、权重、分得 MW、是否触顶
export function getDemandAllocation(id) {
  return request({ url: '/vpp/gov/demand/alloc/' + id, method: 'get' })
}
