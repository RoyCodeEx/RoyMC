#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

# --deploy 옵션: 빌드가 끝나면 deploy.sh --no-build 를 이어서 실행한다(백업·복사·리소스팩).
DEPLOY_AFTER_BUILD=0
for arg in "$@"; do
  case "$arg" in
    --deploy) DEPLOY_AFTER_BUILD=1 ;;
    -h|--help)
      echo "사용법: ./build.sh [--deploy]"
      echo "  (옵션 없음)  Java 25 확인 후 전체 모듈 Gradle 빌드"
      echo "  --deploy     빌드 후 ./deploy.sh --no-build 자동 실행 (직전 버전 백업·plugins 복사·리소스팩)"
      exit 0
      ;;
    *)
      echo "[오류] 알 수 없는 옵션: $arg (사용법: ./build.sh [--deploy])" >&2
      exit 1
      ;;
  esac
done

if ! command -v java >/dev/null 2>&1; then
  echo "[오류] Java 25(JDK)가 필요합니다. https://adoptium.net/temurin/releases/?version=25"
  exit 1
fi

JVER="$(java -version 2>&1 | awk -F'"' '/version/ {print $2; exit}')"
echo "[1/3] Java 버전: ${JVER:-알 수 없음}"
case "$JVER" in
  25.*) ;;
  *)
    echo "[오류] JDK 25가 필요합니다. JAVA_HOME을 JDK 25 경로로 설정하세요."
    exit 1
    ;;
esac

echo "[2/3] Gradle 빌드 실행 (RoyMC 모노레포 — settings.gradle.kts에 포함된 모듈)..."
./gradlew clean build --no-daemon

echo
echo "[3/3] 빌드 완료:"
shopt -s nullglob
for jar in */build/libs/*.jar; do
  ls -lh "$jar"
done

if [ "$DEPLOY_AFTER_BUILD" = "1" ]; then
  echo
  echo "==> deploy.sh --no-build 실행 (백업 → plugins 복사 → 리소스팩)..."
  exec ./deploy.sh --no-build
fi

echo
echo "이 .jar 파일들을 Paper 26.3 서버의 plugins 폴더에 넣고 서버를 재시작하세요."
echo "roy-core: 첫 실행 후 plugins/RoyCore/config.yml 이 생성됩니다."
echo "roy-core: 마을 포탈 목적지는 서버에서 /roycore portal setdest 로 지정하세요."
echo
echo "자동 배포(직전 버전 백업 + plugins 복사 + 리소스팩 다운로드): ./deploy.sh  또는  ./build.sh --deploy"
