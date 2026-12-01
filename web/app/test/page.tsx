'use client'
// app/test/page.tsx – přehledná testovací stránka Refia (přihlášení, sync, zápasy, statistiky)
// Otevřete http://localhost:3000/test
import { useCallback, useEffect, useState, type ReactNode } from 'react'
import { supabase } from '@/lib/supabase'
import { signUp, signIn, signOut, getSessionAndProfile, activatePremiumDemo, type Profile } from '@/lib/auth'
import {
  getMatchesList, getMatchDetail, getDashboardStats,
  type MatchListItem, type MatchDetail, type DashboardStats, type EventType,
} from '@/lib/api'

// ---------- pomocné ----------------------------------------------------
type Ids = { match: string; ev1: string; ev2: string; ev3: string; device: string }
type SyncResult = {
  status: string; match_id: string; synced_events: number; synced_periods: number
  metrics_synced: boolean; device_synced: boolean; sync_version: number; synced_at: string
}
type Tab = 'dashboard' | 'matches' | 'sync'
type Notice = { kind: 'ok' | 'err'; text: string } | null

const makeIds = (): Ids => ({
  match: crypto.randomUUID(), ev1: crypto.randomUUID(), ev2: crypto.randomUUID(),
  ev3: crypto.randomUUID(), device: crypto.randomUUID(),
})

function buildPayload(ids: Ids) {
  const now = Date.now()
  const t = (min: number) => new Date(now - (110 - min) * 60000).toISOString()
  return {
    match: {
      id: ids.match, venue: 'Testovací hřiště', scheduled_at: t(0), started_at: t(0),
      ended_at: t(105), half_minutes: 45, home_score: 1, away_score: 0, status: 'finished',
    },
    events: [
      { id: ids.ev1, type: 'goal', team_side: 'home', player_number: 9, match_minute: 12, stoppage_second: 0, created_at: t(12) },
      { id: ids.ev2, type: 'yellow', team_side: 'home', player_number: 7, match_minute: 34, stoppage_second: 0, created_at: t(34) },
      { id: ids.ev3, type: 'yellow', team_side: 'away', player_number: 4, match_minute: 58, stoppage_second: 0, created_at: t(58), deleted_at: t(59) },
    ],
    periods: [
      { period_no: 1, started_at: t(0), ended_at: t(47), added_time_sec: 150 },
      { period_no: 2, started_at: t(62), ended_at: t(105), added_time_sec: 300 },
    ],
    physical_metrics: {
      distance_m: 10450, avg_hr: 148, max_hr: 183, sprints: 21, calories: 780,
      gps_track_json: [[50.1005, 14.435], [50.1007, 14.4354], [50.101, 14.4359]],
    },
    device: { id: ids.device, platform: 'wearos', device_name: 'Test Watch' },
  }
}

const EVENT_ICON: Record<EventType, string> = {
  goal: '⚽', yellow: '🟨', red: '🟥', sub: '🔄', injury: '🩹', var: '📺', note: '📝',
}
const EVENT_LABEL: Record<EventType, string> = {
  goal: 'Gól', yellow: 'Žlutá karta', red: 'Červená karta', sub: 'Střídání',
  injury: 'Zranění', var: 'VAR', note: 'Poznámka',
}
const STATUS_LABEL: Record<string, string> = { planned: 'Naplánováno', live: 'Živě', finished: 'Odehráno' }
const STATUS_STYLE: Record<string, string> = {
  planned: 'bg-gray-200 text-gray-800',
  live: 'bg-red-100 text-red-700',
  finished: 'bg-green-100 text-green-800',
}

const fmtDate = (s: string | null) =>
  s ? new Date(s).toLocaleString('cs-CZ', { dateStyle: 'medium', timeStyle: 'short' }) : '—'

function errText(e: any): string {
  const msg: string = e?.message ?? String(e)
  if (msg.includes('premium_required')) return 'Tato funkce vyžaduje plán Premium (klikněte na „Aktivovat Premium demo").'
  if (msg.includes('Invalid login')) return 'Nesprávný e-mail nebo heslo.'
  if (msg.includes('User already registered')) return 'Uživatel s tímto e-mailem už existuje – použijte přihlášení.'
  if (msg.includes('Not authenticated') || msg.includes('JWT')) return 'Nejste přihlášeni (nebo vypršela session). Přihlaste se znovu.'
  return msg + (e?.code ? ` (kód ${e.code})` : '')
}

// ---------- malé komponenty -------------------------------------------
function Card({ title, children, right }: { title?: string; children: ReactNode; right?: ReactNode }) {
  return (
    <section className="rounded-xl border border-gray-200 dark:border-gray-700 p-4 space-y-3">
      {(title || right) && (
        <div className="flex items-center justify-between">
          <h2 className="font-semibold">{title}</h2>
          {right}
        </div>
      )}
      {children}
    </section>
  )
}

function Stat({ label, value, icon }: { label: string; value: ReactNode; icon?: string }) {
  return (
    <div className="rounded-lg bg-gray-100 dark:bg-gray-800 p-3 text-center">
      <div className="text-2xl font-bold">{icon && <span className="mr-1">{icon}</span>}{value}</div>
      <div className="text-xs text-gray-500">{label}</div>
    </div>
  )
}

function Check({ ok, children }: { ok: boolean; children: ReactNode }) {
  return (
    <li className="flex gap-2 text-sm">
      <span>{ok ? '✅' : '❌'}</span>
      <span>{children}</span>
    </li>
  )
}

// ---------- stránka ----------------------------------------------------
export default function TestPage() {
  const [name, setName] = useState('Jan Novák')
  const [email, setEmail] = useState('rozhodci@priklad.com')
  const [password, setPassword] = useState('Heslo12345')

  const [loggedIn, setLoggedIn] = useState(false)
  const [profile, setProfile] = useState<Profile | null>(null)

  const [tab, setTab] = useState<Tab>('dashboard')
  const [busy, setBusy] = useState(false)
  const [notice, setNotice] = useState<Notice>(null)
  const [raw, setRaw] = useState<unknown>(null)

  const [stats, setStats] = useState<DashboardStats | null>(null)
  const [matches, setMatches] = useState<MatchListItem[] | null>(null)
  const [detail, setDetail] = useState<MatchDetail | null>(null)
  const [ids, setIds] = useState<Ids | null>(null)
  const [sync, setSync] = useState<{ first: SyncResult; second: SyncResult; totalEvents: number } | null>(null)

  const refreshAuth = useCallback(async () => {
    try {
      const { session, profile } = await getSessionAndProfile()
      setLoggedIn(!!session)
      setProfile(profile)
    } catch {
      setLoggedIn(false)
      setProfile(null)
    }
  }, [])

  useEffect(() => {
    setIds(makeIds())
    refreshAuth()
    const { data } = supabase.auth.onAuthStateChange(() => {
      setTimeout(refreshAuth, 0) // nevolat supabase přímo uvnitř callbacku
    })
    return () => data.subscription.unsubscribe()
  }, [refreshAuth])

  const act = async (okText: string | null, fn: () => Promise<unknown>) => {
    setBusy(true)
    setNotice(null)
    try {
      const res = await fn()
      setRaw(res ?? null)
      if (okText) setNotice({ kind: 'ok', text: okText })
    } catch (e: any) {
      setRaw({ message: e?.message, code: e?.code, details: e?.details, hint: e?.hint })
      setNotice({ kind: 'err', text: errText(e) })
    } finally {
      setBusy(false)
    }
  }

  // --- akce ---
  const doSignUp = () => act('Registrace proběhla. Teď se můžete přihlásit.', () => signUp(email, password, name))
  const doSignIn = () =>
    act('Přihlášení úspěšné.', async () => {
      const r = await signIn(email, password)
      await refreshAuth()
      return r
    })
  const doSignOut = () =>
    act('Odhlášeno.', async () => {
      await signOut()
      setStats(null); setMatches(null); setDetail(null); setSync(null)
      await refreshAuth()
      return 'odhlášen'
    })
  const doPremium = () =>
    act('Plán přepnut na Premium.', async () => {
      const p = await activatePremiumDemo()
      await refreshAuth()
      setStats(await getDashboardStats().catch(() => null))
      return p
    })

  const loadStats = () => act(null, async () => { const s = await getDashboardStats(); setStats(s); return s })
  const loadMatches = () => act(null, async () => { const m = await getMatchesList({ limit: 20 }); setMatches(m); return m })
  const openDetail = (id: string) =>
    act(null, async () => {
      const d = await getMatchDetail(id)
      if (!d) throw new Error('Zápas nebyl nalezen (nebo není váš).')
      setDetail(d)
      return d
    })

  const doSync = () =>
    act(null, async () => {
      if (!ids) throw new Error('UUID nejsou připravena')
      const payload = buildPayload(ids)
      const call = async () => {
        const { data, error } = await supabase.rpc('sync_batch', { payload })
        if (error) throw error
        return data as SyncResult
      }
      const first = await call()
      const second = await call()
      const { count, error } = await supabase
        .from('match_events').select('id', { count: 'exact', head: true }).eq('match_id', ids.match)
      if (error) throw error
      setSync({ first, second, totalEvents: count ?? 0 })
      setNotice({ kind: 'ok', text: 'Dávka odeslána dvakrát – výsledek je níže.' })
      return { first, second, totalEvents: count }
    })

  const newMatch = () => { setIds(makeIds()); setSync(null); setNotice({ kind: 'ok', text: 'Vygenerováno nové UUID zápasu.' }) }

  const btn = 'rounded-lg border border-gray-300 dark:border-gray-600 px-3 py-1.5 text-sm hover:bg-gray-100 dark:hover:bg-gray-800 disabled:opacity-50'
  const btnPrimary = 'rounded-lg bg-blue-600 text-white px-3 py-1.5 text-sm hover:bg-blue-700 disabled:opacity-50'
  const input = 'border border-gray-300 dark:border-gray-600 bg-transparent rounded-lg px-3 py-1.5 w-full text-sm'

  // ---------- render ----------
  return (
    <main className="mx-auto max-w-3xl p-4 space-y-4">
      <header className="flex items-center justify-between">
        <h1 className="text-2xl font-bold">🟨 Refia – testovací panel</h1>
        {busy && <span className="text-sm text-gray-500 animate-pulse">Načítám…</span>}
      </header>

      {notice && (
        <div className={`rounded-lg px-3 py-2 text-sm ${notice.kind === 'ok'
          ? 'bg-green-50 text-green-800 border border-green-200'
          : 'bg-red-50 text-red-800 border border-red-200'}`}>
          {notice.kind === 'ok' ? '✅ ' : '⚠️ '}{notice.text}
        </div>
      )}

      {/* ---- Účet ---- */}
      {!loggedIn ? (
        <Card title="Přihlášení">
          <div className="grid gap-2 sm:grid-cols-3">
            <input className={input} value={name} onChange={(e) => setName(e.target.value)} placeholder="Jméno (registrace)" />
            <input className={input} value={email} onChange={(e) => setEmail(e.target.value)} placeholder="E-mail" />
            <input className={input} type="password" value={password} onChange={(e) => setPassword(e.target.value)} placeholder="Heslo" />
          </div>
          <div className="flex gap-2">
            <button className={btnPrimary} disabled={busy} onClick={doSignIn}>Přihlásit</button>
            <button className={btn} disabled={busy} onClick={doSignUp}>Registrovat</button>
          </div>
        </Card>
      ) : (
        <Card
          title="Přihlášený rozhodčí"
          right={<button className={btn} disabled={busy} onClick={doSignOut}>Odhlásit</button>}
        >
          <div className="flex flex-wrap items-center gap-3">
            <div className="h-12 w-12 rounded-full bg-blue-600 text-white flex items-center justify-center text-lg font-bold">
              {(profile?.name ?? '?').slice(0, 1).toUpperCase()}
            </div>
            <div className="flex-1">
              <div className="font-semibold">{profile?.name ?? '(bez jména)'}</div>
              <div className="text-xs text-gray-500 break-all">ID: {profile?.id}</div>
            </div>
            <span className={`rounded-full px-3 py-1 text-xs font-semibold ${profile?.plan === 'premium'
              ? 'bg-yellow-100 text-yellow-800' : 'bg-gray-200 text-gray-800'}`}>
              {profile?.plan === 'premium' ? '⭐ Premium' : 'Free'}
            </span>
            {profile?.plan !== 'premium' && (
              <button className={btnPrimary} disabled={busy} onClick={doPremium}>Aktivovat Premium demo</button>
            )}
          </div>
        </Card>
      )}

      {loggedIn && (
        <>
          {/* ---- Záložky ---- */}
          <nav className="flex gap-2">
            {([['dashboard', '📊 Přehled'], ['matches', '📋 Zápasy'], ['sync', '🔄 Synchronizace']] as [Tab, string][]).map(([k, label]) => (
              <button
                key={k}
                onClick={() => setTab(k)}
                className={`rounded-lg px-3 py-1.5 text-sm ${tab === k ? 'bg-blue-600 text-white' : 'border border-gray-300 dark:border-gray-600'}`}
              >{label}</button>
            ))}
          </nav>

          {/* ---- Přehled / statistiky ---- */}
          {tab === 'dashboard' && (
            <Card title="Statistiky sezóny" right={<button className={btnPrimary} disabled={busy} onClick={loadStats}>Načíst</button>}>
              {!stats ? (
                <p className="text-sm text-gray-500">Klikněte na „Načíst". Počítají se jen odehrané zápasy (stav „Odehráno").</p>
              ) : (
                <>
                  <div className="grid grid-cols-2 sm:grid-cols-3 gap-2">
                    <Stat icon="🏟️" label="odřízených zápasů" value={stats.overview.matches_count} />
                    <Stat icon="🏃" label="uběhnuto km" value={stats.overview.total_km} />
                    <Stat icon="❤️" label="průměrný tep" value={stats.overview.avg_hr ?? '—'} />
                    <Stat icon="🟨" label="žluté karty" value={stats.overview.yellow_cards} />
                    <Stat icon="🟥" label="červené karty" value={stats.overview.red_cards} />
                    <Stat icon="⚽" label="góly" value={stats.overview.goals} />
                  </div>

                  <h3 className="font-semibold pt-2">Karty podle časových úseků</h3>
                  {stats.premiumRequired || !stats.cards ? (
                    <div className="rounded-lg bg-yellow-50 border border-yellow-200 text-yellow-900 p-3 text-sm">
                      ⭐ Rozpad karet je dostupný jen v plánu Premium.
                    </div>
                  ) : (
                    <>
                      {(() => {
                        const max = Math.max(1, ...stats.cards.buckets.map((b) => Math.max(b.yellow, b.red)))
                        return (
                          <div className="space-y-2">
                            {stats.cards.buckets.map((b) => (
                              <div key={b.bucket} className="grid grid-cols-[5rem_1fr] items-center gap-2 text-xs">
                                <span className="text-gray-500">{b.bucket}</span>
                                <div className="space-y-1">
                                  <div className="flex items-center gap-2">
                                    <div className="h-3 rounded bg-yellow-400" style={{ width: `${(b.yellow / max) * 100}%`, minWidth: b.yellow ? 6 : 0 }} />
                                    <span>{b.yellow}</span>
                                  </div>
                                  <div className="flex items-center gap-2">
                                    <div className="h-3 rounded bg-red-500" style={{ width: `${(b.red / max) * 100}%`, minWidth: b.red ? 6 : 0 }} />
                                    <span>{b.red}</span>
                                  </div>
                                </div>
                              </div>
                            ))}
                          </div>
                        )
                      })()}
                      <div className="grid grid-cols-2 gap-2 pt-2">
                        <Stat label="1. poločas (🟨 / 🟥)" value={`${stats.cards.halves.first.yellow} / ${stats.cards.halves.first.red}`} />
                        <Stat label="2. poločas (🟨 / 🟥)" value={`${stats.cards.halves.second.yellow} / ${stats.cards.halves.second.red}`} />
                      </div>
                    </>
                  )}
                </>
              )}
            </Card>
          )}

          {/* ---- Zápasy + detail ---- */}
          {tab === 'matches' && (
            <>
              <Card title="Moje zápasy" right={<button className={btnPrimary} disabled={busy} onClick={loadMatches}>Načíst</button>}>
                {!matches ? (
                  <p className="text-sm text-gray-500">Klikněte na „Načíst".</p>
                ) : matches.length === 0 ? (
                  <p className="text-sm text-gray-500">Zatím žádné zápasy. Odešlete testovací dávku v záložce Synchronizace.</p>
                ) : (
                  <ul className="divide-y divide-gray-200 dark:divide-gray-700">
                    {matches.map((m) => (
                      <li key={m.id}>
                        <button onClick={() => openDetail(m.id)} className="w-full text-left py-2 flex items-center gap-3 hover:bg-gray-50 dark:hover:bg-gray-800 rounded px-1">
                          <div className="text-lg font-bold w-14 text-center">{m.home_score}:{m.away_score}</div>
                          <div className="flex-1">
                            <div className="text-sm font-medium">
                              {m.home_team?.name ?? 'Domácí'} – {m.away_team?.name ?? 'Hosté'}
                            </div>
                            <div className="text-xs text-gray-500">{fmtDate(m.scheduled_at)} · {m.venue ?? 'bez místa'}</div>
                          </div>
                          <span className={`rounded-full px-2 py-0.5 text-xs ${STATUS_STYLE[m.status]}`}>{STATUS_LABEL[m.status]}</span>
                        </button>
                      </li>
                    ))}
                  </ul>
                )}
              </Card>

              {detail && (
                <Card title="Detail zápasu" right={<button className={btn} onClick={() => setDetail(null)}>Zavřít</button>}>
                  <div className="text-center space-y-1">
                    <div className="text-sm text-gray-500">{detail.competition?.name ?? 'bez soutěže'}</div>
                    <div className="flex items-center justify-center gap-4">
                      <span className="font-semibold">{detail.home_team?.name ?? 'Domácí'}</span>
                      <span className="text-4xl font-bold">{detail.match.home_score}:{detail.match.away_score}</span>
                      <span className="font-semibold">{detail.away_team?.name ?? 'Hosté'}</span>
                    </div>
                    <div className="text-xs text-gray-500">
                      {fmtDate(detail.match.scheduled_at)} · {detail.match.venue ?? 'bez místa'} ·{' '}
                      <span className={`rounded-full px-2 py-0.5 ${STATUS_STYLE[detail.match.status]}`}>{STATUS_LABEL[detail.match.status]}</span> · verze {detail.match.sync_version}
                    </div>
                  </div>

                  <h3 className="font-semibold pt-2">Časová osa</h3>
                  {detail.events.length === 0 ? (
                    <p className="text-sm text-gray-500">Žádné události.</p>
                  ) : (
                    <ol className="space-y-1">
                      {detail.events.map((e) => (
                        <li key={e.id} className={`flex items-center gap-3 rounded-lg px-3 py-1.5 text-sm bg-gray-50 dark:bg-gray-800 ${e.team_side === 'away' ? 'flex-row-reverse text-right' : ''}`}>
                          <span className="w-12 font-mono text-gray-500">{e.match_minute}&apos;</span>
                          <span className="text-xl">{EVENT_ICON[e.type]}</span>
                          <span>
                            {EVENT_LABEL[e.type]}
                            {e.player_number != null && ` · č. ${e.player_number}`}
                            {e.team_side && ` · ${e.team_side === 'home' ? 'domácí' : 'hosté'}`}
                          </span>
                        </li>
                      ))}
                    </ol>
                  )}

                  <h3 className="font-semibold pt-2">Poločasy</h3>
                  <div className="grid grid-cols-2 gap-2">
                    {detail.periods.map((p) => (
                      <Stat key={p.id} label={`${p.period_no}. poločas – nastaveno`} value={`+${Math.round(p.added_time_sec / 60 * 10) / 10} min`} />
                    ))}
                    {detail.periods.length === 0 && <p className="text-sm text-gray-500">Žádné periody.</p>}
                  </div>

                  <h3 className="font-semibold pt-2">Fyzická data</h3>
                  {detail.physical_metrics ? (
                    <div className="grid grid-cols-2 sm:grid-cols-3 gap-2">
                      <Stat icon="🏃" label="vzdálenost (km)" value={((detail.physical_metrics.distance_m ?? 0) / 1000).toFixed(2)} />
                      <Stat icon="❤️" label="průměrný tep" value={detail.physical_metrics.avg_hr ?? '—'} />
                      <Stat icon="💓" label="max. tep" value={detail.physical_metrics.max_hr ?? '—'} />
                      <Stat icon="⚡" label="sprinty" value={detail.physical_metrics.sprints ?? '—'} />
                      <Stat icon="🔥" label="kalorie" value={detail.physical_metrics.calories ?? '—'} />
                      <Stat icon="📍" label="GPS body" value={Array.isArray(detail.physical_metrics.gps_track_json) ? detail.physical_metrics.gps_track_json.length : 0} />
                    </div>
                  ) : (
                    <p className="text-sm text-gray-500">Žádná fyzická data.</p>
                  )}
                </Card>
              )}
            </>
          )}

          {/* ---- Synchronizace ---- */}
          {tab === 'sync' && (
            <Card title="Simulace odeslání z hodinek (sync_batch)">
              <p className="text-sm text-gray-500">
                Pošle zápas se třemi událostmi (jedna zrušená přes Undo), dvěma poločasy, fyzickými daty a zařízením.
                Dávka se odešle <b>dvakrát za sebou</b>, aby se ověřila idempotence.
              </p>
              <div className="text-xs break-all">UUID zápasu: <code>{ids?.match ?? '…'}</code></div>
              <div className="flex gap-2 flex-wrap">
                <button className={btnPrimary} disabled={busy} onClick={doSync}>Odeslat dávku (2×)</button>
                <button className={btn} disabled={busy} onClick={newMatch}>Nový zápas (nová UUID)</button>
                {sync && <button className={btn} onClick={() => { setTab('matches'); openDetail(sync.first.match_id) }}>Zobrazit detail</button>}
              </div>

              {sync && (
                <ul className="space-y-1 pt-2">
                  <Check ok={sync.first.status === 'ok' && sync.second.status === 'ok'}>Obě odeslání vrátila stav „ok"</Check>
                  <Check ok={sync.first.synced_events === 3 && sync.second.synced_events === 3}>
                    Zpracovány 3 události při každém odeslání ({sync.first.synced_events} / {sync.second.synced_events})
                  </Check>
                  <Check ok={sync.totalEvents === 3}>
                    V databázi je právě {sync.totalEvents} řádků událostí – žádné duplicity
                  </Check>
                  <Check ok={sync.second.sync_version === sync.first.sync_version + 1}>
                    Verze zápasu vzrostla {sync.first.sync_version} → {sync.second.sync_version}
                  </Check>
                  <Check ok={sync.first.synced_periods === 2 && sync.first.metrics_synced}>
                    Poločasy ({sync.first.synced_periods}) a fyzická data uložena
                  </Check>
                  <Check ok={sync.first.device_synced}>Zařízení zaregistrováno (last_sync_at aktualizováno)</Check>
                </ul>
              )}
            </Card>
          )}
        </>
      )}

      {/* ---- Surová odpověď (pro ladění) ---- */}
      <details className="text-xs">
        <summary className="cursor-pointer text-gray-500">Surová odpověď (JSON) – pro ladění</summary>
        <pre className="mt-2 rounded-lg bg-gray-100 dark:bg-gray-900 p-3 overflow-auto max-h-80">{JSON.stringify(raw, null, 2)}</pre>
      </details>
    </main>
  )
}