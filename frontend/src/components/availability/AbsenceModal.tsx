import { useState } from 'react'
import type { AbsenceResponse, AbsenceType, EmployeeDto } from '../../api/types'
import { ABSENCE_META, ABSENCE_TYPES } from '../../ui/absence'
import { useEscape } from '../../ui/useEscape'

interface Props {
  /** People to choose from when no employee is fixed (opened from the "Adicionar ausência" button). */
  employees: EmployeeDto[]
  /** Fixed person (opened from a calendar cell or an existing absence). */
  employee: EmployeeDto | null
  /** The absence being edited; null for a new one. */
  initial: AbsenceResponse | null
  defaultStart: string
  defaultEnd: string
  onSave: (employeeId: number, startDate: string, endDate: string, type: AbsenceType, note: string | null) => Promise<void>
  onDelete?: () => Promise<void>
  onCancel: () => void
}

const input = 'w-full border border-rule rounded px-2 py-1.5 text-sm focus:border-brand'

/** New or existing absence (decision 041: a click on an absence edits it; delete is inside). */
export default function AbsenceModal({ employees, employee, initial, defaultStart, defaultEnd, onSave, onDelete, onCancel }: Props) {
  const [employeeId, setEmployeeId] = useState<number | ''>(employee?.id ?? initial?.employee.id ?? '')
  const [startDate, setStartDate] = useState(initial?.startDate ?? defaultStart)
  const [endDate, setEndDate]     = useState(initial?.endDate ?? defaultEnd)
  const [type, setType]           = useState<AbsenceType>(initial?.type ?? 'FERIAS')
  const [note, setNote]           = useState(initial?.note ?? '')
  const [busy, setBusy]           = useState(false)
  const [error, setError]         = useState<string | null>(null)
  const [confirmDelete, setConfirmDelete] = useState(false)
  useEscape(onCancel)

  const fixed = employee ?? initial?.employee ?? null
  const editing = initial !== null

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    if (employeeId === '') { setError('Escolha a pessoa.'); return }
    if (endDate < startDate) { setError('A data "Até" não pode ser antes de "De".'); return }
    setBusy(true); setError(null)
    try {
      await onSave(employeeId, startDate, endDate, type, note.trim() || null)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Não foi possível guardar.')
      setBusy(false)
    }
  }

  const handleDelete = async () => {
    if (!onDelete) return
    setBusy(true); setError(null)
    try {
      await onDelete()
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Não foi possível remover.')
      setBusy(false)
    }
  }

  return (
    <div className="fixed inset-0 bg-black/30 flex items-center justify-center z-50" onClick={onCancel}>
      <div role="dialog" aria-modal="true" aria-labelledby="absence-title"
        className="bg-white rounded-lg shadow-xl w-full max-w-sm p-6" onClick={e => e.stopPropagation()}>
        <h2 id="absence-title" className="text-base font-semibold text-ink mb-1">
          {editing ? 'Editar ausência' : 'Nova ausência'}
        </h2>
        {fixed && <p className="text-sm text-ink-soft mb-4">{fixed.name}</p>}

        <form onSubmit={handleSubmit} className="flex flex-col gap-3">
          {!fixed && (
            <div>
              <label htmlFor="abs-emp" className="block text-xs font-medium text-ink-soft mb-1">Pessoa</label>
              <select id="abs-emp" value={employeeId} autoFocus
                onChange={e => setEmployeeId(e.target.value ? Number(e.target.value) : '')} className={input}>
                <option value="">Escolher…</option>
                {employees.map(emp => <option key={emp.id} value={emp.id}>{emp.name}</option>)}
              </select>
            </div>
          )}
          <div className="flex gap-3">
            <div className="flex-1">
              <label htmlFor="abs-from" className="block text-xs font-medium text-ink-soft mb-1">De</label>
              <input id="abs-from" type="date" value={startDate} required
                onChange={e => setStartDate(e.target.value)} className={input} />
            </div>
            <div className="flex-1">
              <label htmlFor="abs-to" className="block text-xs font-medium text-ink-soft mb-1">Até</label>
              <input id="abs-to" type="date" value={endDate} min={startDate} required
                onChange={e => setEndDate(e.target.value)} className={input} />
            </div>
          </div>

          <div>
            <label htmlFor="abs-type" className="block text-xs font-medium text-ink-soft mb-1">Tipo</label>
            <select id="abs-type" value={type} onChange={e => setType(e.target.value as AbsenceType)} className={input}>
              {ABSENCE_TYPES.map(t => <option key={t} value={t}>{ABSENCE_META[t].label}</option>)}
            </select>
          </div>

          <div>
            <label htmlFor="abs-note" className="block text-xs font-medium text-ink-soft mb-1">Nota (opcional)</label>
            <input id="abs-note" type="text" value={note} autoComplete="off"
              onChange={e => setNote(e.target.value)} placeholder="Ex.: consulta às 10h…" className={input} />
          </div>

          {error && <p role="alert" className="text-xs text-red-700">{error}</p>}

          {confirmDelete ? (
            <div className="flex flex-col gap-2 pt-1 border-t border-rule">
              <p className="text-sm text-ink pt-2">Remover esta ausência? Não pode ser desfeito.</p>
              <div className="flex gap-2">
                <button type="button" disabled={busy} onClick={handleDelete}
                  className="flex-1 bg-red-600 text-white text-sm font-medium py-2 rounded hover:bg-red-700 disabled:opacity-50">
                  Remover
                </button>
                <button type="button" onClick={() => setConfirmDelete(false)}
                  className="flex-1 border border-rule text-ink text-sm font-medium py-2 rounded hover:bg-paper">
                  Manter
                </button>
              </div>
            </div>
          ) : (
            <div className="flex gap-2 pt-1">
              <button type="submit" disabled={busy}
                className="flex-1 bg-brand text-white text-sm font-medium py-2 rounded hover:bg-brand-dark disabled:opacity-50">
                {busy ? 'A guardar…' : 'Guardar'}
              </button>
              <button type="button" onClick={onCancel}
                className="flex-1 border border-rule text-ink text-sm font-medium py-2 rounded hover:bg-paper">
                Cancelar
              </button>
            </div>
          )}
          {editing && onDelete && !confirmDelete && (
            <button type="button" onClick={() => setConfirmDelete(true)}
              className="self-start text-sm text-red-700 hover:underline">
              Remover ausência
            </button>
          )}
        </form>
      </div>
    </div>
  )
}
