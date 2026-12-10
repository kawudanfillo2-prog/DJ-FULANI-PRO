# Alignment proposal module

The pure-Python module proposes a beat-file phase offset and a bounded tempo ratio from detected beat grids. It tries half/double-time BPM interpretations, uses beat-grid agreement as primary evidence, and rejects excessive stretch. It does not render audio, time-stretch, detect musical bar-one reliably, or replace listening tests. Kick/snare events are not yet used as trusted labels.

Run tests from `ai-server`:
```bash
pytest -q
```
