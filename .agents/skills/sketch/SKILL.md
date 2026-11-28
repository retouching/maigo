---
name: sketch
description: >-
  Turn an idea of the owner into a validated spec for maigo, one question at a
  time, before any plan or code. Use when the owner wants to add, change or
  remove a feature, or says "esquisse", "sketch", "spec" or "design".
---

# Sketch (maigo)

1. **Understand**: read relevant modules and `docs/agents/*.md`. Ask one question per message with clear options and a recommendation. Stop when every section can be written without guessing.
2. **Write the spec**: write in French to `~/.cache/maigo/scratchpad/specs/<YYYY-MM-DD>-<subject>.md` (never inside the repository). Include sections:
   - Intention
   - Objectifs / Non-objectifs / Anti-objectifs
   - Ce qui reste / Ce qui part / Ce qui arrive
   - Comportement hors connexion, performance & vie privée
   - Données & migrations Room (si applicable)
   - Écrans & états UI
   - Documents et fichiers à mettre à jour
   Mark owner decisions `[owner]` and proposals `[proposé]`.
3. **Mockup (any UI change)**: before planning, build an HTML mockup of every new or changed screen and each of its states (empty, loading, error, success, dialogs) in `~/.cache/maigo/scratchpad/mockups/<YYYY-MM-DD>-<subject>.html`, show it to the owner, and iterate until validated. Follow the design rules in `docs/agents/ui-and-compose.md`; a validated mockup that introduces a new token or pattern adds it to that document. Link the mockup from the spec's « Écrans & états UI » section.
4. **Validate**: resolve every `[proposé]` point one question at a time, then propose moving to `plan`.
