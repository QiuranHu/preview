---
trigger: always_on
---

# Heartbeat Counter Rule

- Maintain the counter file `heartbeat_counter.txt` in the repository root (`/Users/qiuran/Development/preview/heartbeat_counter.txt`).
- You MUST increment the integer in `heartbeat_counter.txt` by `+1` from time to time during your work (at least once per turn or after each small step) so progress/liveness is continuously recorded even if `model unavailable` interrupts a session.
- Always read the current integer first, add `1`, and write the updated integer back cleanly.
