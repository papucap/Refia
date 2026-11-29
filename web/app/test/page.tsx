'use client'
import { useState } from 'react'
import { signUp, signIn, signOut, getSessionAndProfile, activatePremiumDemo } from '@/lib/auth'

export default function TestPage() {
  const [email, setEmail] = useState('rozhodci@example.com')
  const [password, setPassword] = useState('Heslo12345')
  const [name, setName] = useState('Jan Novák')
  const [out, setOut] = useState('')

  const run = async (fn: () => Promise<unknown>) => {
    try { setOut(JSON.stringify(await fn(), null, 2)) }
    catch (e: any) { setOut('CHYBA: ' + (e.message ?? JSON.stringify(e))) }
  }

  return (
    <main className="p-6 space-y-3 max-w-xl">
      <input className="border p-1 w-full" value={name} onChange={e => setName(e.target.value)} placeholder="Jméno" />
      <input className="border p-1 w-full" value={email} onChange={e => setEmail(e.target.value)} placeholder="E-mail" />
      <input className="border p-1 w-full" type="password" value={password} onChange={e => setPassword(e.target.value)} />
      <div className="flex gap-2 flex-wrap">
        <button className="border px-2" onClick={() => run(() => signUp(email, password, name))}>Registrace</button>
        <button className="border px-2" onClick={() => run(() => signIn(email, password))}>Přihlášení</button>
        <button className="border px-2" onClick={() => run(getSessionAndProfile)}>Session + profil</button>
        <button className="border px-2" onClick={() => run(activatePremiumDemo)}>Premium demo</button>
        <button className="border px-2" onClick={() => run(async () => { await signOut(); return 'odhlášen' })}>Odhlásit</button>
      </div>
      <pre className="text-xs bg-gray-100 p-2 overflow-auto">{out}</pre>
    </main>
  )
}