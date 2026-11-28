# Agent Notes

## Heartbeat Counter (`heartbeat_counter.txt`)

- Counter file path: `/Users/qiuran/Development/preview/heartbeat_counter.txt`
- Requirement: Keep adding `+1` to the integer stored in `heartbeat_counter.txt` from time to time (at least once per turn / per small piece of work).
- Purpose: Track agent liveness and incremental progress across sessions in case of `model unavailable` interruptions.
