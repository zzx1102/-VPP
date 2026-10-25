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

export function planDemand(id) {
  return request({ url: '/vpp/gov/demand/plan/' + id, method: 'put' })
}

export function dispatchDemand(id) {
  return request({ url: '/vpp/gov/demand/dispatch/' + id, method: 'put' })
}

// 演示一键执行：编制 → 下发 → 出结果（返回削峰/结算/碳减排结果卡）
export function executeDemand(id) {
  return request({ url: '/vpp/gov/demand/execute/' + id, method: 'put', timeout: 60000 })
}

// 分摊说明：各户号能力来源、权重、分得 MW、是否触顶
export function getDemandAllocation(id) {
  return request({ url: '/vpp/gov/demand/alloc/' + id, method: 'get' })
}
