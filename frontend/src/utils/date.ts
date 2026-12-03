type DateFormat = { seconds?: boolean; shortDate?: boolean; dateOnly?: boolean }

export function formatDateTime(value: string | null | undefined, format: DateFormat = {}) {
  if (!value) return ''
  const date = new Date(value)
  const pad = (part: number) => String(part).padStart(2, '0')
  const day = format.shortDate
    ? `${date.getMonth() + 1}-${date.getDate()}`
    : `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
  if (format.dateOnly) return day
  return `${day} ${pad(date.getHours())}:${pad(date.getMinutes())}${format.seconds ? `:${pad(date.getSeconds())}` : ''}`
}

export function formatRelativeTime(value: string | null | undefined, format: DateFormat = {}, now = Date.now()) {
  if (!value) return ''
  const elapsed = now - new Date(value).getTime()
  if (elapsed < 0) return formatDateTime(value)
  if (elapsed < 60_000) return '刚刚'
  if (elapsed < 3_600_000) return `${Math.floor(elapsed / 60_000)}分钟前`
  if (elapsed < 86_400_000) return `${Math.floor(elapsed / 3_600_000)}小时前`
  return formatDateTime(value, format)
}
