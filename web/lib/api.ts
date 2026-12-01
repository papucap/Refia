// lib/api.ts – čtecí vrstva webového portálu (PostgREST + RPC)
import { supabase } from './supabase'

// ---------- Typy -------------------------------------------------------
export type MatchStatus = 'planned' | 'live' | 'finished'
export type EventType = 'goal' | 'yellow' | 'red' | 'sub' | 'injury' | 'var' | 'note'

export interface MatchListItem {
  id: string
  venue: string | null
  scheduled_at: string | null
  started_at: string | null
  ended_at: string | null
  status: MatchStatus
  home_score: number
  away_score: number
  half_minutes: number
  sync_version: number
  competition: { name: string; season: string | null } | null
  home_team: { name: string } | null
  away_team: { name: string } | null
}

export interface MatchRow {
  id: string
  referee_id: string
  competition_id: string | null
  home_team_id: string | null
  away_team_id: string | null
  venue: string | null
  scheduled_at: string | null
  started_at: string | null
  ended_at: string | null
  half_minutes: number
  extra_time_json: unknown | null
  home_score: number
  away_score: number
  status: MatchStatus
  sync_version: number
}

export interface MatchEvent {
  id: string
  match_id: string
  type: EventType
  team_side: 'home' | 'away' | null
  player_number: number | null
  match_minute: number
  stoppage_second: number
  created_at: string
  deleted_at: string | null
}

export interface MatchPeriod {
  id: string
  match_id: string
  period_no: number
  started_at: string | null
  ended_at: string | null
  added_time_sec: number
}

export interface PhysicalMetrics {
  id: string
  match_id: string
  distance_m: number | null
  avg_hr: number | null
  max_hr: number | null
  sprints: number | null
  calories: number | null
  gps_track_json: unknown | null
}

export interface MatchDetail {
  match: MatchRow
  competition: { id: string; name: string; season: string | null } | null
  home_team: { id: string; name: string } | null
  away_team: { id: string; name: string } | null
  events: MatchEvent[]            // jen neodstraněné, chronologicky
  periods: MatchPeriod[]
  physical_metrics: PhysicalMetrics | null
}

export interface StatsOverview {
  matches_count: number
  total_km: number
  avg_hr: number | null
  yellow_cards: number
  red_cards: number
  total_cards: number
  goals: number
}

export interface CardBucket {
  bucket: string
  from: number
  to: number | null
  yellow: number
  red: number
}

export interface StatsCards {
  buckets: CardBucket[]
  halves: {
    first: { yellow: number; red: number }
    second: { yellow: number; red: number }
  }
}

export interface DashboardStats {
  overview: StatsOverview
  cards: StatsCards | null        // null = plán free (premium_required)
  premiumRequired: boolean
}

// ---------- Chyby ------------------------------------------------------
export class ApiError extends Error {
  code?: string
  details?: string | null
  constructor(message: string, code?: string, details?: string | null) {
    super(message)
    this.name = 'ApiError'
    this.code = code
    this.details = details
  }
}

type PgError = { message: string; code?: string; details?: string | null } | null

function fail(error: NonNullable<PgError>): never {
  throw new ApiError(error.message, error.code, error.details)
}

// ---------- Funkce -----------------------------------------------------

/** Seznam zápasů přihlášeného rozhodčího, od nejnovějších. RLS vrací jen jeho zápasy. */
export async function getMatchesList(opts: { limit?: number; status?: MatchStatus } = {}): Promise<MatchListItem[]> {
  let q = supabase
    .from('matches')
    .select(
      `id, venue, scheduled_at, started_at, ended_at, status, home_score, away_score,
       half_minutes, sync_version,
       competition:competitions(name, season),
       home_team:teams!home_team_id(name),
       away_team:teams!away_team_id(name)`
    )
    .order('scheduled_at', { ascending: false, nullsFirst: false })
    .limit(opts.limit ?? 100)

  if (opts.status) q = q.eq('status', opts.status)

  const { data, error } = await q
  if (error) fail(error)
  return (data ?? []) as unknown as MatchListItem[]
}

/** Detail zápasu (časová osa, periody, fyzické metriky). Vrací null, když zápas není váš. */
export async function getMatchDetail(matchId: string): Promise<MatchDetail | null> {
  const { data, error } = await supabase.rpc('get_match_detail', { p_match_id: matchId })
  if (error) fail(error)
  return (data as MatchDetail | null) ?? null
}

/** Dashboard: souhrn + karty. Při plánu free vrací cards = null a premiumRequired = true. */
export async function getDashboardStats(): Promise<DashboardStats> {
  const [overviewRes, cardsRes] = await Promise.all([
    supabase.rpc('stats_overview'),
    supabase.rpc('stats_cards'),
  ])

  if (overviewRes.error) fail(overviewRes.error)

  let cards: StatsCards | null = null
  let premiumRequired = false
  if (cardsRes.error) {
    if (cardsRes.error.message.includes('premium_required')) premiumRequired = true
    else fail(cardsRes.error)
  } else {
    cards = cardsRes.data as StatsCards
  }

  return { overview: overviewRes.data as StatsOverview, cards, premiumRequired }
}