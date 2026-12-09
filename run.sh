#!/bin/sh
# StudySpace - compile and start (macOS / Linux)
# Usage: ./run.sh              formal SQLite mode (data/studyspace.db)
#        ./run.sh data/demo.db use another database file
#        ./run.sh --demo       DEMO ONLY in-memory data
cd "$(dirname "$0")" || exit 1
mkdir -p out
javac --release 17 -encoding UTF-8 -cp "lib/*" -sourcepath src -d out src/studyspace/Main.java || exit 1
exec java -cp "out:lib/*" studyspace.Main "$@"
