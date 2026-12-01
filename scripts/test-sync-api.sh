#!/usr/bin/env bash
# Refia – test-sync-api.sh (Git Bash / WSL / Linux / macOS)
# Požadavky: curl, jq. Nepotřebuje uuidgen (pevná testovací UUID).
# Konfigurace přes proměnné prostředí (nic citlivého necommitovat):
#   export SUPABASE_URL="https://<projekt>.supabase.co"
#   export ANON_KEY="<anon key>"
#   export REFIA_EMAIL="rozhodci@priklad.com"
#   export REFIA_PASSWORD="<heslo>"
set -uo pipefail

SUPABASE_URL="${SUPABASE_URL:-https://<projekt>.supabase.co}"
ANON_KEY="${ANON_KEY:-<anon key>}"
EMAIL="${REFIA_EMAIL:-rozhodci@priklad.com}"
PASSWORD="${REFIA_PASSWORD:-<heslo>}"

case "$SUPABASE_URL$ANON_KEY$PASSWORD" in
  *"<"*) echo "Doplňte SUPABASE_URL, ANON_KEY a REFIA_PASSWORD (proměnné prostředí nebo úprava skriptu)."; exit 1;;
esac

# Pevná testovací UUID (opakované spuštění = stejný zápas -> ověřuje idempotenci i mezi běhy)
MATCH_ID="aaaaaaaa-0000-4000-8000-000000000001"
EV1="aaaaaaaa-0000-4000-8000-000000000011"   # gól
EV2="aaaaaaaa-0000-4000-8000-000000000012"   # žlutá karta
EV3="aaaaaaaa-0000-4000-8000-000000000013"   # žlutá karta zrušená přes Undo
DEV_ID="aaaaaaaa-0000-4000-8000-0000000000d1"

FAILS=0
jqr() { jq -r "$@" | tr -d '\r'; }                 # Windows: odstraní \r
pass() { echo "  [PASS] $1"; }
fail() { echo "  [FAIL] $1 (očekáváno: $2, skutečně: $3)"; FAILS=$((FAILS+1)); }
check_eq() { [ "$2" = "$3" ] && pass "$1" || fail "$1" "$3" "$2"; }      # popis skutečné očekávané
check_ge() { [ "${2:-0}" -ge "$3" ] 2>/dev/null && pass "$1" || fail "$1" ">= $3" "$2"; }

# Tělo vždy přes stdin (--data-binary @-), aby Windows nerozbil UTF-8 diakritiku
post()  { printf '%s' "$2" | curl -sS -X POST "$SUPABASE_URL$1" \
            -H "apikey: $ANON_KEY" -H "Authorization: Bearer $JWT" \
            -H "Content-Type: application/json" --data-binary @-; }
rpc()   { post "/rest/v1/rpc/$1" "$2"; }
get()   { curl -sS "$SUPABASE_URL$1" -H "apikey: $ANON_KEY" -H "Authorization: Bearer $JWT"; }

echo "== 0) Přihlášení =="
LOGIN=$(printf '{"email":"%s","password":"%s"}' "$EMAIL" "$PASSWORD" | \
  curl -sS -X POST "$SUPABASE_URL/auth/v1/token?grant_type=password" \
    -H "apikey: $ANON_KEY" -H "Content-Type: application/json" --data-binary @-)
JWT=$(echo "$LOGIN" | jqr '.access_token // empty')
if [ -z "$JWT" ]; then echo "Přihlášení selhalo:"; echo "$LOGIN"; exit 1; fi
echo "  JWT: ${JWT:0:25}..."

echo "== 1) Premium demo (kvůli stats_cards) =="
rpc activate_premium_demo '{}' | jq '{id, plan}'

echo "== 2) sync_batch – dvakrát za sebou (idempotence) =="
PAYLOAD=$(cat <<JSON
{
  "match": {
    "id": "$MATCH_ID",
    "venue": "Hřiště Štvanice",
    "scheduled_at": "2026-11-29T15:00:00Z",
    "started_at": "2026-11-29T15:00:05Z",
    "ended_at": "2026-11-29T16:52:00Z",
    "half_minutes": 45,
    "home_score": 1,
    "away_score": 0,
    "status": "finished"
  },
  "events": [
    {"id": "$EV1", "type": "goal",   "team_side": "home", "player_number": 9, "match_minute": 12, "stoppage_second": 0, "created_at": "2026-11-29T15:12:10Z"},
    {"id": "$EV2", "type": "yellow", "team_side": "home", "player_number": 7, "match_minute": 34, "stoppage_second": 0, "created_at": "2026-11-29T15:34:12Z"},
    {"id": "$EV3", "type": "yellow", "team_side": "away", "player_number": 4, "match_minute": 58, "stoppage_second": 0, "created_at": "2026-11-29T16:05:00Z", "deleted_at": "2026-11-29T16:05:20Z"}
  ],
  "periods": [
    {"period_no": 1, "started_at": "2026-11-29T15:00:05Z", "ended_at": "2026-11-29T15:47:30Z", "added_time_sec": 150},
    {"period_no": 2, "started_at": "2026-11-29T16:02:00Z", "ended_at": "2026-11-29T16:52:00Z", "added_time_sec": 300}
  ],
  "physical_metrics": {
    "distance_m": 10450, "avg_hr": 148, "max_hr": 183, "sprints": 21, "calories": 780,
    "gps_track_json": [[50.1005, 14.4350], [50.1007, 14.4354], [50.1010, 14.4359]]
  },
  "device": {"id": "$DEV_ID", "platform": "wearos", "device_name": "Pixel Watch 2"}
}
JSON
)
BODY="{\"payload\": $PAYLOAD}"
echo "$BODY" | jq . > /dev/null || { echo "Neplatný JSON těla"; exit 1; }

R1=$(rpc sync_batch "$BODY"); echo "$R1" | jq .
R2=$(rpc sync_batch "$BODY"); echo "$R2" | jq .
check_eq "1. odeslání status"        "$(echo "$R1" | jqr .status)"        "ok"
check_eq "2. odeslání status"        "$(echo "$R2" | jqr .status)"        "ok"
check_eq "synced_events (1.)"        "$(echo "$R1" | jqr .synced_events)" "3"
check_eq "synced_events (2.)"        "$(echo "$R2" | jqr .synced_events)" "3"
V1=$(echo "$R1" | jqr .sync_version); V2=$(echo "$R2" | jqr .sync_version)
check_eq "sync_version vzrostl o 1"  "$V2" "$((V1+1))"

echo "== 3) Kontrola, že nevznikly duplicity =="
check_eq "řádků zápasu"              "$(get "/rest/v1/matches?id=eq.$MATCH_ID&select=id" | jqr length)" "1"
check_eq "řádků match_events (vč. smazané)" "$(get "/rest/v1/match_events?match_id=eq.$MATCH_ID&select=id" | jqr length)" "3"
check_eq "řádků match_periods"       "$(get "/rest/v1/match_periods?match_id=eq.$MATCH_ID&select=id" | jqr length)" "2"
check_eq "řádků physical_metrics"    "$(get "/rest/v1/physical_metrics?match_id=eq.$MATCH_ID&select=id" | jqr length)" "1"

echo "== 4) GET /rest/v1/matches (seznam pro dashboard) =="
get "/rest/v1/matches?select=id,status,home_score,away_score,sync_version&order=scheduled_at.desc.nullslast&limit=5" | jq .

echo "== 5) get_match_detail =="
DETAIL=$(rpc get_match_detail "{\"p_match_id\":\"$MATCH_ID\"}"); echo "$DETAIL" | jq .
check_eq "detail: neodstraněných událostí" "$(echo "$DETAIL" | jqr '.events | length')" "2"
check_eq "detail: první událost je gól"    "$(echo "$DETAIL" | jqr '.events[0].type')" "goal"
check_eq "detail: periody"                 "$(echo "$DETAIL" | jqr '.periods | length')" "2"
check_eq "detail: distance_m"              "$(echo "$DETAIL" | jqr '.physical_metrics.distance_m')" "10450"

echo "== 6) stats_overview =="
OV=$(rpc stats_overview '{}'); echo "$OV" | jq .
check_ge "overview: matches_count >= 1"    "$(echo "$OV" | jqr .matches_count)" 1
check_ge "overview: yellow_cards >= 1"     "$(echo "$OV" | jqr .yellow_cards)" 1

echo "== 7) stats_cards =="
CARDS=$(rpc stats_cards '{}'); echo "$CARDS" | jq .
check_eq "cards: 6 časových úseků"         "$(echo "$CARDS" | jqr '.buckets | length')" "6"
check_ge "cards: žluté v úseku 31-45+"     "$(echo "$CARDS" | jqr '.buckets[2].yellow')" 1

echo "== 8) Bezpečnost: volání bez JWT musí selhat =="
CODE=$(curl -s -o /dev/null -w '%{http_code}' -X POST "$SUPABASE_URL/rest/v1/rpc/sync_batch" \
  -H "apikey: $ANON_KEY" -H "Content-Type: application/json" -d '{"payload":{}}')
if [ "$CODE" = "401" ] || [ "$CODE" = "403" ]; then pass "anon sync_batch -> HTTP $CODE"; else fail "anon sync_batch" "401/403" "$CODE"; fi

echo
[ "$FAILS" -eq 0 ] && echo "VŠE V POŘÁDKU" || { echo "Selhalo testů: $FAILS"; exit 1; }
