/** VPP API - 演示数据初始化 */
import request from '@/utils/request'

export function initDemo(tradeDate) {
  return request({
    url: '/vpp/demo/init',
    method: 'post',
    params: tradeDate ? { tradeDate } : {}
  })
}
