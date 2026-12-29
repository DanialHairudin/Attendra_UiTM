#!/usr/bin/env bash
# Recurring weekly sessions: database rules checks, run ONLY against the Firebase Local
# Emulator Suite (Realtime Database emulator on port 9000). Run from the project folder:
#   firebase emulators:exec --only database "bash tools/rules_test_recurring.sh ."
# An open or closed week can't be moved or cancelled. A student can't create, edit or
# cancel a session; another lecturer can't edit my series.

# ---------------------------------------------------------------- safety guard
HOST="${FIREBASE_DATABASE_EMULATOR_HOST:-127.0.0.1:9000}"
DB="${RULES_TEST_DB_URL:-http://$HOST}"
case "$DB" in
  http://127.0.0.1:*|http://localhost:*) ;;
  *) echo "ERROR: only runs against the local emulator, not $DB" >&2; exit 1 ;;
esac
NS=attendra-uitm-default-rtdb
P="${1:-.}"
SEED="$P/seed/attendra_seed.built.json"
[ -f "$SEED" ] || { echo "ERROR: $SEED not found. Run node tools/build_seed.js first" >&2; exit 1; }
curl -s -o /dev/null --max-time 3 "$DB/.json?ns=$NS&shallow=true" \
  || { echo "ERROR: emulator not running at $DB" >&2; exit 1; }

# -------------------------------------------------------------------- helpers
b64url() { base64 | tr -d '=\n' | tr '/+' '_-'; }
token() {   # unsigned emulator token for a fake uid
  local now; now=$(date +%s)
  local h p
  h=$(printf '{"alg":"none","typ":"JWT"}' | b64url)
  p=$(printf '{"sub":"%s","user_id":"%s","iat":%s,"exp":%s,"auth_time":%s,"aud":"attendra-uitm","iss":"https://securetoken.google.com/attendra-uitm"}' \
        "$1" "$1" "$now" $((now + 3600)) "$now" | b64url)
  echo "$h.$p."
}
owner() { curl -s -o /dev/null -w '%{http_code}' -X "$1" "$DB/$2.json?ns=$NS" -H 'Authorization: Bearer owner' --data-binary "$3"; }
pass=0; fail=0
check() {   # check <name> <allow|deny> <method> <path> <token> [body]
  local name=$1 expect=$2 method=$3 path=$4 tok=$5 body=$6 url code got=deny
  url="$DB/$path.json?ns=$NS&auth=$tok"
  if [ -n "$body" ]; then code=$(curl -s -o /dev/null -w '%{http_code}' -X "$method" "$url" --data-binary "$body")
  else code=$(curl -s -o /dev/null -w '%{http_code}' -X "$method" "$url"); fi
  [ "$code" = 200 ] && got=allow
  if [ "$got" = "$expect" ]; then pass=$((pass+1)); echo "PASS  $name ($code)";
  else fail=$((fail+1)); echo "FAIL  $name: expected $expect, got $got ($code)"; fi
}

# --------------------------------------------------------------- test fixture
SU=zzRec_stu; LU=zzRec_lec; LU2=zzRec_lec2
ST=$(token $SU); LT=$(token $LU); LT2=$(token $LU2)
NOW=$(( $(date +%s) * 1000 )); HOUR=3600000
LAT=3.0695; LNG=101.5   # Fake CS1 position, emulator only
TS='{".sv":"timestamp"}'
# FUT = T4 Week 1: Mon 15 Mar 2027 10:00-12:00 Malaysia time (02:00-04:00 UTC)
FUT_S=1805076000000; FUT_E=$((FUT_S + 2*HOUR))
NEW_S=$((FUT_S + 2*86400000)); NEW_E=$((NEW_S + 2*HOUR))   # moved to Wed 17 Mar 2027 (same times)
OPN_S=$((NOW - 600000)); OPN_E=$((NOW + HOUR))              # started 10 minutes ago, open
CLO_S=$((NOW - 3*HOUR)); CLO_E=$((NOW - 2*HOUR))            # earlier today, closed

week() {    # week <id> <start> <end> <status> <weekNo>
  echo '"sessions/'$1'":{"lecturerUid":"'$LU'","type":"class","title":"zzRec ICT600","courseId":"CS240_ICT600",
  "groups":{"CDCS2405A":true},"where":"building","building":"CS1","lat":'$LAT',"lng":'$LNG',"radius":60,
  "start":'$2',"end":'$3',"lateAfter":'$2',"status":"'$4'","createdAt":1,"seriesId":"zzRec_ser","weekNo":'$5',"weekTotal":15},
  "sessionsByLecturer/'$LU'/'$1'":true,"sessionsByGroup/CDCS2405A/'$1'":true'
}
echo "Seeding the emulator at $DB ..."
[ "$(owner PUT '' "@$SEED")" = 200 ] || { echo "ERROR: could not load the seed" >&2; exit 1; }
FIXTURE='{
  "buildings/CS1/lat": '$LAT', "buildings/CS1/lng": '$LNG',
  "roles/'$SU'": "student", "roles/'$LU'": "lecturer", "roles/'$LU2'": "lecturer",
  "students/'$SU'": {"name":"zzRec Student","email":"zzrec.stu@student.uitm.edu.my","phone":"0","studentId":"2025009911",
                    "programme":"CS240","part":5,"groupId":"CDCS2405A","emailVerified":true,"createdAt":1},
  "lecturers/'$LU'":  {"name":"zzRec Lecturer","email":"zzrec.lec@uitm.edu.my","phone":"0","staffId":"zzRec1","emailVerified":true,"createdAt":1},
  "lecturers/'$LU2'": {"name":"zzRec Lecturer Two","email":"zzrec.lec2@uitm.edu.my","phone":"0","staffId":"zzRec2","emailVerified":true,"createdAt":1},
  "studentsByGroup/CDCS2405A/'$SU'": true,
  "teachingAssignments/'$LU'/CS240_ICT600_CDCS2405A": {"courseId":"CS240_ICT600","groupId":"CDCS2405A"},
  "teachingAssignments/'$LU2'/CS240_ICT600_CDCS2405A": {"courseId":"CS240_ICT600","groupId":"CDCS2405A"},
  "sessionSeries/zzRec_ser": {"lecturerUid":"'$LU'","title":"zzRec ICT600","courseId":"CS240_ICT600","groups":{"CDCS2405A":true},
                    "where":"building","startTime":'$FUT_S',"endTime":'$FUT_E',"lateAfter":'$FUT_S',"weeks":15,"skippedWeeks":{"w10":true,"w12":true},"createdAt":1},
  '"$(week zzRec_fut $FUT_S $FUT_E open 1)"',
  '"$(week zzRec_fut2 $((FUT_S + 7*86400000)) $((FUT_E + 7*86400000)) open 2)"',
  '"$(week zzRec_opn $OPN_S $OPN_E open 3)"',
  '"$(week zzRec_clo $CLO_S $CLO_E closed 4)"',
  "notifications/'$SU'/zzRec_fut": {"title":"zzRec","body":"zzRec","sessionId":"zzRec_fut","time":1,"read":false,"showAt":'$FUT_S'},
  "notifications/'$SU'/zzRec_opn": {"title":"zzRec","body":"zzRec","sessionId":"zzRec_opn","time":1,"read":false,"showAt":'$OPN_S'},
  "notifications/'$SU'/zzRec_clo": {"title":"zzRec","body":"zzRec","sessionId":"zzRec_clo","time":1,"read":false,"showAt":'$CLO_S'}
}'
[ "$(owner PATCH '' "$FIXTURE")" = 200 ] || { echo "ERROR: could not write the zzRec_ fixture" >&2; exit 1; }
echo "----"

move() {    # move <sessionId> <start> <end>: what SessionJava.moveWeek writes
  echo '{"sessions/'$1'/start":'$2',"sessions/'$1'/end":'$3',"sessions/'$1'/lateAfter":'$2',"notifications/'$SU'/'$1'/showAt":'$2',"notifications/'$SU'/'$1'/body":"zzRec moved"}'
}
cancel() {  # cancel <sessionId> <lecturer>: what SessionJava.cancelWeeks writes (with the notice)
  echo '{"sessions/'$1'":null,"sessionsByLecturer/'$2'/'$1'":null,"sessionsByGroup/CDCS2405A/'$1'":null,"notifications/'$SU'/'$1'":null,
  "notifications/'$SU'/zzRec_cn_'$1'":{"type":"cancelled","title":"zzRec cancelled","body":"zzRec","sessionId":"'$1'","time":'$TS',"read":false}}'
}
newweek() { # a week added to MY series, written by <lecturer field> with <token>
  echo '{"sessions/zzRec_new":{"lecturerUid":"'$1'","type":"class","title":"zzRec","courseId":"CS240_ICT600","groups":{"CDCS2405A":true},
  "where":"building","building":"CS1","lat":'$LAT',"lng":'$LNG',"radius":60,"start":'$NEW_S',"end":'$NEW_E',"lateAfter":'$NEW_S',
  "status":"open","createdAt":'$TS',"seriesId":"zzRec_ser","weekNo":5,"weekTotal":15},"sessionsByLecturer/'$1'/zzRec_new":true,"sessionsByGroup/CDCS2405A/zzRec_new":true}'
}

echo "Students"
check "student creates a week in my series"     deny PATCH "" "$ST" "$(newweek $SU)"
check "student edits a future week's title"     deny PATCH "sessions/zzRec_fut" "$ST" '{"title":"zzRec hijack"}'
check "student moves a future week"             deny PATCH "" "$ST" "$(move zzRec_fut $NEW_S $NEW_E)"
check "student cancels a future week"           deny PATCH "" "$ST" "$(cancel zzRec_fut $LU)"
check "student edits the series"                deny PATCH "sessionSeries/zzRec_ser" "$ST" '{"title":"zzRec hijack"}'
echo "Another lecturer"
check "other lecturer edits my series"          deny PATCH "sessionSeries/zzRec_ser" "$LT2" '{"title":"zzRec hijack"}'
check "other lecturer adds a week to my series" deny PATCH "" "$LT2" "$(newweek $LU2)"
check "other lecturer moves my future week"     deny PATCH "" "$LT2" "$(move zzRec_fut $NEW_S $NEW_E)"
check "other lecturer cancels my future week"   deny PATCH "" "$LT2" "$(cancel zzRec_fut $LU)"
echo "Open and closed weeks"
check "lecturer moves the OPEN week"            deny PATCH "" "$LT" "$(move zzRec_opn $NEW_S $NEW_E)"
check "lecturer cancels the OPEN week"          deny PATCH "" "$LT" "$(cancel zzRec_opn $LU)"
check "lecturer moves the CLOSED week"          deny PATCH "" "$LT" "$(move zzRec_clo $NEW_S $NEW_E)"
check "lecturer cancels the CLOSED week (with cancelled notice)" deny PATCH "" "$LT" "$(cancel zzRec_clo $LU)"
echo "Controls: what the lecturer IS allowed to do"
check "lecturer moves ONE future week"             allow PATCH "" "$LT" "$(move zzRec_fut $NEW_S $NEW_E)"
check "lecturer cancels ONE future week"           allow PATCH "" "$LT" "$(cancel zzRec_fut2 $LU)"

echo "Semester calendar (seed node semesters) and semesterId"
check "signed-in student reads semesters"          allow GET "semesters/20264" "$ST"
check "signed-out user reads semesters"            deny GET "semesters/20264" ""
check "lecturer writes semesters"                  deny PATCH "semesters/20264" "$LT" '{"lectureWeeks":20}'
check "lecturer adds a semester"                   deny PUT "semesters/29999" "$LT" '{"label":"zzRec","week1Monday":"2029-01-01","lectureWeeks":14}'
semweek() { # semweek <semesterId>: a new week of MY series that saves its semester code
  newweek $LU | sed 's/"weekTotal":15}/"weekTotal":14,"semesterId":"'$1'"}/'
}
check "week with an unknown semesterId"            deny PATCH "" "$LT" "$(semweek 29999)"
check "week with semesterId 20272"                 allow PATCH "" "$LT" "$(semweek 20272)"
check "change a week's semesterId"                 deny PATCH "sessions/zzRec_new" "$LT" '{"semesterId":"20264"}'
check "series gets semesterId 20272"               allow PATCH "sessionSeries/zzRec_ser" "$LT" '{"semesterId":"20272"}'
check "series semesterId changed"                  deny PATCH "sessionSeries/zzRec_ser" "$LT" '{"semesterId":"20264"}'

echo "----"; echo "$pass passed, $fail failed"
[ "$fail" = 0 ]
