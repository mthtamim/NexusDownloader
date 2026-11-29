#!/bin/sh
# NEXUS Downloader — Gradle wrapper launcher.
# NOTE: the real wrapper jar (gradle/wrapper/gradle-wrapper.jar) is NOT
# generated yet, because this VM has no Java/Android SDK. Generate it on a
# machine with Gradle 9.3.1 (JDK 17) with:
#   gradle wrapper --gradle-version 9.3.1
# Until then this script delegates to a system `gradle` if one is present.
# CI does not use this file: it installs Gradle 9.3.1 via
# gradle/actions/setup-gradle (see .github/workflows/android.yml).
if command -v gradle >/dev/null 2>&1; then
  exec gradle "$@"
else
  echo "gradlew: no gradle-wrapper.jar yet and no system gradle found." >&2
  echo "Install Gradle 9.3.1 (JDK 17), or let CI build it." >&2
  exit 1
fi
