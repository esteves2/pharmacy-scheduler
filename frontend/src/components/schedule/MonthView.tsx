import { useEffect, useState } from 'react'
import { absenceApi, holidayApi } from '../../api/client'
import type { AbsenceResponse, HolidayResponse, WeekSummaryResponse, WeekStatus } from '../../api/types'
import { ABSENCE_META, HOLIDAY_TEXT } from '../../ui/absence'
import { isoDate, todayIso } from '../../ui/dates'

const MONTH_NAMES = [
  'Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho',
  'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro',
]

const DAY_HEADERS = ['Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb', 'Dom']
const MAX_NAMES = 3

function StatusBadge({ status }: { status: WeekStatus | null }) {
  if (!status) return (
    <span className="text-xs text-ink-soft bg-gray-100 px-2.5 py-1 rounded-full font-medium">Não gerada</span>
  )
  if (status === 'DRAFT') return (
    <span className="text-xs text-amber-800 bg-amber-100 px-2.5 py-1 rounded-full font-medium">Rascunho</span>
  )
  return (
    <span className="text-xs text-brand-dark bg-brand-faint px-2.5 py-1 rounded-full font-medium">Publicada</span>
  )
}

function daysForWeek(weekStart: string): string[] {
  const monday = new Date(weekStart + 'T00:00:00')
  return Array.from({ length: 7 }, (_, i) => {
    const d = new Date(monday)
    d.setDate(monday.getDate() + i)
    return isoDate(d)
  })
}

const STATUS_WORD: Record<string, string> = { PUBLISHED: 'publicada', DRAFT: 'rascunho' }

interface Props {
  year: number
  month: number
  weekSummaries: WeekSummaryResponse[]
  loading: boolean
  error: string | null
  onMonthChange: (year: number, month: number) => void
  onWeekClick: (isoYear: number, isoWeek: number) => void
}

/**
 * Month overview: one row per week, each day showing its public holiday and who is away, so the
 * first screen answers "what's coming up" before opening a week (decision 041).
 */
export default function MonthView({
  year, month, weekSummaries, loading, error, onMonthChange, onWeekClick,
}: Props) {
  const prev = () => month === 1 ? onMonthChange(year - 1, 12) : onMonthChange(year, month - 1)
  const next = () => month === 12 ? onMonthChange(year + 1, 1) : onMonthChange(year, month + 1)

  const [holidays, setHolidays] = useState<Record<string, string>>({})
  const [absences, setAbsences] = useState<AbsenceResponse[]>([])
  const today = todayIso()

  useEffect(() => {
    if (weekSummaries.length === 0) return
    const first = weekSummaries[0].weekStart
    const lastDays = daysForWeek(weekSummaries[weekSummaries.length - 1].weekStart)
    const last = lastDays[6]
    const years = Array.from(new Set([Number(first.slice(0, 4)), Number(last.slice(0, 4))]))
    Promise.all(years.map(y => holidayApi.list(y)))
      .then(lists => {
        const map: Record<string, string> = {}
        lists.flat().forEach((h: HolidayResponse) => { map[h.date] = h.closed ? `${h.name}, fechada` : h.name })
        setHolidays(map)
      })
      .catch(() => setHolidays({}))
    absenceApi.list(first, last).then(setAbsences).catch(() => setAbsences([]))
  }, [weekSummaries])

  const awayOn = (date: string) =>
    absences.filter(a => a.startDate <= date && date <= a.endDate)

  return (
    <div className="p-6 flex flex-col h-full min-w-[720px]">
      <div className="flex items-center gap-3 mb-4">
        <button onClick={prev} aria-label="Mês anterior"
          className="w-9 h-9 flex items-center justify-center rounded-full hover:bg-black/5 text-ink-soft text-xl">
          ‹
        </button>
        <h1 className="text-xl font-semibold w-52 text-center text-ink">
          {MONTH_NAMES[month - 1]} {year}
        </h1>
        <button onClick={next} aria-label="Mês seguinte"
          className="w-9 h-9 flex items-center justify-center rounded-full hover:bg-black/5 text-ink-soft text-xl">
          ›
        </button>
      </div>

      {error && (
        <p role="alert" className="text-sm text-red-700 mb-4 bg-red-50 border border-red-200 rounded px-3 py-2">
          {error}
        </p>
      )}

      {loading ? (
        <p className="text-sm text-ink-soft">A carregar…</p>
      ) : (
        <div className="flex-1 rounded-lg border border-rule overflow-hidden bg-white flex flex-col">
          <div className="grid grid-cols-[44px_repeat(7,_minmax(0,_1fr))_112px] border-b border-rule bg-paper shrink-0">
            <div />
            {DAY_HEADERS.map(d => (
              <div key={d} className="py-2.5 text-center text-sm font-medium text-ink-soft">{d}</div>
            ))}
            <div />
          </div>

          {weekSummaries.map(w => {
            const days = daysForWeek(w.weekStart)
            const label = `Semana ${w.isoWeek}, ${STATUS_WORD[w.status ?? ''] ?? 'não gerada'}`
            return (
              <button
                key={`${w.isoYear}-${w.isoWeek}`}
                onClick={() => onWeekClick(w.isoYear, w.isoWeek)}
                aria-label={`Abrir ${label}`}
                className="flex-1 min-h-[88px] w-full grid grid-cols-[44px_repeat(7,_minmax(0,_1fr))_112px] items-stretch border-b border-rule last:border-b-0 hover:bg-brand-faint transition-colors text-left"
              >
                <span className="flex items-center justify-center text-xs font-medium text-ink-soft border-r border-rule">
                  S{w.isoWeek}
                </span>
                {days.map(date => {
                  const inMonth = Number(date.slice(5, 7)) === month
                  const isToday = date === today
                  const holiday = holidays[date]
                  const away = awayOn(date)
                  return (
                    <span key={date} className={`flex flex-col gap-1 px-2 py-2 min-w-0 ${holiday ? 'bg-orange-50/70' : ''}`}>
                      <span className={`text-sm w-7 h-7 inline-flex items-center justify-center rounded-full shrink-0
                        ${isToday ? 'bg-brand text-white font-semibold' : inMonth ? 'text-ink font-medium' : 'text-ink-soft'}`}>
                        {Number(date.slice(8, 10))}
                      </span>
                      {holiday && (
                        <span className={`text-xs font-medium leading-tight ${HOLIDAY_TEXT} line-clamp-2`} title={holiday}>{holiday}</span>
                      )}
                      {inMonth && away.slice(0, MAX_NAMES).map(a => (
                        <span key={a.id} className="flex items-center gap-1 text-xs text-ink min-w-0"
                          title={`${a.employee.name}: ${ABSENCE_META[a.type].label}`}>
                          <span className={`w-1.5 h-1.5 rounded-full shrink-0 ${ABSENCE_META[a.type].dot}`} aria-hidden="true" />
                          <span className="truncate">{a.employee.name}</span>
                        </span>
                      ))}
                      {inMonth && away.length > MAX_NAMES && (
                        <span className="text-xs text-ink-soft"
                          title={away.slice(MAX_NAMES).map(a => a.employee.name).join(', ')}>
                          +{away.length - MAX_NAMES} fora
                        </span>
                      )}
                    </span>
                  )
                })}
                <span className="flex items-center justify-end pr-4">
                  <StatusBadge status={w.status} />
                </span>
              </button>
            )
          })}
        </div>
      )}
    </div>
  )
}
