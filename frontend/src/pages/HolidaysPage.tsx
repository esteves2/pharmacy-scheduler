import { useState, useEffect } from 'react'
import { holidayApi } from '../api/client'
import type { HolidayResponse } from '../api/types'
import { useEscape } from '../ui/useEscape'

const CURRENT_YEAR = new Date().getFullYear()

function formatDate(dateStr: string) {
  return new Date(dateStr + 'T00:00:00').toLocaleDateString('pt-PT', {
    weekday: 'long', day: 'numeric', month: 'long',
  })
}

const input = 'border border-rule rounded-md px-2.5 h-9 text-base bg-white focus:border-brand'

/** Opening mode of a holiday (decision 043). */
function ModeChoice({ closed, onChange, name }: { closed: boolean; onChange: (closed: boolean) => void; name: string }) {
  const option = (value: boolean, title: string, hint: string) => (
    <label className={`flex-1 flex items-start gap-2.5 px-3 py-2.5 rounded-md border cursor-pointer
      ${closed === value ? 'border-brand bg-brand-faint' : 'border-rule bg-white hover:border-brand/40'}`}>
      <input type="radio" name={name} checked={closed === value} onChange={() => onChange(value)}
        className="mt-1 accent-brand" />
      <span>
        <span className="block text-base font-medium text-ink">{title}</span>
        <span className="block text-sm text-ink-soft">{hint}</span>
      </span>
    </label>
  )
  return (
    <fieldset className="flex gap-2">
      <legend className="sr-only">Como funciona a farmácia neste dia</legend>
      {option(false, 'Aberta, horário reduzido', 'Horário de domingo, 08h às 20h, com equipa reduzida')}
      {option(true, 'Fechada', 'Ninguém trabalha; o dia conta como pago')}
    </fieldset>
  )
}

interface FormProps {
  initial: { date: string; name: string; closed: boolean }
  submitLabel: string
  onSubmit: (v: { date: string; name: string; closed: boolean }) => Promise<void>
  onCancel: () => void
  onDelete?: () => void
  formId: string
}

function HolidayForm({ initial, submitLabel, onSubmit, onCancel, onDelete, formId }: FormProps) {
  const [date, setDate] = useState(initial.date)
  const [name, setName] = useState(initial.name)
  const [closed, setClosed] = useState(initial.closed)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const submit = async (e: React.FormEvent) => {
    e.preventDefault()
    setSaving(true); setError(null)
    try { await onSubmit({ date, name: name.trim(), closed }) }
    catch (err) { setError(err instanceof Error ? err.message : 'Não foi possível guardar.'); setSaving(false) }
  }

  return (
    <form onSubmit={submit} className="flex flex-col gap-3 px-5 py-4 bg-paper border-y border-rule">
      <div className="flex gap-2">
        <label className="sr-only" htmlFor={`${formId}-date`}>Data</label>
        <input id={`${formId}-date`} type="date" value={date} onChange={e => setDate(e.target.value)} required className={input} />
        <label className="sr-only" htmlFor={`${formId}-name`}>Nome</label>
        <input id={`${formId}-name`} type="text" value={name} onChange={e => setName(e.target.value)}
          placeholder="Nome do feriado" required autoComplete="off" className={`${input} flex-1`} />
      </div>
      <ModeChoice closed={closed} onChange={setClosed} name={`${formId}-mode`} />
      {error && <p role="alert" className="text-sm text-red-700">{error}</p>}
      <div className="flex items-center gap-2">
        <button type="submit" disabled={saving} className="btn-primary">{saving ? 'A guardar…' : submitLabel}</button>
        <button type="button" onClick={onCancel} className="btn-secondary">Cancelar</button>
        {onDelete && <button type="button" onClick={onDelete} className="btn-danger-quiet ml-auto">Remover feriado</button>}
      </div>
    </form>
  )
}

export default function HolidaysPage() {
  const [year, setYear] = useState(CURRENT_YEAR)
  const [holidays, setHolidays] = useState<HolidayResponse[]>([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [adding, setAdding] = useState(false)
  const [editingId, setEditingId] = useState<number | null>(null)
  const [deleteTarget, setDeleteTarget] = useState<HolidayResponse | null>(null)
  useEscape(() => { setDeleteTarget(null); setEditingId(null); setAdding(false) })

  const load = (y: number) => {
    setLoading(true)
    setError(null)
    holidayApi.list(y)
      .then(setHolidays)
      .catch(e => setError(e instanceof Error ? e.message : 'Erro desconhecido'))
      .finally(() => setLoading(false))
  }

  useEffect(() => { load(year) }, [year])

  const sortIn = (list: HolidayResponse[]) => [...list].sort((a, b) => a.date.localeCompare(b.date))

  const handleDelete = async () => {
    if (!deleteTarget) return
    try {
      await holidayApi.delete(deleteTarget.id)
      setHolidays(prev => prev.filter(h => h.id !== deleteTarget.id))
      setDeleteTarget(null)
      setEditingId(null)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Erro desconhecido')
    }
  }

  return (
    <div className="px-6 py-6 max-w-3xl mx-auto">
      <div className="flex items-center justify-between mb-2">
        <div className="flex items-center gap-2">
          <button onClick={() => setYear(y => y - 1)} aria-label="Ano anterior" className="icon-btn">‹</button>
          <h1 className="text-xl font-semibold text-ink w-16 text-center">{year}</h1>
          <button onClick={() => setYear(y => y + 1)} aria-label="Ano seguinte" className="icon-btn">›</button>
        </div>
        {!adding && (
          <button onClick={() => { setAdding(true); setEditingId(null) }} className="btn-secondary">Adicionar feriado</button>
        )}
      </div>
      <p className="text-sm text-ink-soft mb-5">
        Clique num feriado para o editar. Em cada um escolha se a farmácia abre com horário de domingo ou fecha.
      </p>

      {error && (
        <p role="alert" className="text-sm text-red-700 mb-4 bg-red-50 border border-red-200 rounded px-3 py-2">{error}</p>
      )}

      {loading ? (
        <p className="text-sm text-ink-soft">A carregar…</p>
      ) : (
        <div className="sheet overflow-hidden">
          {adding && (
            <HolidayForm formId="new" submitLabel="Adicionar"
              initial={{ date: `${year}-01-01`, name: '', closed: false }}
              onSubmit={async v => {
                const created = await holidayApi.create(v)
                setHolidays(prev => sortIn([...prev, created]))
                setAdding(false)
              }}
              onCancel={() => setAdding(false)} />
          )}
          {holidays.length === 0 && !adding && (
            <p className="text-base text-ink-soft px-6 py-8 text-center">Sem feriados neste ano. Use "Adicionar feriado" para criar um.</p>
          )}
          {holidays.map((h, i) => (
            <div key={h.id} className={i > 0 ? 'border-t border-rule' : ''}>
              {editingId === h.id ? (
                <HolidayForm formId={`h${h.id}`} submitLabel="Guardar"
                  initial={{ date: h.date, name: h.name, closed: h.closed }}
                  onSubmit={async v => {
                    const updated = await holidayApi.update(h.id, v)
                    setHolidays(prev => sortIn(prev.map(x => x.id === h.id ? updated : x)))
                    setEditingId(null)
                  }}
                  onCancel={() => setEditingId(null)}
                  onDelete={() => setDeleteTarget(h)} />
              ) : (
                <button type="button" onClick={() => { setEditingId(h.id); setAdding(false) }}
                  aria-label={`Editar ${h.name}`}
                  className="w-full flex items-center justify-between gap-4 px-5 py-3.5 text-left hover:bg-brand-faint">
                  <span>
                    <span className="block text-md font-medium text-ink">{h.name}</span>
                    <span className="block text-sm text-ink-soft first-letter:uppercase">{formatDate(h.date)}</span>
                  </span>
                  {h.closed ? (
                    <span className="shrink-0 text-sm font-medium px-2.5 py-1 rounded-full bg-ink text-white">Fechada</span>
                  ) : (
                    <span className="shrink-0 text-sm text-ink-soft">Horário de domingo</span>
                  )}
                </button>
              )}
            </div>
          ))}
        </div>
      )}

      {deleteTarget && (
        <div className="fixed inset-0 bg-black/30 flex items-center justify-center z-50"
          onClick={() => setDeleteTarget(null)}>
          <div role="dialog" aria-modal="true" className="bg-white rounded-lg p-6 w-80 flex flex-col gap-4"
            onClick={e => e.stopPropagation()}>
            <div>
              <p className="text-base font-semibold text-ink mb-1">Remover feriado?</p>
              <p className="text-sm text-ink-soft">{deleteTarget.name}, {formatDate(deleteTarget.date)}</p>
            </div>
            <div className="flex gap-2 justify-end">
              <button onClick={() => setDeleteTarget(null)} className="btn-secondary">Cancelar</button>
              <button onClick={handleDelete} className="btn-danger">Remover</button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
