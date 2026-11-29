@rem NEXUS Downloader — Gradle wrapper launcher (Windows).
@rem NOTE: the real wrapper jar is not generated yet (see gradlew).
@rem This delegates to a system `gradle` if one is present.
@echo off
where gradle >nul 2>nul
if %ERRORLEVEL% equ 0 (
  gradle %*
) else (
  echo gradlew.bat: no gradle-wrapper.jar yet and no system gradle found.
  echo Install Gradle 9.3.1 (JDK 17), or let CI build it.
  exit /b 1
)
