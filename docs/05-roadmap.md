# 5. Roadmap

## Fase 0 — Repository GitHub
- [ ] Crea **un solo** repository privato `scirocca` (monorepo: API e moduli restano allineati).
- [ ] Carica il contenuto dello zip con **GitHub Desktop** o `git`: il caricamento dal browser
      tende a saltare le cartelle nascoste (`.github`) e ha limiti sul numero di file.
- [ ] Controlla che esista `.github/workflows/build.yml` e che in **Actions** la build parta.
- [ ] Se la build fallisce, copia il log del passaggio rosso nel prossimo messaggio.
- [ ] Proteggi `main` (richiesta di pull e build verde) se il tuo piano lo consente.
- [ ] Lavora su rami `feature/<nome>`.
- [ ] Prima release: crea e invia il tag `v0.1.0`
      (`git tag v0.1.0 && git push origin v0.1.0`).
- [ ] Mondi, mappe e backup stanno fuori dal repository.

## Fase 1 — Server di test
- [ ] Installa **Java 21**.
- [ ] Scarica Paper **1.21.11** da papermc.io in una cartella vuota.
- [ ] Avvia con `java -Xms4G -Xmx4G -jar <file-paper>.jar --nogui`, leggi e accetta `eula.txt`, riavvia.
- [ ] Copia `Scirocca-Core-*.jar` e `Scirocca-Economy-*.jar` in `plugins/`.
- [ ] Verifica nel log: `Database pronto` e tre moduli attivati; poi `/scirocca`.
- [ ] Per MariaDB: `SCIROCCA_DB_PASSWORD=... docker compose up -d`, poi `database.type: mariadb`.
- [ ] Mantieni `online-mode=true` e attiva la whitelist durante i test.

## Fase 2 — Collaudo della 0.1.0 (servono due account)
- [ ] Il nuovo giocatore riceve il saldo iniziale una sola volta (entra, esci, rientra).
- [ ] Il menu è visibile solo a chi lo apre.
- [ ] Hover e click funzionano a diverse altezze e distanze.
- [ ] Doppio click veloce su Conferma: un solo addebito.
- [ ] Pagamento oltre il saldo rifiutato; destinatario che si allontana gestito.
- [ ] Il menu si chiude con allontanamento, morte, cambio mondo, uscita e dopo 20 secondi.
- [ ] `/vendi` abbassa il prezzo e il recupero lo rialza.
- [ ] Riavvio: saldi e prezzi restano.
- [ ] Controlla i tempi con `/spark profiler` (incluso in Paper).

## Fase 3 — Moduli, uno per volta

| Ordine | Modulo | Prompt da usare |
|---|---|---|
| 1 | Identità: documenti, nomi RP, creazione personaggio | "Crea il modulo identity con carta d'identità consultabile dalla Lente, con consenso" |
| 2 | Telefono: schermo, contatti, app Banca | "Crea scirocca-phone con schermo olografico, contatti e app Banca" |
| 3 | Lavori: logistica con contratti | "Crea scirocca-jobs partendo dalla logistica, collegata alla Borsa" |
| 4 | Pozzi economici: affitti, tasse, bollette | "Aggiungi tasse e bollette automatiche con registro" |
| 5 | Soccorsi e Triage | "Crea il sistema di chiamata d'emergenza e 5 condizioni mediche" |
| 6 | Case e arredi | "Crea le proprietà con editor di arredi in ItemDisplay" |
| 7 | Fotografia e Redazione | "Crea la fotocamera con rendering asincrono su mappa" |
| 8 | Filo Rosso | "Crea l'indice di rischio sul registro e i mandati" |
| 9 | Consiglio | "Crea elezioni e leggi su parametri limitati" |

Per ogni modulo: contratto in `scirocca-api` → plugin → test della logica pura → prova in gioco → tag.

## Fase 4 — Prima dell'apertura
- [ ] Backup automatico del database e dei mondi, con prova di ripristino.
- [ ] Anti-cheat, protezione delle zone (WorldGuard) e anti-bot.
- [ ] Regolamento RP, strumenti di moderazione, log delle azioni dello staff.
- [ ] Informativa privacy per i dati salvati (UUID, nomi, movimenti) e regole per i minori.
- [ ] Verifica delle linee guida di utilizzo di Minecraft per monetizzazione e valute di gioco.
- [ ] Test di carico con il numero di giocatori previsto.
- [ ] Beta chiusa di almeno due settimane per bilanciare l'economia.
