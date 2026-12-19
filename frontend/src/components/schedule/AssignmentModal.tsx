import { useState } from 'react'
import type { AssignmentResponse } from '../../api/types'
import { useEscape } from '../../ui/useEscape'

interface Props {
  employeeName: string
  date: string
  existing: AssignmentResponse | null
  hasPrev: boolean
  hasNext: boolean
  onNavPrev: () => void
  onNavNext: () => void
  onConfirm: (startTime: string, endTime: string, breakStart: string | null, breakEnd: string | null) => void
  onDelete: () => void
  onCancel: () => void
}

function formatDateLabel(dateStr: string) {
  const d = new Date(dateStr + 'T00:00:00')
  return d.toLocaleDateString('pt-PT', { weekday: 'long', day: 'numeric', month: 'long' })
}

export default function AssignmentModal({
  employeeName, date, existing,
  hasPrev, hasNext, onNavPrev, onNavNext,
  onConfirm, onDelete, onCancel,
}: Props) {
  useEscape(onCancel)
  const [startTime,  setStartTime]  = useState(existing?.startTime  ?? '09:00')
  const [endTime,    setEndTime]    = useState(existing?.endTime    ?? '17:00')
  const [breakStart, setBreakStart] = useState(existing?.breakStart ?? '')
  const [breakEnd,   setBreakEnd]   = useState(existing?.breakEnd   ?? '')
  const [error,      setError]      = useState<string | null>(null)

  const validate = (): boolean => {
    setError(null)
    if (startTime >= endTime) {
      setError('Hora de início deve ser antes do fim.')
      return false
    }
    if ((breakStart && !breakEnd) || (!breakStart && breakEnd)) {
      setError('Preencha ambos os campos de pausa ou nenhum.')
      return false
    }
    if (breakStart && breakEnd && breakStart >= breakEnd) {
      setError('Início da pausa deve ser antes do fim.')
      return false
    }
    return true
  }

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    if (validate()) onConfirm(startTime, endTime, breakStart || null, breakEnd || null)
  }

  return (
    <>
      <div className="fixed inset-0 bg-black/20 z-40" onClick={onCancel} aria-hidden="true" />
      <div className="fixed inset-0 z-50 flex items-center justify-center p-4">
        <div role="dialog" aria-modal="true" aria-label={`Turno de ${employeeName}`} className="bg-white rounded-lg shadow-xl w-full max-w-xs">

          {/* Header with employee navigation */}
          <div className="px-4 py-3 border-b border-rule flex items-center gap-2">
            <button
              type="button"
              onClick={onNavPrev}
              disabled={!hasPrev}
              className="w-7 h-7 flex items-center justify-center rounded hover:bg-black/5 text-ink-soft disabled:opacity-30 disabled:cursor-not-allowed text-base leading-none"
              title="Funcionário anterior"
              aria-label="Funcionário anterior"
            >‹</button>

            <div className="flex-1 min-w-0 text-center">
              <div className="text-sm font-semibold text-ink truncate">{employeeName}</div>
              <div className="text-xs text-ink-soft capitalize">{formatDateLabel(date)}</div>
            </div>

            <button
              type="button"
              onClick={onNavNext}
              disabled={!hasNext}
              className="w-7 h-7 flex items-center justify-center rounded hover:bg-black/5 text-ink-soft disabled:opacity-30 disabled:cursor-not-allowed text-base leading-none"
              title="Funcionário seguinte"
              aria-label="Funcionário seguinte"
            >›</button>
          </div>

          <form onSubmit={handleSubmit} className="px-5 py-4 flex flex-col gap-4">

            {/* Time fields */}
            <div className="grid grid-cols-2 gap-3">
              <div>
                <label htmlFor="shift-15" className="block text-xs font-medium text-ink-soft mb-1">Início</label>
                <input id="shift-15"
                  type="time" value={startTime} onChange={e => setStartTime(e.target.value)} required
                  className="w-full border border-rule rounded px-2 py-1.5 text-sm focus:border-brand"
                />
              </div>
              <div>
                <label htmlFor="shift-16" className="block text-xs font-medium text-ink-soft mb-1">Fim</label>
                <input id="shift-16"
                  type="time" value={endTime} onChange={e => setEndTime(e.target.value)} required
                  className="w-full border border-rule rounded px-2 py-1.5 text-sm focus:border-brand"
                />
              </div>
              <div>
                <label htmlFor="shift-17" className="block text-xs font-medium text-ink-soft mb-1">Início pausa</label>
                <input id="shift-17"
                  type="time" value={breakStart} onChange={e => setBreakStart(e.target.value)}
                  className="w-full border border-rule rounded px-2 py-1.5 text-sm focus:border-brand"
                />
              </div>
              <div>
                <label htmlFor="shift-18" className="block text-xs font-medium text-ink-soft mb-1">Fim pausa</label>
                <input id="shift-18"
                  type="time" value={breakEnd} onChange={e => setBreakEnd(e.target.value)}
                  className="w-full border border-rule rounded px-2 py-1.5 text-sm focus:border-brand"
                />
              </div>
            </div>

            {error && (
              <p className="text-xs text-red-600 bg-red-50 border border-red-200 rounded px-3 py-2">{error}</p>
            )}

            <div className="flex gap-2">
              <button type="submit"
                className="flex-1 btn-primary">
                Guardar
              </button>
              <button type="button" onClick={onCancel}
                className="flex-1 border border-rule text-ink text-sm font-medium py-2 rounded hover:bg-paper">
                Cancelar
              </button>
            </div>

            {existing && (
              <button type="button" onClick={onDelete}
                className="w-full btn-danger-quiet border border-red-200">
                Remover turno
              </button>
            )}
          </form>
        </div>
      </div>
    </>
  )
}
