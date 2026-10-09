/** VPP API - forecast vs Shanxi 96pt actual */
import request from '@/utils/request'

export function getPriceCurve(query) {
  return request({ url: '/vpp/price/curve', method: 'get', params: query, timeout: 60000 })
}

export function refreshPriceDay(query) {
  return request({ url: '/vpp/price/refresh', method: 'post', params: query, timeout: 120000 })
}

export function reviewPriceDay(query) {
  return request({ url: '/vpp/price/review', method: 'post', params: query, timeout: 120000 })
}

export function chatPriceReview(data) {
  return request({ url: '/vpp/price/chat', method: 'post', data, timeout: 120000 })
}

export function archivePriceReview(query) {
  return request({ url: '/vpp/price/archive-kb', method: 'post', params: query, timeout: 60000 })
}
