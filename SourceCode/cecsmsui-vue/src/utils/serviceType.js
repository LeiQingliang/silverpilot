// Never carry edit IDs, tree rows or booking fields into a new category.
export function serviceTypeDraft(row, parentId) {
  return {
    id: row?.id ?? -1,
    leaderId: row?.leaderId ?? parentId,
    serviceName: row?.serviceName ?? '',
    state: row?.state ?? 1,
    image: row?.image ?? ''
  }
}

export function serviceTypeRequest(form) {
  const serviceName = form.serviceName.trim()
  if (!serviceName || serviceName.length > 100) throw new Error('服务类型名称需为1至100个字符')
  const creating = form.id === -1
  if (!creating && (!Number.isInteger(form.id) || form.id < 1)) throw new Error('请重新打开要编辑的类别')
  const data = { serviceName, state: form.state }
  if (!creating) data.id = form.id
  if (form.leaderId != null) data.leaderId = form.leaderId
  if (form.image) data.image = form.image
  return { creating, data }
}
