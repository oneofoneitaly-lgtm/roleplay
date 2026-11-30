# La città: carta, ATM, ruoli, gang, armi, HUD

Tutto si configura in `plugins/SciroccaCore/citta.yml`. Dopo una modifica riavvia il server.

## Prima configurazione (da operatore)

| Cosa | Comando |
|---|---|
| Piazzare un ATM dove sei, rivolto verso di te | `/atm piazza` |
| Girarlo di 90° o toglierlo | `/atm ruota` · `/atm rimuovi` |
| Prendere la tua carta | `/carta richiedi` |
| Assegnare un lavoro | `/lavoro imposta <nick> polizia` |
| Punto della prigione e punto di uscita | `/prigione imposta` · `/prigione uscita` |
| Armeria della polizia (dove sei) | `/armeria imposta` |
| Mercato nero delle gang (dove sei) | `/gang mercatonero imposta` |

Gli ATM non sono blocchi solidi: appoggiali a un muro.

## Carta e ATM

- Click destro sull'ATM **con la tua carta nella mano principale**: saldo, movimenti, bonifico, blocco carta.
- La carta è personale: quella di un altro, o una carta bloccata, viene rifiutata.
- Ne esiste una valida per volta. La prima è gratis, le successive costano `carta.costo-sostituzione`.
- Con `carta.autoservizio: false` la carta la rilascia solo un bancario in servizio, dal menu sul cliente.
- Anche la Magnetite (`LODESTONE`) resta uno sportello, sempre con la carta.

## Ruoli

| Ruolo | Id | Cosa fa |
|---|---|---|
| Cittadino | `cittadino` | stipendio base |
| Polizia | `polizia` | manette, perquisizione, `/multa`, `/arresta`, `/rilascia`, `/armeria`, `/radio` |
| Medico | `medico` | medikit: rianima chi è a terra e cura |
| Bancario | `bancario` | rilascia le carte |
| Meccanico, tassista | `meccanico`, `tassista` | ricevono le chiamate, emettono fatture |
| Giornalista | `giornalista` | ruolo narrativo |
| Sindaco | `sindaco` | nomina e licenzia i ruoli |

`/servizio` entra ed esce dal servizio. **L'icona del ruolo compare solo in servizio**: sopra la
testa, in TAB e in chat; fuori servizio si vede quella del cittadino. La tua scoreboard mostra
sempre il tuo lavoro.

Comandi per tutti: `/lavoro info|lista|lascia`, `/chiama <servizio> [messaggio]`,
`/fattura <nick> <importo>` e `/fattura accetta|rifiuta`, `/documento`, `/arrenditi`.

## Gang

`/gang crea <nome> <sigla>`, `invita`, `accetta`, `lascia`, `espelli`, `promuovi`, `degrada`,
`deposita`, `preleva`, `sciogli`, `info`, `lista`, e `/gc <messaggio>` per la chat privata.
L'appartenenza non è pubblica: in TAB e sopra la testa si vede solo il ruolo.

## Armi (WeaponMechanics)

Servono nel server **WeaponMechanics**, **MechanicsCore** e **PacketEvents**, nelle versioni per 1.21.11.
Copia poi la tua cartella `plugins/WeaponMechanics` con le armi che hai creato.

- Con `armi.polizia: []` e `armi.mercato-nero: []` armeria e mercato nero elencano **tutte** le armi
  trovate in `plugins/WeaponMechanics/weapons`, comprese quelle di esempio del plugin.
- Per limitarle, scrivi le voci a mano (`arma` è il titolo in cima al file dell'arma).
- La polizia usa `/armeria <arma>`; il vice o il capo di una gang usa `/gang armeria <arma>` e paga
  dalla cassa della gang.
- Il pack delle armi è quello di WeaponMechanics o il tuo: Scirocca aggiunge il proprio senza toccarlo.

## Scoreboard, TAB e icone

Sezione `hud`: `scoreboard`, `tab`, `nametag`, `chat` si spengono uno per uno. Spegnili se usi
già un altro plugin per la stessa cosa (per esempio TAB). I testi sono in `messages.yml`
(`hud-*`, `tab-*`, `chat-line`).

## Resource pack automatica

Il pack è dentro il jar del Core: il server lo ospita sulla porta `8163` e lo manda a chi entra.

- Giochi dal PC che ospita il server: non devi fare niente.
- Giocano altri: in `pack.indirizzo` metti il tuo IP pubblico o dominio e apri la porta TCP 8163.
- Lascia vuoto `resource-pack=` in `server.properties`: non serve più.
- Chi rifiuta il pack vede quadratini al posto delle icone: `pack.obbligatoria: true` lo evita.

Le immagini si rigenerano con `python3 tools/pack.py` (serve Pillow).
