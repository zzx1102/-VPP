/** VPP API - 负荷曲线（单日/对比/生成 SIM） */
import request from '@/utils/request'

export function getDailyLoad(query) {
  return request({ url: '/vpp/load/daily', method: 'get', params: query })
}

export function getCompareLoad(query) {
  return request({ url: '/vpp/load/compare', method: 'get', params: query })
}

export function generateLoad(query) {
  return request({ url: '/vpp/load/generate', method: 'post', params: query })
}
