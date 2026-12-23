# Wiki from the docs

Source: the feature "Wiki follows the docs". Only Roel's decisions are here.

## 1. Does the wiki hold pages written by hand?

**Decision:** no: the wiki is generated from `README.md` and `docs/` and follows them on each push to `main` that changes them; no page is written by hand (Roel, 2026-12-23, from a note line).

**Alternatives**
- **Generated from the docs (chosen):** the docs are the one text; a hand edit in the wiki is overwritten on the next run.
- **Pages written by hand in the wiki:** the wiki can say more than the docs, but the two drift apart and the work is done twice.

**Why:** Roel: "I do want the wiki to be coupled on the docs" and "i don't think it makes sense to do the work twice". **Undo:** stop the workflow; the wiki keeps its last generated pages.
