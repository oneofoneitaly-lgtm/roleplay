# 1. Identità e stile

## Nome

**SCIROCCA** — dallo *scirocco*, il vento caldo che arriva dal mare e mette tutti in tensione.
È una parola italiana, si pronuncia al primo colpo, non usa "Craft", "City" o "RP" e diventa
da sola un marchio. Prima del lancio controlla che dominio, handle social e nome sulle
server list siano liberi.

Motto: **La città che non si raffredda mai.**

## Ambientazione

Anno 2041, costa mediterranea. Dopo tre estati consecutive oltre i 48 gradi (il *Grande Caldo*)
l'entroterra si è svuotato e Scirocca è raddoppiata. A tenerla viva è il **Consorzio Maestrale**,
che gestisce raffrescamento e acqua desalata. Chi può pagare vive al fresco. Gli altri si arrangiano.

| Quartiere | Carattere | Gameplay |
|---|---|---|
| **La Vetrata** | torri, uffici, domotica | finanza, informatica, politica |
| **La Banchina** | porto, mercato, officine | logistica, commercio, sindacato |
| **Le Cisterne** | città sotterranea, fresca e senza regole | mercato nero, riparazioni clandestine |
| **Piana Arsa** | periferia, pannelli solari, campi | agricoltura, materie prime, corse notturne |

### Forze in campo
- **Consorzio Maestrale** — tecnologia e capitale. Vuole privatizzare l'ultima fonte pubblica.
- **Cooperativa Banchina** — lavoratori del porto. Controlla le merci in entrata.
- **La Risacca** — criminalità organizzata. Presta denaro a chi le banche rifiutano.
- **Consiglio Cittadino** — eletto dai giocatori, scrive leggi che cambiano le regole del server.

Il conflitto nasce da risorse concrete (acqua, energia, affitti): ogni stagione di gioco ha
una crisi che l'economia e la politica dei giocatori possono risolvere o peggiorare.

## Palette

| Ruolo | Nome | HEX | Tag MiniMessage |
|---|---|---|---|
| Identità, titoli | Corallo | `#FF6B4A` | `<accent>` |
| Denaro, avvisi leggeri | Ambra | `#FFB547` | `<warm>` |
| Conferme, guadagni | Verde mare | `#2EE6C5` | `<ok>` |
| Testo | Sabbia | `#F2E3C6` | `<text>` |
| Informazioni secondarie | Cemento | `#8A93A6` | `<muted>` |
| Errori, pericolo | Allarme | `#FF3B5C` | `<err>` |
| Sfondo schede | Notte | `#0E1A2B` | colore dei TextDisplay |
| Sfondo pulsanti | Notte chiara | `#1B2B42` | colore dei TextDisplay |

I ruoli sono definiti in `Theme.java`: nei file di testo non si scrivono HEX, salvo il gradiente del logo.

## Grammatica dei messaggi

| Canale | Uso |
|---|---|
| Chat con prefisso | esiti che si vogliono rileggere (pagamenti, saluti) |
| Ologramma | tutto ciò che riguarda un oggetto o una persona davanti a te |
| Action bar | informazioni che scadono in pochi secondi |
| Title | solo eventi cittadini (blackout, elezioni) |
| Boss bar | stato continuo (navigazione GPS, emergenza) |

Regole di scrittura: una riga, tempo presente, nessun punto esclamativo di sistema,
sempre il "tu", mai codici legacy `&`.

```
<icon:logo><bold><gradient:#FF6B4A:#FFB547>SCIROCCA</gradient></bold> <muted>›</muted> 
<text>Hai inviato <warm>50,00 €</warm> a <accent>Mara</accent>.</text>
```

I testi inseriti dai giocatori passano sempre da `Placeholder.unparsed`: nessuno può iniettare
colori o comandi cliccabili nei messaggi di sistema.

## Resource pack

`resource-pack/` contiene un font `scirocca:icons` con quattro glifi originali 16×16:

| Glifo | Codice | Tag |
|---|---|---|
| logo | `U+E001` | `<icon:logo>` |
| banca | `U+E002` | `<icon:bank>` |
| persona | `U+E003` | `<icon:person>` |
| mercato | `U+E004` | `<icon:market>` |

Per attivarlo:
1. Prendi `Scirocca-ResourcePack-<versione>.zip` da una release (o comprimi `pack.mcmeta` e `assets/`).
2. In `server.properties` imposta `resource-pack=<link diretto allo zip>`,
   `resource-pack-sha1=<risultato di sha1sum>` e `require-resource-pack=true`.
   Il link deve essere scaricabile senza accesso: i file di un repository privato non lo sono.
3. Nel Core metti `branding.resource-pack-icons: true` e riavvia.

Il pack dichiara il formato **75** (Minecraft 1.21.11). Il testo usa il font di gioco:
un carattere tipografico personalizzato è un passo successivo della roadmap.
