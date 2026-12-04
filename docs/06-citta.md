# La città: carta, ATM, ruoli, gang, armi, HUD

Tutto si configura in `plugins/SciroccaCore/citta.yml` (i lavori in `lavori.yml`). Dopo una modifica
riavvia il server.

## Prima configurazione (da operatore)

| Cosa | Comando |
|---|---|
| Piazzare un ATM dove sei, rivolto verso di te | `/atm piazza` |
| Girarlo di 90° o toglierlo | `/atm ruota` · `/atm rimuovi` |
| Prendere la tua carta | `/carta richiedi` |
| Dare soldi a un giocatore (anche offline) | `/banca dai <nick> 10000` |
| Assegnare un lavoro | `/lavoro imposta <nick> guardia_reale` |
| Piazzare un Mestierante (NPC dei mestieri liberi) dove sei | `/lavoro npc` · `/lavoro npc rimuovi` (il più vicino) |
| Punto della prigione e punto di uscita | `/prigione imposta` · `/prigione uscita` |
| Armeria delle guardie (dove sei) | `/armeria imposta` |
| Contatto delle gang (dove sei, rivolto come te) | `/gang npc` · `/gang npc rimuovi` |

Gli ATM non sono blocchi solidi: appoggiali a un muro.

## Carta e ATM

- Click destro sull'ATM **con la tua carta nella mano principale**: saldo, movimenti, bonifico, blocco carta.
- La carta è personale: quella di un altro, o una carta bloccata, viene rifiutata.
- Ne esiste una valida per volta. La prima è gratis, le successive costano `carta.costo-sostituzione`.
- Con `carta.autoservizio: false` la carta la rilascia solo un cancelliere in servizio, dal menu sul cliente.
- Anche la Magnetite (`LODESTONE`) resta uno sportello, sempre con la carta.

## Ruoli

I lavori stanno in `lavori.yml`: nome, colore, scritta, stipendio e poteri.

| Ruolo | Id | Cosa fa |
|---|---|---|
| Plebeo | `cittadino` | rank base, stipendio base |
| Re | `re` | nomina e licenzia i rank minori |
| Regina, Principe, Duca, Conte, Barone, Lord, Consigliere reale | `regina`, `principe`, `duca`, `conte`, `barone`, `lord`, `consigliere` | nobiltà, ruoli narrativi |
| Cancelliere | `cancelliere` | rilascia le carte |
| Guardia Reale, Guardia Civile, Capitano, Cavaliere, Soldato, Arciere, Carceriere | `guardia_reale`, `guardia_civile`, `capitano`, `cavaliere`, `soldato`, `arciere`, `carceriere` | manette, perquisizione, `/multa`, `/arresta`, `/rilascia`, `/armeria`, radio comune |
| Boia, Giudice | `boia`, `giudice` | ruoli narrativi |
| Guaritore | `guaritore` | medikit: rianima chi è a terra e cura |
| Vescovo, Sacerdote, Monaco | `vescovo`, `sacerdote`, `monaco` | clero (il monaco è libero) |
| Mestieri liberi | `coltivatore`, `allevatore`, `pescatore`, `cacciatore`, `boscaiolo`, `minatore`, `mercante` | chiunque li prende con `/lavoro scegli <nome>` |
| Artigiani (liberi, ricevono le chiamate) | `fabbro`, `armaiolo`, `fornaio`, `macellaio`, `oste`, `taverniere`, `sarto`, `stalliere` | chiunque li prende con `/lavoro scegli <nome>` |
| Fuorilegge e povera gente | `ladro`, `bandito`, `contrabbandiere`, `mercenario`, `mendicante`, `vagabondo` | liberi, senza stipendio |

I lavori nuovi hanno nome, targhetta, stipendio in servizio e (alcuni) le chiamate: non hanno
ancora meccaniche proprie. Chi nelle versioni precedenti era `polizia` ora è `guardia_reale`.

`/servizio` entra ed esce dal servizio. **La targhetta del ruolo compare solo in servizio**: sopra
la testa, in TAB e in chat; fuori servizio si vede quella del cittadino. La tua HUD mostra sempre
il tuo lavoro.

Comandi per tutti: `/lavoro info|lista|scegli|lascia`, `/chiama <servizio> [messaggio]`
(`/chiama polizia` avvisa tutti gli agenti in servizio), `/fattura <nick> <importo>` e
`/fattura accetta|rifiuta`, `/arrenditi` (il documento si ritira dal Cancelliere dell'anagrafe).

## Gang

Un'attività **secondaria**: si tiene insieme al proprio lavoro e non è pubblica (niente sigla
sopra la testa, in TAB o in chat). Si gestisce dal **Contatto**, un personaggio che lo staff
posiziona con `/gang npc`. I menu funzionano solo restando davanti a lui.

| Dal Contatto | Chi |
|---|---|
| Fondare la gang: nome, sigla, colore (quota `gang.costo-fondazione`, 10.000 €) | chi non ne ha una |
| Accettare o rifiutare una proposta | chi è stato invitato |
| Membri, assumere, licenziare i gradi inferiori | capo e vice |
| Promuovere, degradare, cedere il comando | capo |
| Cassa: depositare (tutti), prelevare (capo), ultimi movimenti | membri |
| Armeria: armi pagate dalla cassa | capo e vice |
| Pacchetto di partenza | uno a testa |
| Classifica delle gang | tutti |
| Lasciare la gang / scioglierla (la cassa torna al capo) | membri / capo |

La proposta di assunzione arriva in chat con i pulsanti **ACCETTA** e **RIFIUTA** e vale
`gang.invito-secondi`. Restano i comandi `/gang info|lista|accetta|rifiuta` e `/gc <messaggio>`.

### Pacchetto di partenza (`gang.kit`)

- **Capo** (uno per gang): mitraglietta compatta, revolver pesante, coltello, giubbotto
  antiproiettile, 16 bistecche.
- **Membri** (i primi 5 che lo ritirano): pistola compatta, coltello, giubbotto, 16 bistecche.
- **Cassa iniziale**: 1.000 €.

Ognuno ritira un solo pacchetto per gang, anche se esce e rientra.

Il **giubbotto antiproiettile** è nero opaco e uguale per tutte le gang; il colore scelto alla
fondazione resta sul nome della gang (menu, HUD, nome del giubbotto). Protegge quanto il corpetto
di cuoio su cui si basa: cambia solo l'aspetto, e serve la resource pack.

## Armi (WeaponMechanics)

Il Core prepara WeaponMechanics da solo (`armi` in `citta.yml`):

- dà a tutti il permesso `weaponmechanics.use.*` (di base spara solo chi è OP);
- spegne `Resource_Pack_Download.Automatically_Send_To_Player`, perché la pack di WeaponMechanics
  può sostituire quella di Scirocca;
- controlla che le armi dei pacchetti gang esistano e che arrivino davvero in inventario. Se manca
  qualcosa lo scrive in console, e allo staff anche in chat quando si ritira il pacchetto.

Servono **WeaponMechanics**, **MechanicsCore** e **PacketEvents**. La cartella server li scarica
con `1-INSTALLA.bat`.

- Metti i file delle armi in `plugins/SciroccaCore/armi/<cartella>/`: qualche secondo dopo l'avvio
  il Core copia in `plugins/WeaponMechanics/weapons/` le cartelle che mancano ed esegue `wm reload`.
  Una cartella già presente non viene sovrascritta.
- La loro resource pack va in `plugins/SciroccaCore/packs/*.zip`: parte insieme a quella di Scirocca.
- Armeria delle gang: `gang.armeria` (arma, nome, prezzo, custom model data per l'icona).
- Armeria delle guardie: `armi.polizia`; con `[]` elenca tutte le armi installate.
- Le armi acquistate nel pacchetto Adryh Weapons Pack **non vanno caricate su un repository
  pubblico**: restano nella cartella del server.

## HUD, TAB e targhette

In basso, sopra la hotbar: **armatura** (blu), **cibo** (giallo), **vita** (rossa) e, con un'arma di
WeaponMechanics in mano, i colpi nel caricatore. La resource pack nasconde cuori, cibo, armatura e
barra dell'esperienza del gioco; con `hud.barre: false` i giocatori restano senza indicatori.
La hotbar e le schermate di inventario, bauli e banco da lavoro sono scure; le altre schermate
(fornace, incudine e così via) restano quelle del gioco. Se compaiono dei punti colorati sopra la
hotbar è la barra di localizzazione: `/gamerule locator_bar false`.

La HUD sta **in alto a destra**: banca, lavoro (con lo scudo quando sei in servizio), gang, cittadini
in linea, data e ora (`hud.fuso-orario`). Non usa la scoreboard: è il testo di una barra del boss
gialla resa invisibile, che la resource pack ancora all'angolo con una piccola aggiunta allo shader
del testo (`tools/hud.py`).

- Serve il client **1.21.11** con la resource pack del server accettata.
- Le barre del boss **gialle** di altri plugin risultano invisibili (resta la scritta). Quelle
  aperte dopo la HUD compaiono sotto il suo posto, al centro dello schermo.
- Con effetti di pozione attivi, le loro icone di gioco condividono lo stesso angolo.
- Un altro pack che sostituisce `rendertype_text` entra in conflitto: la HUD finirebbe fuori posto.

HUD, TAB, chat (anche quella dei giocatori) e messaggi di Scirocca sono in maiuscoletto
(`SmallCaps`). I messaggi del gioco, come ingressi e morti, restano normali.

Sezione `hud`: `schermo`, `tab`, `nametag`, `chat` si spengono uno per uno. Le due scritte
modificabili sono `hud-screen-duty` e `hud-screen-no-gang` in `messages.yml`.

## Resource pack automatica

La pack di Scirocca è dentro il jar del Core: il server la ospita sulla porta `8163`, insieme a
quelle di `plugins/SciroccaCore/packs`, e le manda a chi entra.

- Giochi dal PC che ospita il server: non devi fare niente.
- Giocano altri: in `pack.indirizzo` metti il tuo IP pubblico o dominio e apri la porta TCP 8163.
- Lascia vuoto `resource-pack=` in `server.properties`: non serve più.
- Chi rifiuta il pack vede quadratini al posto di icone e menu: `pack.obbligatoria: true` lo evita.

Le immagini si rigenerano con `python3 tools/pack.py` (serve Pillow).


## Chi dà quali rank

Si prendono da soli, con tasto destro su un **Mestierante**, i mestieri liberi (coltivatore, pescatore, fabbro,
ladro, vagabondo...). Tutti gli altri li assegna chi è in servizio con `/lavoro imposta <nick> <rank>`, ma solo
quelli elencati in `nomina` del proprio rank in `lavori.yml` (e può togliere solo quelli):

| Chi | Può dare |
|---|---|
| Re, Regina | tutti tranne Re e Regina |
| Principe | nobili minori, cancelliere, guardie, boia, giudice, clero, mestieri |
| Duca, Conte, Barone, Lord | guardia civile, soldato, arciere, cavaliere, carceriere, boia, mestieri |
| Capitano | guardia civile, soldato, arciere, carceriere |
| Vescovo | sacerdote, monaco, guaritore |
| Gli altri | nessuno |

Lo staff (permesso admin) può assegnare qualsiasi rank.

## Meccaniche delle guardie e dei rank della legge

| Rank | Cosa fa in più |
|---|---|
| Giudice | `/sentenza <nick> <minuti> [motivo]`: condanna alle segrete anche a distanza, senza manette |
| Carceriere, guardie, giudice | `/detenuti`: chi è in cella e quanti minuti restano |
| Boia | `/gogna <nick> <1-5>`: il condannato resta fermo e luminoso davanti a tutti; `/gogna <nick> libera` |
| Capitano | `/ordine <testo>`: messaggio con campana a tutte le guardie in servizio |
| Cavaliere | `/destriero`: chiama (o congeda) un cavallo con sella, sparisce a fine servizio |
| Arciere | in servizio riceve arco e frecce |
| Guardie, soldato, capitano, cavaliere | ricevono manette e la loro arma (spada, scudo); si tolgono a fine servizio |

La dotazione con oggetti del gioco si scrive in `lavori.yml` come `mc:BOW` o `mc:ARROW:48`.

## Stalle: cavalli e asini

Per spostarsi sulla mappa si noleggiano o si comprano cavalli e asini, ma compaiono solo nelle stalle che crei tu.

1. Mettiti dove devono comparire e scrivi `/stalla crea <nome>` (`/stalla lista`, `/stalla vai <nome>`, `/stalla elimina <nome>`).
2. Vicino (entro `stalle.raggio` blocchi, 40 di serie) piazza lo Stalliere: `/png crea stalliere-noleggio`.
3. Per un cartello: `/ologramma preset stallanoleggio`.

Dal menu dello Stalliere: noleggio a tempo (`noleggio-minuti`, poi la cavalcatura sparisce), acquisto (resta per sempre, massimo
`max-posseduti` a testa) e chiamata gratuita delle cavalcature comprate. Ne esce una alla volta; il menu permette di riporla.
Prezzi e velocita' sono in `citta.yml` sotto `stalle:`. Gli acquisti stanno in `stalle-dati.yml`. Solo il proprietario puo'
montare; sella e inventario non si toccano e alla morte non cade niente.
