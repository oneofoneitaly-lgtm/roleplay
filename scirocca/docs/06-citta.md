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
| Assegnare un lavoro | `/lavoro imposta <nick> lspd` |
| Punto della prigione e punto di uscita | `/prigione imposta` · `/prigione uscita` |
| Armeria della polizia (dove sei) | `/armeria imposta` |
| Contatto delle gang (dove sei, rivolto come te) | `/gang npc` · `/gang npc rimuovi` |

Gli ATM non sono blocchi solidi: appoggiali a un muro.

## Carta e ATM

- Click destro sull'ATM **con la tua carta nella mano principale**: saldo, movimenti, bonifico, blocco carta.
- La carta è personale: quella di un altro, o una carta bloccata, viene rifiutata.
- Ne esiste una valida per volta. La prima è gratis, le successive costano `carta.costo-sostituzione`.
- Con `carta.autoservizio: false` la carta la rilascia solo un bancario in servizio, dal menu sul cliente.
- Anche la Magnetite (`LODESTONE`) resta uno sportello, sempre con la carta.

## Ruoli

I lavori stanno in `lavori.yml`: nome, colore, scritta, stipendio e poteri.

| Ruolo | Id | Cosa fa |
|---|---|---|
| Cittadino | `cittadino` | stipendio base |
| LSPD, Sceriffo, FBI | `lspd`, `sceriffo`, `fbi` | manette, perquisizione, `/multa`, `/arresta`, `/rilascia`, `/armeria`, radio comune |
| Medico | `medico` | medikit: rianima chi è a terra e cura |
| Bancario | `bancario` | rilascia le carte |
| Pompiere, avvocato, meccanico | `pompiere`, `avvocato`, `meccanico` | ricevono le chiamate, emettono fatture |
| Giudice, giornalista | `giudice`, `giornalista` | ruoli narrativi |
| Liberi | `tassista`, `corriere`, `camionista`, `netturbino`, `contadino`, `pescatore`, `minatore`, `boscaiolo`, `cuoco`, `barista` | chiunque li prende con `/lavoro scegli <nome>` |
| Sindaco | `sindaco` | nomina e licenzia i ruoli |

I lavori nuovi hanno nome, targhetta, stipendio in servizio e (alcuni) le chiamate: non hanno
ancora meccaniche proprie. Chi nelle versioni precedenti era `polizia` ora è `lspd`.

`/servizio` entra ed esce dal servizio. **La targhetta del ruolo compare solo in servizio**: sopra
la testa, in TAB e in chat; fuori servizio si vede quella del cittadino. La tua HUD mostra sempre
il tuo lavoro.

Comandi per tutti: `/lavoro info|lista|scegli|lascia`, `/chiama <servizio> [messaggio]`
(`/chiama polizia` avvisa tutti gli agenti in servizio), `/fattura <nick> <importo>` e
`/fattura accetta|rifiuta`, `/documento`, `/arrenditi`.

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
- Armeria della polizia: `armi.polizia`; con `[]` elenca tutte le armi installate.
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
