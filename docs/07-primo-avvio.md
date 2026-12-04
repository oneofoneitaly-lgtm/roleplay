# Primo avvio e come funziona il gioco

## Cosa fa un admin prima di aprire il server

1. **Jar e pack:** metti il jar della build verde in `plugins` (uno solo) e riavvia. La resource pack è dentro il jar.
2. **Ruoli staff:** incolla `luckperms-staff.txt` nella console e assegna i gradi con `lp user NICK parent set <grado>`.
3. **Mestierante:** vai dove vuoi il PNG e scrivi `/lavoro npc`. Mettine più di uno (piazza, porto, miniera). `/lavoro npc rimuovi` toglie il più vicino.
4. **Prigione:** `/prigione imposta` nella cella e `/prigione uscita` fuori dalle segrete.
5. **Armeria:** `/armeria imposta` dove le guardie reali ritirano le armi.
6. **Sovrano e nomine:** assegna il Re con `/lavoro imposta <nick> re`; da lì la catena di nomine fa il resto.
7. **Un fabbro almeno:** senza fabbro non si forgiano le monete. Dai il lavoro a qualcuno o attiva `forgia-senza-fabbro` in `zecca.yml`.

## Il ciclo di gioco

1. Il nuovo giocatore vede il libro di benvenuto (rileggibile con `/guida`) e sceglie un mestiere dal Mestierante.
2. Ogni mestiere ha le sue azioni pagate in **monete d'oro** (`paghe.yml`): raccogliere, mungere, scavare, tagliare, pescare, cacciare, cucinare, forgiare.
3. Le monete sono **soldo nero**: un fabbro le forgia su un'incudine, 9 monete per un **lingotto forgiato** (`zecca.yml`), e trattiene una commissione.
4. `/deposita` trasforma i lingotti in saldo sul conto: denaro vero per `/banca`, `/vendi`, le multe, le fatture.
5. Le **filiere** (`filiere.yml`) legano i mestieri: il fabbro è l'unico a ritirare i lingotti dal forno e a fare attrezzi di ferro, l'armaiolo a fare armi e armature, il fornaio il pane, l'oste le zuppe, il sarto il cuoio.
6. Il mondo si **rigenera** (`rigenerazione.yml`): tronchi dopo 2 minuti, minerali dopo 5, porte dopo 9 (si sfondano solo con un'ascia di ferro), piante riseminate subito.
7. La **legge**: le guardie multano e arrestano, il giudice condanna, il boia mette alla gogna, il carceriere custodisce.
8. La **gerarchia**: Re e Regina nominano tutti; i nobili nominano guardie e mestieri; il capitano nomina le guardie; il vescovo il clero.

## File di configurazione (in `plugins/SciroccaCore`)

| File | Cosa regola |
|---|---|
| `lavori.yml` | i 44 ranghi, stipendi, dotazioni, chi nomina chi |
| `paghe.yml` | quanto paga ogni azione dei mestieri e il tetto orario |
| `filiere.yml` | quali oggetti può lavorare solo un certo mestiere |
| `zecca.yml` | monete per lingotto, commissione, valore del lingotto |
| `rigenerazione.yml` | tempi di ricrescita di porte, tronchi, minerali, raccolti |
| `guida.yml` | il libro di benvenuto e i consigli per ogni mestiere |

Dopo aver cambiato un file: `/reload` non basta, riavvia il server. Se vuoi usare la versione nuova di un file del jar, cancella la copia vecchia in `plugins/SciroccaCore` e riavvia.

## Gradi staff, VIP e suffissi (LuckPerms)

Con LuckPerms installato, dalla console del server:

    sciroccasetup Adryhh_

crea i gradi trainee, helper, mod, srmod, admin, sradmin, owner, founder, i VIP (vip_bronzo ... vip_rubino) e i
suffissi youtuber, media, partner, e mette Adryhh_ come founder. Poi:

- `lp user NICK parent set mod` (qualsiasi grado staff)
- `lp user NICK parent add vip_oro` (VIP: icona dopo il nome in chat e tab)
- `lp user NICK parent add youtuber` (anche media, partner: secondo suffisso)

## Ologrammi, case in affitto e NPC utili (solo staff li piazzano)

- Ologrammi: `/ologramma preset` mostra i modelli (fabbro, lavori, castello, celle, mercato, banca, case, locanda,
  attrezzi, stalla, benvenuto). `/ologramma preset fabbro` lo crea dove sei; poi `sposta`, `muovi <id> dx dy dz`,
  `scala`, `riga`, `togli`, `rimuovi`, `lista`, `vicino`. Testi in MiniMessage, sempre in maiuscoletto.
- NPC: `/png tipi`, `/png crea fabbro` (anche attrezzi, oste, contadino, stalliere, banchiere, guida, notaio),
  `/png rimuovi` (il piu' vicino). Ricette e prezzi in plugins/SciroccaCore/npc.yml.
- Case: `/casa bacchetta` (click sinistro/destro = due angoli), `/casa crea <nome>`, `/casa ologramma <nome>`
  (casa libera/occupata con tutte le info). I giocatori: `/casa affitta`, `/casa rinnova`, `/casa aggiungi <nick>`,
  `/casa info` (alias `/plot info`). 5 lingotti ogni 7 giorni, poi la casa torna libera.
