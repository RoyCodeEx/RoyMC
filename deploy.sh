#!/usr/bin/env bash
# ============================================================================
# RoyMC deploy.sh — 원클릭 배포 (빌드 → 직전 버전 1개 백업 → plugins/·리소스팩 교체)
#
#   1) (SKIP_BUILD=0 이면) ./build.sh 실행 — 실패하면 기존 plugins 는 건드리지 않음
#   2) */build/libs/*.jar 중 Roy*.jar 수집 (*-plain/-sources/-javadoc.jar 제외)
#   3) 최신 리소스팩(resourcepack-v*) 을 임시 파일로 먼저 받아 크기·zip 무결성 검증
#   4) 기존 [Rr]oy*.jar / roymc-resourcepack-*.zip 을 MC_BACKUP_DIR 로 이동(이전 세대 백업은 비움)
#      → 항상 "직전 버전 1개"만 백업으로 남는다
#   5) 새 jar 를 MC_PLUGINS_DIR 로, 새 리소스팩을 MC_MIXER_DIR 로 복사
#
# 설정: 저장소 루트 .env 또는 shell/profile 환경변수 (환경변수가 .env 보다 우선)
#   MC_PLUGINS_DIR (필수)  Paper 서버 plugins 절대경로
#   MC_MIXER_DIR           기본값 ${MC_PLUGINS_DIR}/ResourcePackManager/mixer
#   MC_BACKUP_DIR          기본값 ${MC_PLUGINS_DIR}/backup_roymc
#   ROYM_RP_TAG            비우면 GitHub Releases 의 최신 resourcepack-v* 자동 조회
#   SKIP_BUILD / SKIP_RP / DRY_RUN   0|1
#
# 옵션: --no-build, --no-rp, --dry-run, --tag <tag>, -h/--help
# ============================================================================
set -euo pipefail
shopt -s nullglob

cd "$(dirname "$0")"
ROOT_DIR="$(pwd)"

REPO_SLUG="RoyCodeEx/RoyMC"
API_BASE="https://api.github.com/repos/${REPO_SLUG}"

# ---------- 출력 도우미 ----------
say()  { printf '%s\n' "$*"; }
info() { printf '[deploy] %s\n' "$*"; }
warn() { printf '[deploy][경고] %s\n' "$*" >&2; }
die()  { printf '[deploy][오류] %s\n' "$*" >&2; exit 1; }

usage() {
  cat <<'EOF'
사용법: ./deploy.sh [옵션]

  빌드된 Roy*.jar 와 리소스팩(resourcepack-v* GitHub Release)을 서버 plugins 폴더로
  복사합니다. 기존 [Rr]oy*.jar / roymc-resourcepack-*.zip 은 MC_BACKUP_DIR 로 옮기고
  이전 세대 백업은 지워서 항상 "직전 버전 1개"만 백업으로 남깁니다.

  옵션
    --no-build      ./build.sh 를 실행하지 않고 이미 빌드된 jar 로만 배포 (SKIP_BUILD=1)
    --no-rp         리소스팩 다운로드·교체를 건너뜀 (SKIP_RP=1)
    --dry-run       파일을 복사·이동·삭제하지 않고 예정 작업만 출력 (DRY_RUN=1)
    --tag <tag>     리소스팩 릴리스 태그 고정 (예: resourcepack-v2.7.0, v2.7.0)
    -h, --help      이 도움말

  환경변수 / .env (환경변수가 .env 보다 우선)
    MC_PLUGINS_DIR  (필수) Paper 서버 plugins 절대경로
                    예) export MC_PLUGINS_DIR=/srv/minecraft/plugins
                        또는 저장소 루트 .env 파일에 MC_PLUGINS_DIR=/srv/minecraft/plugins
                    (.env.example 를 복사해 .env 로 만들면 주석 포함 예시가 있습니다)
    MC_MIXER_DIR    리소스팩 저장 폴더
                    기본값 ${MC_PLUGINS_DIR}/ResourcePackManager/mixer
    MC_BACKUP_DIR   직전 버전 1개만 보관하는 백업 폴더
                    기본값 ${MC_PLUGINS_DIR}/backup_roymc
    ROYM_RP_TAG     리소스팩 릴리스 태그. 비우면 GitHub Releases 에서
                    resourcepack-v* 최신 릴리스(draft/prerelease 제외)를 자동 조회
    SKIP_BUILD=0    --no-build 와 동일
    SKIP_RP=0       --no-rp 와 동일
    DRY_RUN=0       --dry-run 과 동일

  예
    ./deploy.sh                    빌드 → 백업 → jar·리소스팩 교체
    ./deploy.sh --no-build         이미 빌드한 산출물로 백업·교체만
    ./deploy.sh --dry-run          실행 전에 예정 작업 확인
    ./deploy.sh --no-rp            jar 만 교체

  백업 되돌리기: MC_BACKUP_DIR 의 파일을 MC_PLUGINS_DIR(리소스팩은 MC_MIXER_DIR)로
  복사한 뒤 서버를 재시작하세요.
EOF
}

# ---------- 인자 파싱 ----------
CLI_NO_BUILD=0
CLI_NO_RP=0
CLI_DRY_RUN=0
CLI_TAG=""
CLI_TAG_SET=0

while [ $# -gt 0 ]; do
  case "$1" in
    --no-build) CLI_NO_BUILD=1 ;;
    --no-rp)    CLI_NO_RP=1 ;;
    --dry-run)  CLI_DRY_RUN=1 ;;
    --tag)
      [ $# -ge 2 ] || die "--tag 뒤에 릴리스 태그가 필요합니다. (예: --tag resourcepack-v2.7.0)"
      CLI_TAG="$2"; CLI_TAG_SET=1; shift ;;
    --tag=*)
      CLI_TAG="${1#--tag=}"; CLI_TAG_SET=1 ;;
    -h|--help)
      usage; exit 0 ;;
    *)
      usage >&2
      die "알 수 없는 옵션: $1" ;;
  esac
  shift
done

# ---------- .env 로드 (shell/profile 환경변수가 우선) ----------
env_value() { # 현재 환경에 이미 값이 있는지 (있으면 그 값 출력)
  local k="$1"
  if [ "${BASH_VERSINFO[0]:-0}" -ge 4 ]; then
    printf '%s' "${!k:-}"
  else
    printenv "$k" 2>/dev/null || true
  fi
}

load_env_file() {
  local file="$1" line key val
  local loaded_keys=" "
  while IFS= read -r line || [ -n "$line" ]; do
    line="${line%$'\r'}"
    # 줄 앞 공백 제거
    line="${line#"${line%%[![:space:]]*}"}"
    [ -z "$line" ] && continue
    case "$line" in \#*) continue ;; esac
    # 선택적 'export ' 접두사
    case "$line" in
      export[[:space:]]*)
        line="${line#export}"
        line="${line#"${line%%[![:space:]]*}"}" ;;
    esac
    case "$line" in
      *=*) ;;
      *) warn ".env: 'KEY=VALUE' 형식이 아닌 줄은 무시합니다: $line"; continue ;;
    esac
    key="${line%%=*}"
    val="${line#*=}"
    # 키 뒤 공백 제거
    key="${key%"${key##*[![:space:]]}"}"
    if ! [[ "$key" =~ ^[A-Za-z_][A-Za-z0-9_]*$ ]]; then
      warn ".env: 올바르지 않은 변수 이름은 무시합니다: '$key'"
      continue
    fi
    # 값 앞 공백 제거
    val="${val#"${val%%[![:space:]]*}"}"
    case "$val" in
      \'*)
        val="${val#\'}"
        case "$val" in
          *\'*) val="${val%%\'*}" ;;
          *) warn ".env: $key 값의 작은따옴표가 닫히지 않았습니다. 무시합니다."; continue ;;
        esac ;;
      \"*)
        val="${val#\"}"
        case "$val" in
          *\"*) val="${val%%\"*}" ;;
          *) warn ".env: $key 값의 큰따옴표가 닫히지 않았습니다. 무시합니다."; continue ;;
        esac ;;
      *)
        # 따옴표 없음: 공백 뒤 '#' 부터 인라인 주석, 뒤 공백 제거
        val="${val%%[[:space:]]#*}"
        val="${val%"${val##*[![:space:]]}"}" ;;
    esac
    # 이 .env 파일에서 이미 지정한 키면 나중 줄이 덮어쓴다.
    # shell/profile 환경변수에 이미 값이 있으면 그 값을 우선한다.
    case "$loaded_keys" in
      *" $key "*)
        export "$key=$val"
        ;;
      *)
        if [ -n "$(env_value "$key")" ]; then
          continue
        fi
        export "$key=$val"
        loaded_keys="${loaded_keys}${key} "
        ;;
    esac
  done < "$file"
}

if [ -f "$ROOT_DIR/.env" ]; then
  load_env_file "$ROOT_DIR/.env"
fi

# ---------- CLI 옵션을 .env/환경변수 위에 덮어쓴다 ----------
if [ "$CLI_NO_BUILD" = 1 ]; then SKIP_BUILD=1; fi
if [ "$CLI_NO_RP" = 1 ]; then SKIP_RP=1; fi
if [ "$CLI_DRY_RUN" = 1 ]; then DRY_RUN=1; fi
if [ "$CLI_TAG_SET" = 1 ]; then ROYM_RP_TAG="$CLI_TAG"; fi

# ---------- 필수값 확인 ----------
MC_PLUGINS_DIR="${MC_PLUGINS_DIR:-}"
if [ -z "$MC_PLUGINS_DIR" ]; then
  cat >&2 <<'EOF'
[deploy][오류] MC_PLUGINS_DIR 가 설정되지 않았습니다.

  서버 Paper 의 plugins 폴더 절대경로를 지정하세요.
    1) shell/profile 환경변수:  export MC_PLUGINS_DIR=/srv/minecraft/plugins
    2) 저장소 루트 .env 파일:  MC_PLUGINS_DIR=/srv/minecraft/plugins
       (cp .env.example .env 후 값을 채우면 됩니다)
  이미 shell/profile 에 설정한 값이 있으면 .env 보다 우선합니다.
EOF
  exit 1
fi

if [ "$MC_PLUGINS_DIR" != "/" ]; then MC_PLUGINS_DIR="${MC_PLUGINS_DIR%/}"; fi
[ -d "$MC_PLUGINS_DIR" ] || die "MC_PLUGINS_DIR 디렉토리를 찾을 수 없습니다: $MC_PLUGINS_DIR"

# ---------- 선택값 기본값 ----------
: "${MC_MIXER_DIR:=${MC_PLUGINS_DIR}/ResourcePackManager/mixer}"
: "${MC_BACKUP_DIR:=${MC_PLUGINS_DIR}/backup_roymc}"
: "${ROYM_RP_TAG:=}"
: "${SKIP_BUILD:=0}"
: "${SKIP_RP:=0}"
: "${DRY_RUN:=0}"

if [ "$MC_MIXER_DIR" != "/" ]; then MC_MIXER_DIR="${MC_MIXER_DIR%/}"; fi
if [ "$MC_BACKUP_DIR" != "/" ]; then MC_BACKUP_DIR="${MC_BACKUP_DIR%/}"; fi

normalize_bool() { # $1=값 → 0|1 출력, 잘못된 값이면 실패
  case "${1:-}" in
    1|true|TRUE|True|yes|YES|on|ON) printf '1' ;;
    0|false|FALSE|False|no|NO|off|OFF) printf '0' ;;
    *) return 1 ;;
  esac
}
v="$(normalize_bool "$SKIP_BUILD")" || die "SKIP_BUILD 는 0 또는 1 이어야 합니다: $SKIP_BUILD"; SKIP_BUILD="$v"
v="$(normalize_bool "$SKIP_RP")"    || die "SKIP_RP 는 0 또는 1 이어야 합니다: $SKIP_RP";       SKIP_RP="$v"
v="$(normalize_bool "$DRY_RUN")"    || die "DRY_RUN 은 0 또는 1 이어야 합니다: $DRY_RUN";       DRY_RUN="$v"

[ "$MC_BACKUP_DIR" != "$MC_PLUGINS_DIR" ] || die "MC_BACKUP_DIR 가 MC_PLUGINS_DIR 와 같습니다. 백업 폴더는 별도 디렉토리여야 합니다."
[ "$MC_BACKUP_DIR" != "$MC_MIXER_DIR" ]   || die "MC_BACKUP_DIR 가 MC_MIXER_DIR 와 같습니다. 백업 폴더는 별도 디렉토리여야 합니다."

# ---------- 임시 디렉토리 / 정리 ----------
TMP_DIR="$(mktemp -d "${TMPDIR:-/tmp}/roymc-deploy.XXXXXX")"
STAGED=()
STAGED_DEST=()
RP_ZIP=""
RP_TAG=""
RP_ASSET=""
RP_URL=""
RP_SIZE=""
RP_SHA1=""
RP_READY=0
RP_VERIFY="none"   # zip = python3/unzip 으로 무결성 검증, basic = 도구가 없어 크기·시그니처만 확인

cleanup() {
  local f
  for f in ${STAGED[@]+"${STAGED[@]}"}; do
    if [ -e "$f" ]; then rm -f "$f" 2>/dev/null || true; fi
  done
  if [ -n "${TMP_DIR:-}" ] && [ -d "$TMP_DIR" ]; then rm -rf "$TMP_DIR" 2>/dev/null || true; fi
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

# ---------- 도우미 ----------
human_size() {
  local b
  b="$(wc -c < "$1" | tr -d '[:space:]')"
  if [ "$b" -ge 1048576 ]; then awk -v b="$b" 'BEGIN{printf "%.2f MiB", b/1048576}'
  elif [ "$b" -ge 1024 ]; then awk -v b="$b" 'BEGIN{printf "%.1f KiB", b/1024}'
  else printf '%s B' "$b"
  fi
}

calc_sha1() {
  if command -v sha1sum >/dev/null 2>&1; then
    sha1sum "$1" | awk '{print $1}'
  elif command -v shasum >/dev/null 2>&1; then
    shasum -a 1 "$1" | awk '{print $1}'
  elif command -v openssl >/dev/null 2>&1; then
    openssl dgst -sha1 "$1" | awk '{print $NF}'
  else
    printf ''
  fi
}

# GitHub Releases 응답 JSON(목록 또는 단일 릴리스)에서 "태그<TAB>자산명<TAB>다운로드URL" 추출
#   $1 = latest | tag:<태그>
extract_release_asset() {
  local mode="$1" json_file="$2"
  if command -v python3 >/dev/null 2>&1; then
    python3 - "$mode" "$json_file" <<'PY'
import json, sys
mode, path = sys.argv[1], sys.argv[2]
try:
    with open(path, encoding="utf-8") as fh:
        data = json.load(fh)
except Exception as exc:
    sys.stderr.write("[deploy] GitHub 응답 JSON 파싱 실패: %s\n" % exc)
    sys.exit(10)
if mode == "latest":
    releases = [r for r in (data if isinstance(data, list) else [data]) if isinstance(r, dict)]
    cands = [r for r in releases
             if not r.get("draft") and not r.get("prerelease")
             and str(r.get("tag_name", "")).startswith("resourcepack-v")]
    if not cands:
        sys.stderr.write("[deploy] resourcepack-v* 최신 릴리스를 찾지 못했습니다 (draft/prerelease 제외).\n")
        sys.exit(3)
    cands.sort(key=lambda r: (r.get("published_at") or r.get("created_at") or ""), reverse=True)
    rel = cands[0]
else:
    want = mode.split(":", 1)[1]
    if isinstance(data, dict) and data.get("tag_name"):
        rel = data
    elif isinstance(data, list):
        rel = next((r for r in data if isinstance(r, dict) and r.get("tag_name") == want), None)
    else:
        rel = None
    if not rel:
        sys.stderr.write("[deploy] 릴리스 '%s' 정보를 찾지 못했습니다.\n" % want)
        sys.exit(3)
tag = str(rel.get("tag_name", ""))
assets = [a for a in (rel.get("assets") or []) if isinstance(a, dict)]
asset = next((a for a in assets if a.get("name") == "roymc-%s.zip" % tag), None)
if asset is None:
    asset = next((a for a in assets
                  if str(a.get("name", "")).startswith("roymc-resourcepack-")
                  and str(a.get("name", "")).endswith(".zip")), None)
if asset is None or not asset.get("browser_download_url"):
    sys.stderr.write("[deploy] 릴리스 '%s' 에 roymc-resourcepack-*.zip 자산이 없습니다.\n" % tag)
    sys.exit(4)
sys.stdout.write("%s\t%s\t%s\n" % (tag, asset["name"], asset["browser_download_url"]))
PY
  elif command -v jq >/dev/null 2>&1; then
    jq -r --arg mode "$mode" '
      (if type == "object" then [.] else . end) as $all
      | (if $mode == "latest" then
           [ $all[] | select((.draft == false) and (.prerelease == false) and ((.tag_name // "") | startswith("resourcepack-v"))) ]
           | sort_by((.published_at // .created_at // "")) | reverse
         else
           [ $all[] | select((.tag_name // "") == ($mode | sub("^tag:"; ""))) ]
         end) as $rel
      | ($rel[0] // null) as $r
      | if $r == null then empty else
          (($r.assets // []) as $as
           | (([ $as[] | select(.name == ("roymc-" + $r.tag_name + ".zip")) ]
               + [ $as[] | select(((.name // "") | startswith("roymc-resourcepack-")) and ((.name // "") | endswith(".zip"))) ]) | .[0]) as $asset
           | if $asset == null then empty else [ $r.tag_name, $asset.name, $asset.browser_download_url ] | @tsv end)
        end
    ' "$json_file"
  else
    # jq·python3 둘 다 없을 때: GitHub API 의 pretty-print JSON 을 줄 단위로 읽는 awk 폴백
    awk -v mode="$mode" '
      /"tag_name":/ {
        tag=$0; sub(/.*"tag_name":[ \t]*"/,"",tag); sub(/".*$/,"",tag);
        cur=tag; draft=0; pre=0; cand="";
        if (mode == "latest") { active = (tag ~ /^resourcepack-v/) }
        else { t=mode; sub(/^tag:/,"",t); active = (tag == t) }
        next
      }
      /"draft":/ { if ($0 ~ /true/) draft=1; next }
      /"prerelease":/ { if ($0 ~ /true/) pre=1; next }
      /"name":[ \t]*"roymc-resourcepack-[^"]*\.zip"/ {
        if (active) { cand=$0; sub(/.*"name":[ \t]*"/,"",cand); sub(/".*$/,"",cand) }
        next
      }
      /"browser_download_url":/ {
        if (active && cand != "" && !(mode == "latest" && (draft || pre))) {
          url=$0; sub(/.*"browser_download_url":[ \t]*"/,"",url); sub(/".*$/,"",url);
          printf "%s\t%s\t%s\n", cur, cand, url;
          found=1; exit 0
        }
        cand=""; next
      }
      END { if (!found) exit 3 }
    ' "$json_file"
  fi
}

resolve_rp() {
  local json_file="$TMP_DIR/releases.json"
  local line tag
  tag="$ROYM_RP_TAG"

  if [ -n "$tag" ]; then
    # 축약 태그(v2.7.0)는 resourcepack-v2.7.0 으로 보정
    case "$tag" in
      resourcepack-*) ;;
      v[0-9]*) tag="resourcepack-${tag}" ;;
    esac
    info "지정 태그 릴리스 조회: $tag"
    if curl -fsSL --connect-timeout 15 --retry 2 --retry-delay 1 \
         -H "Accept: application/vnd.github+json" \
         -H "X-GitHub-Api-Version: 2022-11-28" \
         -o "$json_file" "$API_BASE/releases/tags/$tag" 2>"$TMP_DIR/curl.err"; then
      if line="$(extract_release_asset "tag:$tag" "$json_file")" && [ -n "$line" ]; then
        IFS=$'\t' read -r RP_TAG RP_ASSET RP_URL <<<"$line"
      else
        die "릴리스 '$tag' 에서 리소스팩 zip(roymc-resourcepack-*.zip)을 찾지 못했습니다. --tag 값을 확인하세요."
      fi
    else
      # API 조회 실패(한도 초과 등) 시 공개 다운로드 URL 을 직접 구성해 시도
      warn "GitHub API 로 태그 '$tag' 를 조회하지 못했습니다. 다운로드 URL 을 직접 구성합니다."
      RP_TAG="$tag"
      case "$tag" in
        resourcepack-*) RP_ASSET="roymc-${tag}.zip" ;;
        *)              RP_ASSET="roymc-resourcepack-${tag}.zip" ;;
      esac
      RP_URL="https://github.com/${REPO_SLUG}/releases/download/${tag}/${RP_ASSET}"
    fi
  else
    info "GitHub Releases 에서 최신 resourcepack-v* 릴리스 조회 중..."
    if ! curl -fsSL --connect-timeout 15 --retry 2 --retry-delay 1 \
         -H "Accept: application/vnd.github+json" \
         -H "X-GitHub-Api-Version: 2022-11-28" \
         -o "$json_file" "$API_BASE/releases?per_page=30" 2>"$TMP_DIR/curl.err"; then
      cat "$TMP_DIR/curl.err" >&2 || true
      die "GitHub Releases 조회 실패 (네트워크 오류 또는 API 호출 한도 초과 가능). --tag resourcepack-vX.Y.Z 로 태그를 직접 지정할 수 있습니다."
    fi
    if line="$(extract_release_asset latest "$json_file")" && [ -n "$line" ]; then
      IFS=$'\t' read -r RP_TAG RP_ASSET RP_URL <<<"$line"
    else
      die "GitHub Releases 에서 resourcepack-v* 최신 릴리스를 찾지 못했습니다 (draft/prerelease 제외). --tag 로 직접 지정하세요."
    fi
  fi

  # 다운로드 결과 안전 확인: 태그/자산명/URL 이 비었거나 파일명이 수상하면 중단
  [ -n "$RP_TAG" ] && [ -n "$RP_ASSET" ] && [ -n "$RP_URL" ] \
    || die "리소스팩 릴리스 정보를 해석하지 못했습니다 (태그/자산명/URL 비어 있음). --tag 로 직접 지정해 보세요."
  case "$RP_ASSET" in
    */*|..*|.*) die "리소스팩 자산 파일명이 올바르지 않습니다: $RP_ASSET" ;;
    *.zip) ;;
    *) die "리소스팩 자산이 .zip 이 아닙니다: $RP_ASSET" ;;
  esac
}

download_rp() {
  RP_ZIP="$TMP_DIR/$RP_ASSET"
  info "리소스팩 다운로드: $RP_URL"
  if ! curl -fsSL --connect-timeout 15 --retry 3 --retry-delay 2 -o "$RP_ZIP" "$RP_URL" 2>"$TMP_DIR/curl.err"; then
    cat "$TMP_DIR/curl.err" >&2 || true
    die "리소스팩 다운로드 실패 — 기존 플러그인/리소스팩은 변경하지 않았습니다."
  fi
  RP_SIZE="$(wc -c < "$RP_ZIP" | tr -d '[:space:]')"
  if [ "${RP_SIZE:-0}" -le 0 ]; then
    die "다운로드한 리소스팩 파일이 비어 있습니다 — 기존 플러그인/리소스팩은 변경하지 않았습니다."
  fi
  # zip 시그니처('PK') 확인
  local magic
  magic="$(head -c 2 "$RP_ZIP" | tr -d '\0' || true)"
  if [ "$magic" != "PK" ]; then
    die "다운로드한 파일이 zip 이 아닙니다 (시그니처 불일치) — 기존 파일은 변경하지 않았습니다."
  fi
  # zip 무결성 검증 (+ pack.mcmeta 포함 확인)
  if command -v python3 >/dev/null 2>&1; then
    if ! python3 - "$RP_ZIP" <<'PY'
import sys, zipfile
path = sys.argv[1]
try:
    with zipfile.ZipFile(path) as z:
        bad = z.testzip()
        if bad is not None:
            sys.stderr.write("[deploy] zip 손상된 항목: %s\n" % bad); sys.exit(2)
        names = z.namelist()
        if not names:
            sys.stderr.write("[deploy] zip 이 비어 있습니다.\n"); sys.exit(3)
        if "pack.mcmeta" not in names:
            sys.stderr.write("[deploy] zip 안에 pack.mcmeta 가 없습니다 — 리소스팩이 아닌 것 같습니다.\n"); sys.exit(4)
except SystemExit:
    raise
except Exception as exc:
    sys.stderr.write("[deploy] zip 열기 실패: %s\n" % exc); sys.exit(1)
PY
    then
      die "리소스팩 zip 검증 실패 — 기존 플러그인/리소스팩은 변경하지 않았습니다."
    fi
    RP_VERIFY="zip"
  elif command -v unzip >/dev/null 2>&1; then
    if ! unzip -tqq "$RP_ZIP" >/dev/null 2>&1; then
      die "리소스팩 zip 검증 실패(unzip -t) — 기존 플러그인/리소스팩은 변경하지 않았습니다."
    fi
    RP_VERIFY="zip"
  else
    RP_VERIFY="basic"
    warn "zip 무결성 검증 도구(unzip/python3)가 없어 크기·시그니처 검사만 수행했습니다."
  fi
  RP_SHA1="$(calc_sha1 "$RP_ZIP")"
}

# ============================================================================
# 메인
# ============================================================================
say "=== RoyMC deploy.sh — 빌드 산출물 백업·배포 ==="
if [ "$DRY_RUN" = 1 ]; then
  say "*** DRY-RUN: 파일을 복사·이동·삭제하지 않고 예정 작업만 출력합니다 ***"
fi
say "  저장소          : $ROOT_DIR"
say "  MC_PLUGINS_DIR  : $MC_PLUGINS_DIR"
if [ "$SKIP_RP" = 0 ]; then
  say "  MC_MIXER_DIR    : $MC_MIXER_DIR"
  if [ -n "$ROYM_RP_TAG" ]; then
    say "  리소스팩         : 태그 지정 — $ROYM_RP_TAG"
  else
    say "  리소스팩         : GitHub Releases 최신 resourcepack-v* 자동 조회"
  fi
else
  say "  리소스팩         : 건너뜀 (--no-rp / SKIP_RP=1)"
fi
say "  MC_BACKUP_DIR   : $MC_BACKUP_DIR"
if [ "$SKIP_BUILD" = 0 ]; then
  say "  빌드             : ./build.sh 실행"
else
  say "  빌드             : 건너뜀 (--no-build / SKIP_BUILD=1)"
fi
say ""

# ---------- [1/5] 빌드 ----------
if [ "$SKIP_BUILD" = 0 ]; then
  if [ "$DRY_RUN" = 1 ]; then
    info "[1/5] 빌드: [DRY-RUN] ./build.sh 실행 예정 (실제로는 실행하지 않음)"
  else
    info "[1/5] 빌드 실행: ./build.sh"
    if ! ./build.sh; then
      die "build.sh 실패 — 기존 플러그인/리소스팩은 변경하지 않았습니다."
    fi
    info "[1/5] 빌드 완료"
  fi
else
  info "[1/5] 빌드 건너뜀 (--no-build / SKIP_BUILD=1)"
fi

# ---------- [2/5] 빌드 산출물 수집 ----------
NEW_JARS=()   # 저장소 루트 기준 상대경로
for f in */build/libs/*.jar; do
  base="${f##*/}"
  case "$base" in
    *-plain.jar|*-sources.jar|*-javadoc.jar) continue ;;
  esac
  NEW_JARS+=("$f")
done

JARS_UNKNOWN=0
if [ ${#NEW_JARS[@]} -eq 0 ]; then
  if [ "$DRY_RUN" = 1 ] && [ "$SKIP_BUILD" = 0 ]; then
    JARS_UNKNOWN=1
    warn "[DRY-RUN] 아직 빌드 산출물(*/build/libs/*.jar)이 없습니다. 실제 실행에서는 ./build.sh 가 만든 jar 를 복사합니다."
  else
    die "빌드 산출물을 찾을 수 없습니다 (*/build/libs/*.jar — *-plain.jar, *-sources.jar, *-javadoc.jar 제외). build.sh 를 먼저 실행하거나 --no-build 없이 실행하세요."
  fi
fi

if [ ${#NEW_JARS[@]} -gt 0 ]; then
  info "[2/5] 새 jar ${#NEW_JARS[@]}개:"
  for f in "${NEW_JARS[@]}"; do say "  - $f"; done
else
  info "[2/5] 새 jar: (DRY-RUN — ./build.sh 산출물을 사용할 예정)"
fi

# ---------- [3/5] 리소스팩 조회·다운로드·검증 (기존 파일 건드리기 전) ----------
if [ "$SKIP_RP" = 0 ]; then
  info "[3/5] 리소스팩 준비"
  resolve_rp
  say "  대상 태그 : $RP_TAG"
  say "  자산 파일 : $RP_ASSET"
  say "  다운로드  : $RP_URL"
  if [ "$DRY_RUN" = 1 ]; then
    info "[3/5] [DRY-RUN] 실제 실행 시 위 파일을 받아 크기·zip 무결성을 검증한 뒤에만 교체합니다."
  else
    download_rp
    RP_READY=1
    if [ "$RP_VERIFY" = "zip" ]; then
      verify_msg="zip 무결성 OK"
    else
      verify_msg="zip 무결성 검증 도구 없음(크기·시그니처만 확인)"
    fi
    say "  다운로드 완료: ${RP_SIZE} B ($(human_size "$RP_ZIP")) · SHA-1 ${RP_SHA1:-알 수 없음} · ${verify_msg}"
  fi
else
  info "[3/5] 리소스팩 건너뜀 (--no-rp / SKIP_RP=1)"
fi

# ---------- [4/5] 백업 + 교체 ----------
info "[4/5] 백업 및 교체"
if [ "$DRY_RUN" = 1 ]; then
  info "[4/5] (DRY-RUN — 아래는 예정 작업 목록)"
fi

# 현재 plugins / mixer 에 있는 기존 대상
OLD_JARS=()
for f in "$MC_PLUGINS_DIR"/[Rr]oy*.jar; do
  OLD_JARS+=("$f")
done
OLD_RPS=()
if [ "$SKIP_RP" = 0 ] && [ -d "$MC_MIXER_DIR" ]; then
  for f in "$MC_MIXER_DIR"/roymc-resourcepack-*.zip; do
    OLD_RPS+=("$f")
  done
fi

NEED_BACKUP=0
if [ ${#OLD_JARS[@]} -gt 0 ] || [ ${#OLD_RPS[@]} -gt 0 ]; then
  NEED_BACKUP=1
fi

# 4-1) 스테이징 (실제 실행만) — 새 파일을 먼저 plugins/mixer 안 임시 이름으로 복사해 두고
#      문제가 없으면 그 다음에 기존 파일을 백업·교체한다.
if [ "$DRY_RUN" = 0 ]; then
  if [ ${#NEW_JARS[@]} -gt 0 ]; then
    for f in "${NEW_JARS[@]}"; do
      name="${f##*/}"
      dst="${MC_PLUGINS_DIR}/.${name}.deploy-tmp.$$"
      if ! cp -f "$ROOT_DIR/$f" "$dst"; then
        die "새 jar 스테이징 실패: $f — 기존 플러그인/리소스팩은 변경하지 않았습니다."
      fi
      STAGED+=("$dst")
      STAGED_DEST+=("${MC_PLUGINS_DIR}/${name}")
    done
  fi
  if [ "$RP_READY" = 1 ]; then
    if [ ! -d "$MC_MIXER_DIR" ]; then
      mkdir -p "$MC_MIXER_DIR" || die "MC_MIXER_DIR 디렉토리 생성 실패: $MC_MIXER_DIR"
      say "  디렉토리 생성: $MC_MIXER_DIR"
    fi
    dst="${MC_MIXER_DIR}/.${RP_ASSET}.deploy-tmp.$$"
    if ! cp -f "$RP_ZIP" "$dst"; then
      die "리소스팩 스테이징 실패 — 기존 플러그인/리소스팩은 변경하지 않았습니다."
    fi
    STAGED+=("$dst")
    STAGED_DEST+=("${MC_MIXER_DIR}/${RP_ASSET}")
  fi
fi

# 4-2) 백업 (기존 대상이 있을 때만)
BACKED_UP=()
if [ "$NEED_BACKUP" = 1 ]; then
  if [ "$DRY_RUN" = 1 ]; then
    if [ -d "$MC_BACKUP_DIR" ]; then
      say "  [DRY-RUN] 백업 폴더 사용: $MC_BACKUP_DIR"
    else
      say "  [DRY-RUN] 백업 폴더 생성 예정: $MC_BACKUP_DIR"
    fi
  else
    mkdir -p "$MC_BACKUP_DIR" || die "MC_BACKUP_DIR 디렉토리 생성 실패: $MC_BACKUP_DIR"
    say "  백업 폴더: $MC_BACKUP_DIR"
  fi

  # 이전 세대 백업 비우기 (항상 직전 버전 1개만 남김)
  OLD_BK=()
  for f in "$MC_BACKUP_DIR"/[Rr]oy*.jar "$MC_BACKUP_DIR"/roymc-resourcepack-*.zip; do
    if [ -e "$f" ]; then OLD_BK+=("$f"); fi
  done
  if [ ${#OLD_BK[@]} -gt 0 ]; then
    if [ "$DRY_RUN" = 1 ]; then
      for f in "${OLD_BK[@]}"; do
        say "  [DRY-RUN] 이전 세대 백업 삭제: ${f##*/}"
      done
    else
      say "  이전 세대 백업 삭제(1세대만 유지):"
      for f in "${OLD_BK[@]}"; do
        rm -f "$f" || die "이전 백업 삭제 실패: $f"
        say "    - ${f##*/}"
      done
    fi
  fi

  # 기존 jar → 백업 (이동)
  for f in ${OLD_JARS[@]+"${OLD_JARS[@]}"}; do
    name="${f##*/}"
    if [ "$DRY_RUN" = 1 ]; then
      say "  [DRY-RUN] 백업 이동: plugins/$name → $MC_BACKUP_DIR/"
    else
      mv -f "$f" "$MC_BACKUP_DIR/$name" || die "백업 이동 실패: $f — 새 jar 는 아직 설치하지 않았습니다."
      say "  백업 이동: $name → $MC_BACKUP_DIR/"
    fi
    BACKED_UP+=("$name")
  done

  # 기존 리소스팩 zip → 백업 (이동)
  for f in ${OLD_RPS[@]+"${OLD_RPS[@]}"}; do
    name="${f##*/}"
    if [ "$DRY_RUN" = 1 ]; then
      say "  [DRY-RUN] 백업 이동: mixer/$name → $MC_BACKUP_DIR/"
    else
      mv -f "$f" "$MC_BACKUP_DIR/$name" || die "리소스팩 백업 이동 실패: $f"
      say "  백업 이동: $name → $MC_BACKUP_DIR/"
    fi
    BACKED_UP+=("$name")
  done
else
  say "  백업할 기존 파일 없음 (최초 배포) — 백업 폴더는 만들지 않습니다."
fi

# 4-3) 새 파일 설치 (스테이징 파일을 최종 이름으로 rename)
COPIED_JARS=()
if [ "$DRY_RUN" = 1 ]; then
  if [ "$JARS_UNKNOWN" = 1 ]; then
    say "  [DRY-RUN] 새 jar 복사 예정: [./build.sh 산출물 jar] → $MC_PLUGINS_DIR/"
  else
    for f in ${NEW_JARS[@]+"${NEW_JARS[@]}"}; do
      say "  [DRY-RUN] 새 jar 복사 예정: $f → $MC_PLUGINS_DIR/"
      COPIED_JARS+=("${f##*/}")
    done
  fi
  if [ "$SKIP_RP" = 0 ]; then
    if [ ! -d "$MC_MIXER_DIR" ]; then
      say "  [DRY-RUN] 디렉토리 생성 예정: $MC_MIXER_DIR"
    fi
    say "  [DRY-RUN] 새 리소스팩 설치 예정: $RP_ASSET → $MC_MIXER_DIR/"
  fi
else
  # jar
  idx=0
  while [ $idx -lt ${#STAGED[@]} ]; do
    src="${STAGED[$idx]}"
    dest="${STAGED_DEST[$idx]}"
    final_name="${dest##*/}"
    mv -f "$src" "$dest" || die "설치 실패: $dest (스테이징 파일이 남아 있을 수 있습니다: $src)"
    case "$dest" in
      "$MC_MIXER_DIR"/*) say "  리소스팩 설치: $final_name → $MC_MIXER_DIR/" ;;
      *) say "  jar 설치: $final_name → $MC_PLUGINS_DIR/"; COPIED_JARS+=("$final_name") ;;
    esac
    idx=$((idx + 1))
  done
fi

# ---------- [5/5] 요약 ----------
say ""
info "[5/5] 완료 요약"
say "============================================================"
if [ "$DRY_RUN" = 1 ]; then
  say " DRY-RUN 예정 요약 (실제 파일 변경 없음)"
else
  say " 배포 완료 요약"
fi

say "[플러그인 jar] → $MC_PLUGINS_DIR"
if [ "$DRY_RUN" = 1 ]; then
  if [ "$JARS_UNKNOWN" = 1 ]; then
    say "  - (./build.sh 가 만든 Roy*.jar 를 복사 예정)"
  else
    for f in ${NEW_JARS[@]+"${NEW_JARS[@]}"}; do
      say "  - ${f##*/} ($(human_size "$ROOT_DIR/$f"))"
    done
  fi
else
  for name in ${COPIED_JARS[@]+"${COPIED_JARS[@]}"}; do
    p="$MC_PLUGINS_DIR/$name"
    say "  - $name ($(human_size "$p"), SHA-1 $(calc_sha1 "$p"))"
  done
fi

say "[백업된 직전 버전] → $MC_BACKUP_DIR"
if [ ${#BACKED_UP[@]} -eq 0 ]; then
  say "  - 없음 (백업할 기존 파일이 없었음 — 최초 배포)"
else
  for name in "${BACKED_UP[@]}"; do
    if [ "$DRY_RUN" = 1 ]; then
      say "  - $name (백업 예정)"
    else
      say "  - $name ($(human_size "$MC_BACKUP_DIR/$name"))"
    fi
  done
fi

if [ "$SKIP_RP" = 0 ]; then
  say "[리소스팩] → $MC_MIXER_DIR"
  say "  - 태그   : $RP_TAG"
  say "  - 파일   : $RP_ASSET"
  if [ "$DRY_RUN" = 1 ]; then
    say "  - URL    : $RP_URL"
    say "  - 용량·SHA-1 : 실제 실행 시 다운로드 후 표시"
  else
    say "  - 용량   : ${RP_SIZE} B ($(human_size "$RP_ZIP"))"
    say "  - SHA-1  : ${RP_SHA1:-알 수 없음}"
  fi
  # 이번에 백업된 리소스팩 zip
  rp_backed=0
  for name in ${BACKED_UP[@]+"${BACKED_UP[@]}"}; do
    case "$name" in
      roymc-resourcepack-*.zip) rp_backed=1; say "  - 백업   : $name" ;;
    esac
  done
  if [ "$rp_backed" = 0 ] && [ ${#OLD_RPS[@]} -eq 0 ]; then
    say "  - 백업   : 없음 (기존 리소스팩 zip 없음)"
  fi
else
  say "[리소스팩] 건너뜀 (--no-rp / SKIP_RP=1)"
fi

say "============================================================"
if [ "$DRY_RUN" = 1 ]; then
  say "※ DRY-RUN 이므로 아무 파일도 변경하지 않았습니다. 실제 배포는 --dry-run 을 빼고 ./deploy.sh 를 실행하세요."
else
  say "※ 서버를 재시작하세요. (Paper 가 새 jar 와 리소스팩을 반영합니다 — 재시작 전까지는 이전 버전이 계속 동작)"
fi
