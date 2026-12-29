#!/usr/bin/env bash
# Adds the text chat and profile notes to PRIVACY.md (safe to run twice).
cd "$(dirname "$0")/.." || exit 1
grep -q 'Text chat' PRIVACY.md && { echo "Already added."; exit 0; }
awk '
  /^## Contact/ && !d {
    print "## Text chat and profile"
    print ""
    print "- Messages you send in a room'"'"'s chat go through the room server to the people in that room right now. They are **not stored**:"
    print "  nothing is kept on the server, and the chat disappears on your phone when you leave."
    print "- Your username, avatar color, recent room codes and simple counters (rooms joined, minutes in voice) are saved **on your phone only**."
    print "- Your username and avatar color are shared with the other people in the room."
    print ""
    d=1
  }
  { print }
' PRIVACY.md > PRIVACY.md.new && mv PRIVACY.md.new PRIVACY.md
echo "PRIVACY.md updated."
