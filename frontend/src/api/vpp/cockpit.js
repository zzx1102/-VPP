/** VPP API - 驾驶舱汇总 */
import request from '@/utils/request'

export function getCockpitSummary() {
  return request({ url: '/vpp/cockpit/summary', method: 'get' })
}
