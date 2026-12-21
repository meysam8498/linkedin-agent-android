#!/bin/sh
# Starts LinkedIn Agent for desktop. Needs Java 17 or newer.
DIR="$(cd "$(dirname "$0")" && pwd)"
exec java -jar "$DIR/linkedin-agent-desktop.jar" "$@"
