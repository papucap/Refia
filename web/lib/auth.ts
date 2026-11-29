// lib/auth.ts
import { supabase } from './supabase'

export type Profile = {
  id: string
  name: string | null
  license_no: string | null
  region: string | null
  sport_default: string | null
  plan: 'free' | 'premium'
  created_at: string
}

/** Registrace – jméno jde do user_metadata, trigger on_auth_user_created ho uloží do profiles.name */
export async function signUp(email: string, password: string, name: string) {
  const { data, error } = await supabase.auth.signUp({
    email,
    password,
    options: { data: { name } },
  })
  if (error) throw error
  // Pokud je v Supabase zapnuté potvrzení e-mailu, data.session je null,
  // dokud uživatel neklikne na odkaz v e-mailu.
  return data
}

export async function signIn(email: string, password: string) {
  const { data, error } = await supabase.auth.signInWithPassword({ email, password })
  if (error) throw error
  return data // data.session.access_token = JWT
}

export async function signOut() {
  const { error } = await supabase.auth.signOut()
  if (error) throw error
}

/** Aktuální session + profil (RLS vrátí jen profil přihlášeného uživatele) */
export async function getSessionAndProfile() {
  const { data: { session }, error: sessionError } = await supabase.auth.getSession()
  if (sessionError) throw sessionError
  if (!session) return { session: null, profile: null as Profile | null }

  const { data: profile, error } = await supabase
    .from('profiles')
    .select('*')
    .eq('id', session.user.id)
    .single<Profile>()
  if (error) throw error

  return { session, profile }
}

/** Demo přepnutí na premium */
export async function activatePremiumDemo() {
  const { data, error } = await supabase.rpc('activate_premium_demo')
  if (error) throw error
  return data as Profile
}
