/**
 * 可调能力申报文案：按户号资源类型区分称呼。
 * LOAD 负荷 → 最大/最小负荷
 * PV 电源 → 最大/最小出力
 * STORAGE 储能 / CHARGE 聚合 → 最大/最小功率
 */
export function flexBoundTerms(resourceType) {
  const t = String(resourceType || 'LOAD').trim().toUpperCase()
  if (t === 'LOAD') {
    return {
      max: '最大负荷',
      min: '最小负荷',
      noun: '负荷',
      allocTitle: '按时段分配负荷',
      hintCmp: '最小负荷不能大于最大负荷',
      pageDesc: '按 15 分钟点申报各时段最大负荷与最小负荷；上方图表只读预览。确认后保存草稿并提交。'
    }
  }
  if (t === 'PV') {
    return {
      max: '最大出力',
      min: '最小出力',
      noun: '出力',
      allocTitle: '按时段分配出力',
      hintCmp: '最小出力不能大于最大出力',
      pageDesc: '按 15 分钟点申报各时段最大出力与最小出力；上方图表只读预览。确认后保存草稿并提交。'
    }
  }
  // STORAGE / CHARGE / 其他
  return {
    max: '最大功率',
    min: '最小功率',
    noun: '功率',
    allocTitle: '按时段分配功率',
    hintCmp: '最小功率不能大于最大功率',
    pageDesc: '按 15 分钟点申报各时段最大功率与最小功率；上方图表只读预览。确认后保存草稿并提交。'
  }
}
