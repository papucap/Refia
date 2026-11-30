#!/usr/bin/env bash
# Refia – požadavky z hodinek (stejné HTTP volání jako v aplikaci Wear OS / watchOS)
# Vyžaduje: curl, jq, uuidgen
set -euo pipefail

SUPABASE_URL="https://xshgveutnktfjfwslnwt.supabase.co"
ANON_KEY="sb_publishable_ZT34kFH_WXW_djeugH0pzg_CjEjxteC"                 # veřejný klíč, NE service_role
EMAIL="rozhodci@priklad.com"
PASSWORD="Heslo12345"

# Generátor UUID: funguje i v Git Bash na Windows (odstraní \r, převede na malá písmena)
gen_uuid() {
  if command -v uuidgen >/dev/null 2>&1; then uuidgen
  elif [ -r /proc/sys/kernel/random/uuid ]; then cat /proc/sys/kernel/random/uuid
  else node -e "console.log(crypto.randomUUID())"
  fi | tr -d '\r\n' | tr 'A-Z' 'a-z'
}

# 1) Přihlášení -> JWT (access_token) + refresh_token
LOGIN=$(curl -sS -X POST "$SUPABASE_URL/auth/v1/token?grant_type=password" \
  -H "apikey: $ANON_KEY" \
  -H "Content-Type: application/json" \
  -d "{\"email\":\"$EMAIL\",\"password\":\"$PASSWORD\"}")
JWT=$(echo "$LOGIN" | jq -r .access_token)
REFRESH=$(echo "$LOGIN" | jq -r .refresh_token)
echo "JWT: ${JWT:0:25}...  (platí ~1 h, pak obnovit refresh_tokenem)"

# (obnova tokenu)
# curl -sS -X POST "$SUPABASE_URL/auth/v1/token?grant_type=refresh_token" \
#   -H "apikey: $ANON_KEY" -H "Content-Type: application/json" \
#   -d "{\"refresh_token\":\"$REFRESH\"}"

# 2) Ověřený požadavek – vlastní profil
curl -sS "$SUPABASE_URL/rest/v1/profiles?select=*" \
  -H "apikey: $ANON_KEY" \
  -H "Authorization: Bearer $JWT" | jq .

# 3) Idempotentní vložení testovacího zápasu (UUID generují hodinky)
MATCH_ID=$(gen_uuid)
BODY=$(cat <<JSON
{
  "id": "$MATCH_ID",
  "venue": "Testovací hřiště",
  "scheduled_at": "2026-11-29T15:00:00Z",
  "half_minutes": 45,
  "status": "planned"
}
JSON
)
# Tělo jde přes stdin (--data-binary @-), aby Windows nerozbil UTF-8 diakritiku.
# referee_id se doplní automaticky z JWT (default auth.uid())

echo "Tělo požadavku (musí být platný JSON):"; echo "$BODY" | jq . || { echo "NEPLATNÝ JSON"; exit 1; }

for i in 1 2; do
  echo "--- odeslání #$i (stejné UUID) ---"
  printf '%s' "$BODY" | curl -sS -X POST "$SUPABASE_URL/rest/v1/matches" \
    -H "apikey: $ANON_KEY" \
    -H "Authorization: Bearer $JWT" \
    -H "Content-Type: application/json" \
    -H "Prefer: resolution=merge-duplicates,return=representation" \
    --data-binary @- | jq .
done

# 4) Ověření, že existuje právě jeden řádek
curl -sS "$SUPABASE_URL/rest/v1/matches?id=eq.$MATCH_ID&select=id,status,sync_version" \
  -H "apikey: $ANON_KEY" -H "Authorization: Bearer $JWT" | jq .

# 5) Událost (žlutá karta) – také idempotentní
EVENT_ID=$(gen_uuid)
curl -sS -X POST "$SUPABASE_URL/rest/v1/match_events" \
  -H "apikey: $ANON_KEY" -H "Authorization: Bearer $JWT" \
  -H "Content-Type: application/json" \
  -H "Prefer: resolution=merge-duplicates,return=representation" \
  -d "{\"id\":\"$EVENT_ID\",\"match_id\":\"$MATCH_ID\",\"type\":\"yellow\",\"team_side\":\"home\",\"player_number\":7,\"match_minute\":34}" | jq .
