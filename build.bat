@echo off
setlocal EnableExtensions
chcp 65001 >nul
cd /d "%~dp0"
title RoyMC Build (Paper 26.3 / JDK 25)

echo ============================================================
echo  RoyMC - Paper 26.3 멀티 모듈 빌드
echo ============================================================
echo.

if defined JAVA_HOME (
    set "PATH=%JAVA_HOME%\bin;%PATH%"
)

where java >nul 2>nul
if errorlevel 1 goto no_java

set "JVER="
for /f "tokens=3" %%v in ('java -version 2^>^&1 ^| findstr /i "version"') do if not defined JVER set "JVER=%%~v"
if not defined JVER goto no_java

echo [1/3] Java 버전 확인: %JVER%
echo %JVER% | findstr /b "25." >nul
if errorlevel 1 goto wrong_java

echo [2/3] Gradle 빌드 실행 (RoyMC 모노레포 — settings.gradle.kts에 포함된 모듈, 처음 실행 시 Gradle 9.8.1과 Paper API 다운로드)...
echo.
call gradlew.bat clean build --no-daemon
if errorlevel 1 goto build_failed

echo.
echo [3/3] 빌드 완료! dist 폴더로 .jar 복사 중...
echo ============================================================
set "OUT_DIR=%~dp0dist"
set "COUNT=0"
set "COPY_FAIL="

if exist "%OUT_DIR%" (
    rmdir /s /q "%OUT_DIR%"
    if exist "%OUT_DIR%" goto dist_remove_failed
)
mkdir "%OUT_DIR%"
if errorlevel 1 goto dist_mkdir_failed

for /d %%d in (*) do (
    if exist "%%d\build\libs\*.jar" (
        for %%f in ("%%d\build\libs\*.jar") do (
            echo(%%~nxf| findstr /i /e /c:"-plain.jar" /c:"-sources.jar" /c:"-javadoc.jar" >nul
            if errorlevel 1 (
                copy /Y "%%~ff" "%OUT_DIR%\%%~nxf" >nul
                if errorlevel 1 (
                    echo  [실패] %%~nxf  [%%~ff]
                    set "COPY_FAIL=1"
                ) else (
                    echo  [복사] %%~nxf  [%%~ff]
                    set /a COUNT+=1
                )
            ) else (
                echo  [건너뜀] %%~nxf - 보조 jar
            )
        )
    )
)
echo ============================================================
echo.
if defined COPY_FAIL goto copy_failed
if "%COUNT%"=="0" (
    echo [안내] 복사할 .jar 파일을 찾지 못했습니다. 각 모듈의 build\libs 폴더를 확인하세요.
) else (
    echo 총 %COUNT%개 파일을 아래 폴더로 복사했습니다:
    echo   %OUT_DIR%
)
echo.
echo 위 폴더(dist\)의 .jar 파일들을 Paper 26.3 서버의 plugins 폴더에 복사한 뒤 서버를 재시작하세요.
echo 첫 실행 후 plugins\RoyCore\config.yml 이 생성됩니다.
echo roy-core: 마을 포탈 목적지는 서버에서 /roycore portal setdest 로 지정하세요.
echo.
pause
exit /b 0

:no_java
echo [오류] Java 25(JDK)를 찾을 수 없습니다.
echo.
echo https://adoptium.net/temurin/releases/?version=25 에서 JDK 25를 설치한 뒤
echo JAVA_HOME 환경 변수를 JDK 25 폴더로 설정하거나 새 터미널에서 다시 실행하세요.
echo.
pause
exit /b 1

:wrong_java
echo [오류] JDK 25가 필요합니다. 현재 감지된 버전: %JVER%
echo.
echo JAVA_HOME을 JDK 25 경로로 설정한 뒤 다시 실행하세요.
echo 예: set JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-25.0.5.1-hotspot
echo.
pause
exit /b 1

:build_failed
echo.
echo [오류] 빌드에 실패했습니다. 위 오류 메시지를 확인하세요.
echo - 인터넷 연결이 필요한지 확인하세요(첫 빌드 시 Gradle/Paper API 다운로드).
echo - 오류 내용을 그대로 남겨 주시면 디버깅을 도와드립니다.
echo.
pause
exit /b 1

:dist_remove_failed
echo.
echo [오류] 기존 dist 폴더를 삭제하지 못했습니다: %OUT_DIR%
echo        Minecraft 서버가 실행 중이거나 파일이 열려 있지 않은지 확인한 뒤 다시 실행하세요.
echo.
pause
exit /b 1

:dist_mkdir_failed
echo.
echo [오류] dist 폴더를 만들지 못했습니다: %OUT_DIR%
echo        폴더 쓰기 권한과 디스크 공간을 확인하세요.
echo.
pause
exit /b 1

:copy_failed
echo.
echo [오류] 일부 .jar 파일을 dist 폴더로 복사하지 못했습니다. 위 [실패] 항목을 확인하세요.
echo        대상 jar 파일이 서버나 다른 프로그램에서 사용 중이면 닫은 뒤 다시 실행하세요.
echo.
pause
exit /b 1
