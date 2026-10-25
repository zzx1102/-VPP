/** VPP API - 调控计划与执行监测 */
import request from '@/utils/request'

export function listPlan(query) {
  return request({ url: '/vpp/control/plan/list', method: 'get', params: query })
}

export function getPlan(id) {
  return request({ url: '/vpp/control/plan/' + id, method: 'get' })
}

export function addPlan(data) {
  return request({ url: '/vpp/control/plan', method: 'post', data })
}

export function updatePlanItems(planId, items) {
  return request({ url: '/vpp/control/plan/' + planId + '/items', method: 'put', data: items })
}

export function dispatchPlan(id) {
  return request({ url: '/vpp/control/plan/dispatch/' + id, method: 'put' })
}

export function delPlan(id) {
  return request({ url: '/vpp/control/plan/' + id, method: 'delete' })
}

export function listExecution(query) {
  return request({ url: '/vpp/control/execution/list', method: 'get', params: query })
}

/** 调控成绩单：一次调控的计划/执行/结算/碳排汇总 */
export function getPlanReport(planId) {
  return request({ url: '/vpp/control/plan/' + planId + '/report', method: 'get' })
}

/** 同一需求下的策略对照：只读复用成绩单口径 */
export function getPlanComparison(planId) {
  return request({ url: '/vpp/control/plan/' + planId + '/comparison', method: 'get' })
}
