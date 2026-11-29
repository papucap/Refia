// lib/supabase.ts
// .env.local:
//   NEXT_PUBLIC_SUPABASE_URL=https://<projekt>.supabase.co
//   NEXT_PUBLIC_SUPABASE_ANON_KEY=<anon / publishable key>   (NIKDY service_role!)
import { createClient } from '@supabase/supabase-js'

const url = process.env.NEXT_PUBLIC_SUPABASE_URL
const anonKey = process.env.NEXT_PUBLIC_SUPABASE_ANON_KEY

if (!url || !anonKey) {
  throw new Error('Chybí NEXT_PUBLIC_SUPABASE_URL nebo NEXT_PUBLIC_SUPABASE_ANON_KEY')
}

export const supabase = createClient(url, anonKey, {
  auth: {
    persistSession: true,     // session v localStorage
    autoRefreshToken: true,   // automatická obnova JWT
    detectSessionInUrl: true,
  },
})
