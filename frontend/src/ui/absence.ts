import type { AbsenceType } from '../api/types'

/**
 * One colour per absence type, used on every page (decision 041). Férias is blue, so green only
 * ever means the brand, "Disponível" or "Publicada". Text colours keep 4.5:1 on their tint, and
 * white text keeps 4.5:1 on the solid bars.
 */
export interface AbsenceMeta {
  label: string
  /** Solid fill with readable text, for calendar bars. */
  bar: string
  /** Tinted cell background. */
  tint: string
  /** Text on the tint. */
  text: string
  /** Small legend / status dot. */
  dot: string
}

export const ABSENCE_META: Record<AbsenceType, AbsenceMeta> = {
  FERIAS:    { label: 'Férias',      bar: 'bg-sky-700 text-white',      tint: 'bg-sky-50',    text: 'text-sky-800',    dot: 'bg-sky-600' },
  SICK:      { label: 'Doença',      bar: 'bg-red-600 text-white',      tint: 'bg-red-50',    text: 'text-red-800',    dot: 'bg-red-600' },
  MATERNITY: { label: 'Maternidade', bar: 'bg-pink-600 text-white',     tint: 'bg-pink-50',   text: 'text-pink-800',   dot: 'bg-pink-600' },
  FOLGA:     { label: 'Folga',       bar: 'bg-slate-500 text-white',    tint: 'bg-slate-100', text: 'text-slate-700',  dot: 'bg-slate-500' },
  BIRTHDAY:  { label: 'Aniversário', bar: 'bg-amber-400 text-amber-950', tint: 'bg-amber-50', text: 'text-amber-800',  dot: 'bg-amber-500' },
  TRAINING:  { label: 'Formação',    bar: 'bg-indigo-600 text-white',   tint: 'bg-indigo-50', text: 'text-indigo-800', dot: 'bg-indigo-600' },
  OTHER:     { label: 'Ausência',    bar: 'bg-orange-700 text-white',   tint: 'bg-orange-50', text: 'text-orange-800', dot: 'bg-orange-600' },
}

export const ABSENCE_TYPES = Object.keys(ABSENCE_META) as AbsenceType[]

/** Holidays: one tint and text colour everywhere. */
export const HOLIDAY_TINT = 'bg-orange-50'
export const HOLIDAY_TEXT = 'text-orange-800'
