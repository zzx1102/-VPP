/** VPP API - Ԥ�� vs �ٷ���۶Ա� */
import request from '@/utils/request'

export function getPriceCurve(query) {
  return request({ url: '/vpp/price/curve', method: 'get', params: query })
}

export function refreshPriceDay(query) {
  return request({ url: '/vpp/price/refresh', method: 'post', params: query })
}
