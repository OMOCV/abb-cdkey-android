#!/bin/sh
# Gradle wrapper shell script
APP_NAME="Gradle"
APP_BASE_NAME=`basename "$0"`
DEFAULT_JVM_OPTS='"-Xmx64m" "-Xms64m"'
DIRNAME=`dirname "$0"`
GRADLE_USER_HOME="${GRADLE_USER_HOME:-$HOME/.gradle}"
WRAPPER_JAR="$DIRNAME/gradle/wrapper/gradle-wrapper.jar"

exec java $DEFAULT_JVM_OPTS \
  -classpath "$WRAPPER_JAR" \
  org.gradle.wrapper.GradleWrapperMain \
  "$@"
