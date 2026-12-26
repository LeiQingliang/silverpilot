// The server and database use Beijing wall-clock values. Element Plus, however,
// reads Date through the user's local calendar fields, not its UTC timestamp.
const BEIJING_OFFSET_MS = 8 * 60 * 60 * 1000

export function isActivityDateDisabled(date, editing, now = new Date()) {
  return !editing && date.getTime() < activityDateShortcut(0, now).getTime()
}

export function getActivityDateError(value, editing, now = new Date()) {
  if (!value) return '请选择活动日期'
  const match = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value)
  if (!match) return '活动日期格式应为 YYYY-MM-DD'
  const [, year, month, day] = match.map(Number)
  const date = new Date(0)
  date.setFullYear(year, month - 1, day)
  date.setHours(0, 0, 0, 0)
  if (year < 1 || date.getFullYear() !== year || date.getMonth() !== month - 1 || date.getDate() !== day) {
    return '请输入有效的活动日期'
  }
  return isActivityDateDisabled(date, editing, now) ? '新增活动日期不能早于今天' : ''
}

export function activityDateShortcut(days, now = new Date()) {
  const today = new Date(now.getTime() + BEIJING_OFFSET_MS)
  return new Date(today.getUTCFullYear(), today.getUTCMonth(), today.getUTCDate() + days)
}

function activityInstant(date, time) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || getActivityDateError(date, true)) return NaN
  if (!/^(?:[01]\d|2[0-3]):[0-5]\d(?::[0-5]\d)?$/.test(time)) return NaN
  return Date.parse(`${date}T${time}+08:00`)
}

export function activityAvailability(row, now = Date.now()) {
  if (row.state === 0) return '活动已取消'
  if (row.state === 3) return '活动已结束'
  const start = activityInstant(row.activityDate, row.startTime)
  const end = activityInstant(row.activityDate, row.endTime)
  if (!Number.isFinite(start) || !Number.isFinite(end) || end <= start) return '时间待确认'
  if (now >= end) return '活动已结束'
  if (row.state !== 1 || now >= start) return '报名截止'
  if (row.limitNum > 0 && row.signNum >= row.limitNum) return '名额已满'
  return '开放报名'
}

export function canCancelRegistration(row, now = Date.now()) {
  return row.myState === '报名成功' && row.aState === '未开始'
    && now < activityInstant(row.activityDate, row.startTime)
}
