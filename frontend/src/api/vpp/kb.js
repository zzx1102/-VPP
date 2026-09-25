/** VPP API - knowledge base, service assistant chat, rule advice */
import request from '@/utils/request'

export function listKb(query) {
  return request({ url: '/vpp/kb/list', method: 'get', params: query })
}

export function getKb(id) {
  return request({ url: '/vpp/kb/' + id, method: 'get' })
}

export function addKb(data) {
  return request({ url: '/vpp/kb', method: 'post', data })
}

export function updateKb(data) {
  return request({ url: '/vpp/kb', method: 'put', data })
}

export function delKb(id) {
  return request({ url: '/vpp/kb/' + id, method: 'delete' })
}

export function adviseDemand(demandId) {
  return request({ url: '/vpp/kb/advise/' + demandId, method: 'get' })
}

/** 服务助手运维问答（DeepSeek，可超时较长） */
export function chatAssistant(message) {
  return request({ url: '/vpp/kb/chat', method: 'post', data: { message }, timeout: 120000 })
}

/** DeepSeek 起草调控方案草稿 */
export function draftScheme(message) {
  return request({ url: '/vpp/kb/scheme/draft', method: 'post', data: { message }, timeout: 120000 })
}

/** 确认草稿入库方案库 */
export function confirmScheme(draft) {
  return request({ url: '/vpp/kb/scheme/confirm', method: 'post', data: draft })
}
