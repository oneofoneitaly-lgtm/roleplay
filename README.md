# SCIROCCA

**La città che non si raffredda mai.**
Server Minecraft Java *Modern RP* per Paper/Purpur 1.21.11. Nessuna mod: solo server e resource pack.

## Cosa c'è in questa versione (0.4.0)

| Funzione | Stato |
|---|---|
| Core modulare con database asincrono (SQLite o MariaDB) | Nel codice |
| **La Lente**: menu olografici su persone, cornici e sportelli | Nel codice |
| Banca civica con registro immutabile e richieste idempotenti | Nel codice |
| **Borsa Viva**: mercato a domanda e offerta | Nel codice (base) |
| Carta bancaria e ATM 3D | Nel codice |
| Lavori con targhetta scritta, servizio, stipendi, chiamate, radio, fatture, documenti | Nel codice |
| LSPD, Sceriffo e FBI (manette, multe, prigione) e soccorso (stato a terra) | Nel codice |
| Gang dal Contatto con menu grafici, armeria e pacchetto di partenza; HUD in alto a destra | Nel codice |
| TAB, targhette sopra la testa e in chat, barre e inventario scuri, pack automatica | Nel codice |
| Smartphone, fotografia, case, politica avanzata | Progettati in `docs/` |

## Avvio rapido

1. Carica il progetto su GitHub: la build parte da sola (scheda **Actions**).
2. Scarica l'artefatto `scirocca-...` e copia i due `.jar` in `plugins/` di un server Paper 1.21.11 (Java 21).
3. Avvia. Di default il database è SQLite, non serve installare nulla.
4. In gioco:
   - **accovacciati + click destro a mano vuota** su un altro giocatore o su una cornice;
   - `/carta richiedi`, poi da operatore `/atm piazza` e click destro sull'ATM con la carta in mano;
   - `/banca`, `/mercato`, `/vendi`, `/ispeziona`, `/scirocca`.

Compilazione locale (serve un JDK 21): `./gradlew build`. I jar escono in `scirocca-*/build/libs/`.

## Struttura

```
scirocca/
├── .github/workflows/build.yml   build, test, artefatti e release
├── gradle/libs.versions.toml     tutte le versioni
├── scirocca-api/                 contratti pubblici (banca, interazione, moduli, tema)
├── scirocca-core/                plugin SciroccaCore (include l'API)
├── scirocca-economy/             plugin SciroccaEconomy (Borsa Viva)
├── resource-pack/                icone, menu, HUD, oggetti e ATM 3D
├── tools/pack.py                 rigenera il resource pack
├── docker-compose.yml            MariaDB per i test
└── docs/
```

## Documentazione

1. [Identità e stile](docs/01-identita-e-stile.md)
2. [Meccaniche](docs/02-meccaniche.md)
3. [Architettura e stack](docs/03-architettura.md)
4. [Guida al Core](docs/04-guida-core.md)
5. [Roadmap](docs/05-roadmap.md)
6. [La città: carta, ruoli, gang, armi, HUD](docs/06-citta.md)
