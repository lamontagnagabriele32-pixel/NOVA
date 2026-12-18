# ADR-003 — Semantica del live reload
Si sostituisce l'intero `NovaProgram` a un safe point. Strutturale (mod/item/block) ⇒ `RESTART_REQUIRED`. Successo solo su conferma `APPLIED` dal client. Timeout ⇒ patch annullata atomicamente (`Pending.cancel`). Sicurezza: loopback, HMAC, sequenze crescenti.
