const pad = (n: number) => String(n).padStart(2, '0')

/** Local yyyy-mm-dd (toISOString shifts to UTC and can land on the previous day). */
export const isoDate = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`

export const todayIso = () => isoDate(new Date())
