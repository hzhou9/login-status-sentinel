#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")"

export JAVA_HOME="${PWD}/jdk-17.0.11+9/Contents/Home"
export GRADLE_USER_HOME="${PWD}/.gradle-home"

./gradlew clean assembleRelease
